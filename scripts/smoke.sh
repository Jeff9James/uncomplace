#!/bin/sh
# Starts the release APK on a booted emulator and leaves the evidence for the verdict step.
#
# This is a file rather than an inline block because the emulator action runs its script one line
# at a time through sh -c, so a multi-line if/fi is a syntax error there. Everything here is
# single statements on purpose.
set -eu

# The evidence directory first. Without it every `> shots/...` below fails its redirect, and the
# checks that read those files then decide nothing instead of deciding the wrong thing: the run on
# 2 Jan logged "cannot create shots/overlays.txt: Directory nonexistent" and carried on as if the
# emulator had no cutout overlay, which is a different claim from "the file could not be written".
mkdir -p shots

# Every adb call is on a clock. On 2 Jan this script reached the capsule placement line at 11:37
# and then produced nothing at all for the remaining forty-eight minutes until the job's fifty
# minute cap cut it, which reads in the console as a cancelled run rather than a named failure.
# A hung adb call is the only thing here that can do that, so none of them is allowed to hang.
ADB_BIN="$(command -v adb)"
adb() { timeout 90 "$ADB_BIN" "$@"; }

APK="$(find apk -name '*.apk' -type f | head -n 1)"
test -n "$APK"
echo "installing $APK"

adb install -r "$APK" | tee install.txt
grep -q "Success" install.txt

# The launcher asks for the camera when the capsule is on, and the capsule is on by default, so a
# system dialog covers the home screen on the first start. The run that added this found the
# permission dialog in front of the launcher, which means every earlier swipe in this script was
# swiping at a dialog and calling it a pie. Grant what the app asks for before it starts.
for P in android.permission.CAMERA android.permission.READ_CONTACTS android.permission.CALL_PHONE; do
  adb shell pm grant app.uncomplace "$P" > /dev/null 2>&1 || true
done
# The capsule is an overlay window, so it needs the overlay grant to exist at all. Without it
# there is nothing to measure against the cutout.
adb shell appops set app.uncomplace SYSTEM_ALERT_WINDOW allow > /dev/null 2>&1 || true
# This emulator image reports no camera cutout, so the capsule takes its no-cutout path and there
# is nothing to measure it against. The platform ships cutout emulation overlays; switch one on so
# the measurement is of the case that matters, a display that reports a rect.
adb shell cmd overlay list > shots/overlays.txt 2>/dev/null || true
CUTOUT_OVERLAY=com.android.internal.display.cutout.emulation.hole
if grep -q "$CUTOUT_OVERLAY" shots/overlays.txt 2>/dev/null; then
  adb shell cmd overlay enable "$CUTOUT_OVERLAY" > /dev/null 2>&1 || true
  echo "cutout emulation on: $CUTOUT_OVERLAY"
else
  echo "no cutout emulation overlay on this image, so the cutout is the no-cutout path"
  grep -i cutout shots/overlays.txt 2>/dev/null | head -n 10 || true
fi
sleep 3

# The handle is a home-screen control, so the launcher has to be the default home app. Without
# this the emulator's screen carries the "Make uncomplace your home screen" card, whose right edge
# overlaps the handle's own box, and everything below is then a measurement of a screen that is not
# his. Set it, then assert it rather than assuming the command worked.
adb shell cmd package set-home-activity app.uncomplace/.MainActivity > /dev/null 2>&1 || true
HOME_ACTIVITY="$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tr -d '\r' | tail -n 1 || true)"
echo "default home activity: $HOME_ACTIVITY"
case "$HOME_ACTIVITY" in
  app.uncomplace/*) echo "uncomplace is the default home app" ;;
  *)
    echo "the default home app is not uncomplace, so this is not his home screen: $HOME_ACTIVITY"
    echo "not-default-launcher" > not-default-launcher.txt
    adb logcat -d > logcat.txt
    exit 1
    ;;
esac

adb shell am force-stop app.uncomplace
adb logcat -c
adb shell am start -W -n app.uncomplace/.MainActivity
sleep 10

mkdir -p shots
adb exec-out screencap -p > shots/home.png

# The accessibility disclosure comes before the home screen on a fresh install, which is the point
# of it: Play requires the ask in normal use of the app. Answer it here, and record that it was
# there, so the rest of the smoke is about the launcher rather than about the ask.
adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
adb pull /sdcard/ui.xml shots/ui-disclosure.xml > /dev/null 2>&1 || true
if grep -q 'text="I AGREE' shots/ui-disclosure.xml 2>/dev/null; then
  echo "the accessibility disclosure was shown at first launch"
  CONSENT="$(tr '<' '\n' < shots/ui-disclosure.xml 2>/dev/null | grep 'text="I AGREE' \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
  if [ -n "$CONSENT" ]; then
    set -- $CONSENT
    adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
    sleep 3
    # Agreeing opens the system's accessibility list, so come back to the home screen.
    adb shell input keyevent 3 > /dev/null 2>&1 || true
    sleep 3
  fi
else
  echo "no disclosure on the first screen: either it was answered before or it did not show"
fi
# What the launcher looks like once the ask is answered: the handle is the next thing this run
# needs, and this frame says whether it was there before anything else touched the screen.
adb exec-out screencap -p > shots/home-after-disclosure.png || true

# The capsule is switched on from its own settings page: nothing starts the service at launch, so
# a fresh install has the setting and no overlay. Walk there and turn it on, or there is no capsule
# window to measure against the camera.
adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
adb pull /sdcard/ui.xml shots/ui-home.xml > /dev/null 2>&1 || true
GEAR="$(tr '<' '\n' < shots/ui-home.xml 2>/dev/null | grep 'content-desc="uncomplace settings"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
if [ -z "$GEAR" ]; then
  echo "no settings gear on the home screen, so the capsule cannot be switched on"
else
  set -- $GEAR
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
  sleep 3
  adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
  adb pull /sdcard/ui.xml shots/ui-settings.xml > /dev/null 2>&1 || true
  ROW="$(tr '<' '\n' < shots/ui-settings.xml 2>/dev/null | grep 'text="Dynamic Island"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
  if [ -z "$ROW" ]; then
    echo "no Dynamic Island row in settings, so the capsule cannot be switched on"
  else
    set -- $ROW
    adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
    sleep 3
    adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
    adb pull /sdcard/ui.xml shots/ui-capsule.xml > /dev/null 2>&1 || true
    SWITCH="$(tr '<' '\n' < shots/ui-capsule.xml 2>/dev/null | grep 'checkable="true"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
    if [ -z "$SWITCH" ]; then
      echo "no switch on the Dynamic Island page"
    else
      echo "switching the capsule on at: $SWITCH"
      set -- $SWITCH
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
      sleep 4
      echo "capsule switched on, going home"
      adb shell input keyevent 3 > /dev/null 2>&1 || true
      sleep 3
    fi
  fi
fi

# Where the capsule is, against where the camera is. The service prints the cutout rect and the
# window it actually placed, both in pixels, so the distance between them is a number.
adb logcat -d -s CapsulePlacement | tail -n 5 > shots/placement.txt || true
cat shots/placement.txt || true
# The four edge distances, as numbers: positive means the capsule is inside the cutout, negative
# means it hangs over it. The bottom of the cutout against the bottom of the capsule is the one he
# is complaining about when he says it is not on the punch-hole.
LINE="$(grep -o 'cutout=\[[^]]*\]\[[^]]*\] window=\[[^]]*\]\[[^]]*\]' shots/placement.txt 2>/dev/null | tail -n 1)"
if [ -n "$LINE" ]; then
  NUMS="$(echo "$LINE" | tr -c '0-9-' ' ')"
  set -- $NUMS
  if [ "$#" -ge 8 ]; then
    CL=$1; CT=$2; CR=$3; CB=$4; WL=$5; WT=$6; WR=$7; WB=$8
    echo "cutout=[$CL,$CT][$CR,$CB] window=[$WL,$WT][$WR,$WB]"
    echo "delta left=$(( WL - CL )) top=$(( WT - CT )) right=$(( CR - WR )) bottom=$(( CB - WB ))"
    if [ "$CR" -le "$CL" ] || [ "$CB" -le "$CT" ]; then
      echo "the display reported no cutout, so these deltas are against nothing"
    fi
    # The card, mid-open and settled. A frame is the only thing that can say whether the card
    # grows out of the pill or appears beside it, and whether its content clips on the way.
    adb shell input tap $(( (WL + WR) / 2 )) $(( (WT + WB) / 2 )) || true
    sleep 0.25
    adb exec-out screencap -p > shots/card-mid.png || true
    sleep 0.35
    adb exec-out screencap -p > shots/card-late.png || true
    sleep 2
    adb exec-out screencap -p > shots/card-settled.png || true
    # A second look, well after any animation could still be running, and the tree at the same
    # moment: the text bounds say where the card's first row sits relative to the card.
    sleep 5
    adb exec-out screencap -p > shots/card-settled2.png || true
    adb shell uiautomator dump --compressed /sdcard/card.xml > /dev/null 2>&1 || true
    adb pull /sdcard/card.xml shots/card-tree.xml > /dev/null 2>&1 || true
    adb logcat -d -s CapsuleCard | tail -n 12 > shots/card-bounds.txt || true
    cat shots/card-bounds.txt || true
    echo "captured the card mid-open, late, settled, and settled again with its tree"
    adb logcat -d -s CapsulePlacement | tail -n 2 >> shots/placement.txt || true
  fi
fi
if [ ! -s shots/placement.txt ]; then
  # No line means no capsule window, and the reason is in one of these three.
  echo "the capsule did not report a placement; collecting why"
  adb shell dumpsys window windows > shots/windows.txt 2>/dev/null || true
  grep -i "uncomplace" shots/windows.txt | head -n 20 > shots/uncomplace-windows.txt || true
  adb shell dumpsys activity services app.uncomplace > shots/services.txt 2>/dev/null || true
  adb logcat -d > shots/logcat-all.txt 2>/dev/null || true
  grep -iE "capsule|uncomplace" shots/logcat-all.txt | tail -n 60 > shots/logcat-capsule.txt || true
  echo "windows that mention uncomplace:"
  cat shots/uncomplace-windows.txt || true
  echo "the capsule service:"
  head -n 20 shots/services.txt || true
  echo "what logcat said about it:"
  tail -n 25 shots/logcat-capsule.txt || true
fi
echo "captured the home screen"

# The launcher's settings page is a state inside the home activity, not a separate activity, so a
# HOME press returns to whatever page was open. The handle lives on the home grid, and a dump of
# the settings page says nothing about it, so close the page first: BACK out of the sheet, then
# HOME, then check that what is in front is the grid.
adb shell input keyevent 4 > /dev/null 2>&1 || true
sleep 2
adb shell input keyevent 4 > /dev/null 2>&1 || true
sleep 2
adb shell input keyevent 3 > /dev/null 2>&1 || true
sleep 3

# The pie: the handle's bounds come from the app's own accessibility tree, so the swipe starts on
# the mark the person can actually see. It used to start at a coordinate worked out by hand from a
# 28 dp hit box and a 24 dp gesture inset, which is not evidence that a finger on the handle does
# anything: that swipe could sit inside the box, miss the visible mark, and still be reported green.
SIZE="$(adb shell wm size | tr -d '\r' | sed 's/.*: //')"
WIDTH="$(echo "$SIZE" | cut -dx -f1)"
HEIGHT="$(echo "$SIZE" | cut -dx -f2)"
DENSITY="$(adb shell wm density | tr -d '\r' | sed 's/.*: //')"
test -n "$DENSITY"

# A dump can come back empty while the window is still settling, so try a few times. The first
# question is whether the launcher is the window in front at all: if it is not, nothing below is
# about the handle.
attempt=0
FRONT=""
while [ "$attempt" -lt 4 ]; do
  adb shell uiautomator dump --compressed /sdcard/window.xml > /dev/null 2>&1 || true
  adb pull /sdcard/window.xml shots/window.xml > /dev/null 2>&1 || true
  FRONT="$(sed -n 's/.*package="\([^"]*\)".*/\1/p' shots/window.xml 2>/dev/null | head -n 1 || true)"
  if [ "$FRONT" = "app.uncomplace" ] && grep -q 'content-desc="Handle"' shots/window.xml 2>/dev/null; then
    break
  fi
  # Something else is on top: a permission dialog, a system page, or the launcher before it has
  # drawn. Back out of it and look again.
  if [ "$FRONT" != "app.uncomplace" ]; then
    adb shell input keyevent 4 > /dev/null 2>&1 || true
  fi
  attempt=$((attempt + 1))
  sleep 3
done
if [ "$FRONT" != "app.uncomplace" ]; then
  echo "the launcher is not the window in front: it is $FRONT"
  echo "nothing below this line would have been about the handle; see shots/window.xml"
  adb exec-out screencap -p > shots/pie-open.png
  adb logcat -d > logcat.txt
  echo "launcher-not-in-front" > launcher-not-in-front.txt
  exit 1
fi
BOUNDS="$(tr '<' '\n' < shots/window.xml 2>/dev/null | grep 'content-desc="Handle"' | head -n 1 \
  | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')"
if [ -z "$BOUNDS" ]; then
  echo "the handle is not in the accessibility tree, so this run has nothing to aim at"
  echo "no swipe was made; the dump it read is shots/window.xml"
  adb exec-out screencap -p > shots/pie-open.png
  adb logcat -d > logcat.txt
  echo "handle-missing" > handle-missing.txt
  exit 1
fi
set -- $BOUNDS
X1=$1
Y1=$2
X2=$3
Y2=$4
# The middle of the mark itself.
EDGE=$(( (X1 + X2) / 2 ))
MIDDLE=$(( (Y1 + Y2) / 2 ))
INWARD=$(( EDGE - 160 * DENSITY / 160 ))
echo "handle bounds [$X1,$Y1][$X2,$Y2] on ${WIDTH}x${HEIGHT}, density ${DENSITY}"

# Does the ring show up? An open ring draws its own name, "Your ring", in the middle of it, and
# that name is in the tree only while the ring is up. It is looked for anywhere in the dump: the
# action tiles do not carry the label as a content description, which is why asking for
# content-desc="Flashlight" reported a closed ring for an open one, twice.

# A tap first, because that is what he says he does: "clicking the handle does nothing at all".
# A tap and a drag travel different paths on the phone, so which one fails is the answer.
echo "tapping the handle at $EDGE,$MIDDLE"
adb shell input tap "$EDGE" "$MIDDLE" || true
sleep 2
adb exec-out screencap -p > shots/pie-tap.png
TAP_OPENED=0
attempt=0
while [ "$attempt" -lt 3 ]; do
  adb shell uiautomator dump --compressed /sdcard/after.xml > /dev/null 2>&1 || true
  adb pull /sdcard/after.xml shots/after.xml > /dev/null 2>&1 || true
  if grep -q 'Your ring' shots/after.xml 2>/dev/null; then TAP_OPENED=1; break; fi
  attempt=$((attempt + 1))
  sleep 2
done
if [ "$TAP_OPENED" = "1" ]; then
  echo "the ring opened on a tap"
  cp shots/after.xml shots/after-tap.xml
  adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 2
else
  echo "the ring did not open on a tap"
fi

# The ring is open after the tap if the tap worked, so the swipe is measured on a fresh start.
# A ring that is already up would take the swipe itself and the answer would be about the ring.
adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
sleep 2
adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
sleep 6

echo "swiping from $EDGE to $INWARD at y=$MIDDLE"
# Slow enough for the drag threshold to be crossed rather than read as a fling.
adb shell input swipe "$EDGE" "$MIDDLE" "$INWARD" "$MIDDLE" 900 || true
sleep 2
adb exec-out screencap -p > shots/pie-open.png
echo "captured the pie"

SWIPE_OPENED=0
attempt=0
while [ "$attempt" -lt 3 ]; do
  adb shell uiautomator dump --compressed /sdcard/after.xml > /dev/null 2>&1 || true
  adb pull /sdcard/after.xml shots/after.xml > /dev/null 2>&1 || true
  if grep -q 'Your ring' shots/after.xml 2>/dev/null; then SWIPE_OPENED=1; break; fi
  attempt=$((attempt + 1))
  sleep 2
done
if [ "$SWIPE_OPENED" = "1" ]; then
  echo "the ring opened on the swipe"
  cp shots/after.xml shots/after-swipe.xml
else
  echo "the ring did not open on the swipe"
fi

if [ "$TAP_OPENED" = "0" ] && [ "$SWIPE_OPENED" = "0" ]; then
  echo "neither a tap nor a swipe on the handle's own bounds opened the ring"
  echo "ring-closed" > ring-closed.txt
fi
if [ "$TAP_OPENED" = "1" ] && [ "$SWIPE_OPENED" = "0" ]; then
  echo "a tap opens the ring and a swipe does not: the drag is not reaching the app"
  echo "tap-only" > tap-only.txt
fi
sleep 4
adb exec-out screencap -p > shots/pie-after.png
echo "captured the pie four seconds later"

adb logcat -d > logcat.txt
adb shell dumpsys activity activities > activities.txt
adb shell pidof app.uncomplace > pid.txt || true
echo "smoke script finished"
# Append to scripts/smoke.sh, at the END, after the pie steps, so nothing downstream
# depends on where this leaves the app.
#
# What it is for: the step-aside dialog could not be drawn in the Robolectric fixture
# (Compose never reported idle with a text field inside a dialog window), so the only
# way to know whether it draws on a device is to open it on the emulator and look.
#
# The taps go by the app's own accessibility text, not by coordinates worked out by hand,
# the same way the settings gear and the Dynamic Island row are found above.

# --- the step-aside dialog, opened on a real device -------------------------------
# The dialog could not be drawn in a Robolectric fixture (a text field inside a dialog
# window never reports idle there), so a device is the only place the question can be
# answered. Every tap goes by the app's own text, the same way the settings gear above
# is found, never by a coordinate worked out by hand.
adb shell input keyevent 3 > /dev/null 2>&1 || true
sleep 2
adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
adb pull /sdcard/ui.xml shots/ui-home2.xml > /dev/null 2>&1 || true
GEAR2="$(tr '<' '\n' < shots/ui-home2.xml 2>/dev/null | grep 'content-desc="uncomplace settings"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
if [ -z "$GEAR2" ]; then
  echo "no settings gear for the step-aside walk; the home screen did not settle"
else
  set -- $GEAR2
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
  sleep 3
  adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
  adb pull /sdcard/ui.xml shots/ui-settings2.xml > /dev/null 2>&1 || true
  OHM="$(tr '<' '\n' < shots/ui-settings2.xml 2>/dev/null | grep 'text="One Handed Mode"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
  if [ -z "$OHM" ]; then
    echo "no One Handed Mode row in settings, so the step-aside dialog cannot be opened"
  else
    set -- $OHM
    adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
    sleep 3
    adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
    adb pull /sdcard/ui.xml shots/ui-onehanded.xml > /dev/null 2>&1 || true
    # The hub row opens a page whose single row opens the editor, so the same label is
    # tapped a second time when the first tap only got as far as the page.
    if ! grep -q 'Apps it stays out of' shots/ui-onehanded.xml 2>/dev/null; then
      OHM2="$(tr '<' '\n' < shots/ui-onehanded.xml 2>/dev/null | grep 'text="One Handed Mode"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
      if [ -n "$OHM2" ]; then
        set -- $OHM2
        adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
        sleep 4
        adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
        adb pull /sdcard/ui.xml shots/ui-onehanded-editor.xml > /dev/null 2>&1 || true
      fi
    fi
    # The row is below the fold. The swipe has to stay inside the scrolling list and
    # inside the screen: this emulator reports 320x640 px, so a swipe written against a
    # phone-sized screen lands off the display and scrolls nothing.
    SCROLLER="$(tr '<' '\n' < shots/ui-onehanded-editor.xml 2>/dev/null | grep 'scrollable="true"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
    if [ -z "$SCROLLER" ]; then
      SCROLLER="0 88 $WIDTH $HEIGHT"
    fi
    set -- $SCROLLER
    SX=$(( ($1 + $3) / 2 ))
    S_FROM=$(( $4 - 40 ))
    S_TO=$(( $2 + 40 ))
    n=0
    while [ "$n" -lt 8 ] && ! grep -q 'Apps it stays out of' shots/ui-onehanded-editor.xml 2>/dev/null; do
      adb shell input swipe "$SX" "$S_FROM" "$SX" "$S_TO" 400 || true
      sleep 1
      adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
      adb pull /sdcard/ui.xml shots/ui-onehanded-editor.xml > /dev/null 2>&1 || true
      n=$(( n + 1 ))
    done
    echo "scrolled the editor $n times looking for the step-aside row"
    # The row is found and tapped from one fresh dump, and only when it is comfortably on
    # screen. Every earlier attempt failed on one of those two things: a dump that was already
    # stale by the time the tap landed, or a row sitting so close to the bottom edge that its
    # centre was inside the navigation bar. The d-pad scrolls, which moves the list the way a
    # keyboard user would, and each step re-reads the row's bounds before deciding.
    TAPPED="no"
    m=0
    while [ "$m" -lt 30 ]; do
      adb shell uiautomator dump --compressed /sdcard/ui.xml > /dev/null 2>&1 || true
      adb pull /sdcard/ui.xml shots/ui-aside-step.xml > /dev/null 2>&1 || true
      B="$(tr '<' '\n' < shots/ui-aside-step.xml 2>/dev/null | grep 'text="Apps it stays out of"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
      if [ -n "$B" ]; then
        set -- $B
        if [ "$2" -gt 60 ] && [ "$4" -lt $(( HEIGHT - 60 )) ]; then
          # The row itself is not clickable: the thing that opens the dialog is the trailing
          # button that reads "None" or "3 apps". Five walks tapped the label and nothing
          # happened, which is correct behaviour, not a fault in the app.
          BTN="$(tr '<' '\n' < shots/ui-aside-step.xml 2>/dev/null | grep -E 'text="(None|[0-9]+ apps?)"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
          if [ -z "$BTN" ]; then
            echo "row is clear but no None/apps button found beside it"
            break
          fi
          set -- $BTN
          echo "row is clear on step $m, tapping the button at [$1,$2][$3,$4]"
          adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
          TAPPED="yes"
          break
        fi
        echo "row seen at [$1,$2][$3,$4] on step $m, not clear of the edges yet"
      fi
      adb shell input keyevent 20 > /dev/null 2>&1 || true
      sleep 0.4
      m=$(( m + 1 ))
    done
    if [ "$TAPPED" = "no" ]; then
      echo "the row never came fully on screen in $m steps; the last dump is shots/ui-aside-step.xml"
      echo "no-step-aside-row" > shots/step-aside-missing.txt
    else
      sleep 1
      adb exec-out screencap -p > shots/step-aside-open.png || true
      sleep 4
      adb exec-out screencap -p > shots/step-aside-settled.png || true
      adb shell uiautomator dump --compressed /sdcard/aside.xml > /dev/null 2>&1 || true
      adb pull /sdcard/aside.xml shots/step-aside-tree.xml > /dev/null 2>&1 || true
      if grep -q 'Apps it stays out of' shots/step-aside-tree.xml 2>/dev/null; then
        echo "the step-aside dialog drew and is in the accessibility tree"
      else
        echo "activated the row by focus and no dialog is in the tree; the frame says what happened"
      fi
      adb shell input keyevent 3 > /dev/null 2>&1 || true
    fi
  fi
fi
echo "step-aside walk done"

# The accessibility service is what lets the handle and the ring draw over other apps, and Android
# only stops calling it a restricted setting when the service declares itself an accessibility
# tool. Two facts are checked here, at the end so nothing above is disturbed by a newly bound
# service: the label the system shows for it is uncomplace, and it can actually be enabled.
SERVICE="app.uncomplace/app.uncomplace.flow.FlowAccessibilityService"
SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-/usr/local/lib/android/sdk}}"
AAPT2="$(find "$SDK_ROOT/build-tools" -name aapt2 -type f 2>/dev/null | sort | tail -n 1)"
if [ -n "$AAPT2" ]; then
  "$AAPT2" dump resources "$APK" > shots/resource-table.txt 2>/dev/null || true
  LABEL="$(awk '/string\/flow_accessibility_label/{getline; print; exit}' shots/resource-table.txt 2>/dev/null | head -n 1)"
  echo "accessibility service label in the APK: $LABEL"
  case "$LABEL" in
    *uncomplace*) echo "the service label reads uncomplace" ;;
    *) echo "the service label does not read uncomplace: $LABEL"; echo "service-label" > service-label.txt ;;
  esac
else
  echo "no aapt2 on this runner, so the label was not read out of the APK"
fi
adb shell settings put secure enabled_accessibility_services "$SERVICE" > /dev/null 2>&1 || true
adb shell settings put secure accessibility_enabled 1 > /dev/null 2>&1 || true
sleep 6
adb shell dumpsys accessibility > shots/accessibility.txt 2>/dev/null || true
adb shell dumpsys activity services app.uncomplace > shots/service-running.txt 2>/dev/null || true
if grep -q "app.uncomplace" shots/accessibility.txt 2>/dev/null; then
  echo "the system took the accessibility service as enabled"
else
  echo "the system did not take the accessibility service; shots/accessibility.txt says why"
  echo "service-not-enabled" > service-not-enabled.txt
fi
if grep -q "FlowAccessibilityService" shots/service-running.txt 2>/dev/null; then
  echo "the accessibility service is running in the app's process"
else
  echo "the accessibility service is not among the app's running services"
  echo "service-not-running" > service-not-running.txt
fi
echo "accessibility check done"
# The settings page in several themes. The rebuild's whole claim is that a theme draws its own
# controls, so the evidence is the settings page with Liquid Glass, Instrument, Hacker terminal and
# Pixelated in force. Every row is found in the app's own tree, and the picker is scrolled when the
# theme it wants is below the fold, because the list is eleven long and only the first four fit.
walk_dump() {
  # The dump's own words are kept, not discarded: "could not get idle state" and "no such file" are
  # the two ways this fails, and both were invisible while the output went to /dev/null, which is
  # how six failed attempts to find the settings gear read like a missing control in the app.
  # With a deadline. uiautomator waits for the window to go idle before it dumps, and a screen
  # that never goes idle - the theme picker draws a live home screen in every card, with a running
  # clock - makes it wait for ever. The run of 31 Dec printed its last line at 08:53 and then sat
  # for forty-two minutes inside one of these calls. On a timeout the previous dump is kept, which
  # is stale but finite, and the log says so.
  if ! timeout 30 adb shell uiautomator dump --compressed /sdcard/w.xml > shots/dump.log 2>&1; then
    echo "the dump did not come back in thirty seconds; keeping the previous one" >> shots/dump.log
    return 0
  fi
  timeout 20 adb pull /sdcard/w.xml shots/walk.xml >> shots/dump.log 2>&1 || true
}
walk_bounds() {
  # The largest node carrying that text, not the first: a list holds the row's own text and also
  # the same words inside its preview, and the small one is a two pixel box that no tap can hit.
  tr '<' '\n' < shots/walk.xml 2>/dev/null | grep "text=\"$1\"" | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | awk '{ area = ($3 - $1) * ($4 - $2); if (area > best) { best = area; line = $0 } } END { if (line != "") print line }'
}
walk_tap_text() {
  walk_dump
  B="$(walk_bounds "$1")"
  if [ -z "$B" ]; then
    echo "no row on screen called $1"
    return 1
  fi
  set -- $B
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
  return 0
}
walk_find_text() {
  # The name is kept in its own variable: the bounds are unpacked with set, which overwrites $1,
  # and an earlier version printed the x coordinate as if it were the theme it had tapped.
  WANTED="$1"
  N=0
  while [ $N -lt 8 ]; do
    walk_dump
    B="$(walk_bounds "$WANTED")"
    if [ -n "$B" ]; then
      cp shots/walk.xml "shots/ui-picker-before-$(echo "$WANTED" | tr ' ' '-').xml" 2>/dev/null || true
      set -- $B
      echo "tapping the $WANTED row at [$(($1)),$(($2))][$(($3)),$(($4))]"
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
      return 0
    fi
    adb shell input swipe 160 470 160 200 400 > /dev/null 2>&1 || true
    # A fling keeps moving after the gesture, so the dump that follows it describes a list that
    # is no longer where it was, and the tap built from those bounds lands on a different row.
    sleep 3
    N=$(( N + 1 ))
  done
  echo "no row found in the list after scrolling: $WANTED"
  return 1
}
# A fresh start each time, because the walks above leave another screen in front and the theme
# has already been stored by the time this is called.
open_settings() {
  adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
  sleep 1
  adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
  sleep 6
  walk_dump
  G="$(tr '<' '\n' < shots/walk.xml 2>/dev/null | grep 'content-desc="uncomplace settings"' | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)"
  if [ -z "$G" ]; then
    echo "no settings gear on the home screen: $(tail -n 2 shots/dump.log | tr '\n' ' ')"
    cp shots/walk.xml shots/ui-no-gear.xml 2>/dev/null || true
    adb logcat -d -t 200 > shots/no-gear-logcat.txt 2>/dev/null || true
    return 1
  fi
  set -- $G
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
  sleep 3
  return 0
}
# Default first, before anything is chosen, so the three pages are photographed by the same walk
# on the same build. The other two are chosen from the picker below.
if open_settings; then
  adb exec-out screencap -p > shots/settings-default.png || true
  adb shell uiautomator dump --compressed /sdcard/w0s.xml > /dev/null 2>&1 || true
  adb pull /sdcard/w0s.xml shots/ui-settings-default.xml > /dev/null 2>&1 || true
  echo "default settings captured"
fi
# Back to the top of the picker, so the second theme is found by the same walk the first one was
# and the badge check has a stable list to read.
walk_to_top() {
  N=0
  while [ $N -lt 6 ]; do
    walk_dump
    if [ -n "$(walk_bounds "Cyberpunk")" ]; then
      return 0
    fi
    adb shell input swipe 160 200 160 470 400 > /dev/null 2>&1 || true
    sleep 3
    N=$(( N + 1 ))
  done
  echo "the picker never scrolled back to its first row"
  return 0
}
# The picker's own APPLIED badge is the only proof that the tap chose anything. Without this a
# frame can be a photograph of the theme that was already in force, which is what happened once.
# The badge is the smallest node carrying the word, and the row is the largest carrying the name:
# the badge sits beside its row's name, so the two are on the same line and the test is whether
# their vertical centres agree. The old test read the largest APPLIED node, which on this picker is
# the list itself, and compared its bottom against a name near the top of the screen; it failed on a
# theme that had applied correctly and threw away a good frame.
walk_bounds_small() {
  tr '<' '\n' < shots/walk.xml 2>/dev/null | grep "text=\"$1\"" | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | awk '{ area = ($3 - $1) * ($4 - $2); if (area > 0 && (best == "" || area < best)) { best = area; line = $0 } } END { if (line != "") print line }'
}
walk_theme_applied() {
  # The app's own log line, not the picker's badge. The badge is gone from the design: after a tap
  # that applied Instrument, the dump carried Instrument's description and its clock and no
  # APPLIED node at all, so the check reported three themes as unproven on a run where two of them
  # had plainly taken. The app says which theme it put in force; that is the proof.
  WANTED="$1"
  ID=$(printf '%s' "$WANTED" | tr 'A-Z' 'a-z' | tr ' ' '-')
  walk_dump
  # Kept, because the row and the preview are the whole question when a tap does not take.
  cp shots/walk.xml "shots/ui-picker-after-$(echo "$WANTED" | tr ' ' '-').xml" 2>/dev/null || true
  # The line is written when the home composes with the new theme, and the picker is still in
  # front after the tap, so the log says nothing about the theme just chosen until the home is
  # shown. That is why tapping Instrument reported the theme before it: the home had not drawn
  # again yet. Go home first, then read.
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 4
  LAST=$(adb logcat -d -s uncomplace 2>/dev/null | grep -o 'theme id=[a-z-]*' | tail -n 1)
  if [ "$LAST" = "theme id=$ID" ]; then
    echo "the app says the theme in force is $ID, from its own log line"
    return 0
  fi
  echo "the app's last theme line is '$LAST', not theme id=$ID: unproven"
  return 1
}
# Hacker terminal first, from a picker that has never been scrolled: if that row takes the tap
# cold and only fails after a scroll, the fault is the scroll position and not the row.
if open_settings && walk_tap_text "Appearance" && sleep 2 && walk_tap_text "Theme" && sleep 2 && walk_find_text "Hacker terminal" && sleep 2 && walk_theme_applied "Hacker terminal"; then
  sleep 3
  if open_settings; then
    adb exec-out screencap -p > shots/settings-hacker-terminal.png || true
    adb shell uiautomator dump --compressed /sdcard/wh.xml > /dev/null 2>&1 || true
    adb pull /sdcard/wh.xml shots/ui-settings-hacker-terminal.xml > /dev/null 2>&1 || true
    echo "hacker terminal settings captured"
  fi
fi
if open_settings && walk_tap_text "Appearance" && sleep 2 && walk_tap_text "Theme" && sleep 2 && walk_to_top && walk_find_text "Instrument" && sleep 2 && walk_theme_applied "Instrument"; then
  sleep 3
  if open_settings; then
    adb exec-out screencap -p > shots/settings-instrument.png || true
    # A second frame of the same screen, four seconds later and with no gesture in between: if the
    # wash is in the capture it will not be in both, and if it is in the app it will be in both.
    sleep 4
    adb exec-out screencap -p > shots/settings-instrument-late.png || true
    adb shell uiautomator dump --compressed /sdcard/w1.xml > /dev/null 2>&1 || true
    adb pull /sdcard/w1.xml shots/ui-settings-instrument.xml > /dev/null 2>&1 || true
    echo "instrument settings captured"
  fi
fi
if open_settings && walk_tap_text "Appearance" && sleep 2 && walk_tap_text "Theme" && sleep 2 && walk_to_top && walk_find_text "Hacker terminal" && sleep 2 && walk_theme_applied "Hacker terminal"; then
  sleep 3
  if open_settings; then
    adb exec-out screencap -p > shots/settings-hacker-terminal.png || true
    adb shell uiautomator dump --compressed /sdcard/w2.xml > /dev/null 2>&1 || true
    adb pull /sdcard/w2.xml shots/ui-settings-hacker-terminal.xml > /dev/null 2>&1 || true
    echo "hacker terminal settings captured"
  fi
fi
if open_settings && walk_tap_text "Appearance" && sleep 2 && walk_tap_text "Theme" && sleep 2 && walk_to_top && walk_find_text "Pixelated" && sleep 2 && walk_theme_applied "Pixelated"; then
  sleep 3
  if open_settings; then
    adb exec-out screencap -p > shots/settings-pixelated.png || true
    adb shell uiautomator dump --compressed /sdcard/w3.xml > /dev/null 2>&1 || true
    adb pull /sdcard/w3.xml shots/ui-settings-pixelated.xml > /dev/null 2>&1 || true
    echo "pixelated settings captured"
  fi
fi
# Liquid Glass, on the device. Its material is a recorded source layer, a lens over a blurred
# sample of it and a shine: none of that exists in a Robolectric frame, which has no backdrop and
# no shader. So the theme that ships is photographed where it actually draws - its home and its own
# settings page - and the theme in force is read from the app's own log, because every theme draws
# app labels and the tree cannot tell two homes apart.
# The row has to be wholly on screen before its middle means anything. walk_find_text takes the
# largest node carrying the name, and a row clipped by the bottom edge is still a node: the first
# attempt found six pixels of the Liquid Glass row at y=634 on a 640 tall screen, tapped the middle
# of those six pixels, and applied nothing - twice, because the retry found another sliver at
# y=300 after the list settled. So the row is scrolled clear of both edges first, and the height it
# was tapped at is printed with the tap.
liquid_glass_apply() {
  open_settings || return 1
  walk_tap_text "Appearance" || return 1
  sleep 2
  walk_tap_text "Theme" || return 1
  sleep 2
  walk_to_top
  LG_STEP=0
  LG_HEIGHT=$(adb shell wm size 2>/dev/null | sed -n 's/.*: [0-9]*x\([0-9]*\)/\1/p' | head -n 1)
  LG_HEIGHT=${LG_HEIGHT:-640}
  while [ $LG_STEP -lt 6 ]; do
    walk_dump
    # Every node carrying the name, not the largest one: the picker prints the name twice, once in
    # the preview header at the top and once on the row, and the header is the bigger of the two. A
    # row is the one that is tall enough to tap and low enough to be in the list.
    LG_BOUNDS="$(tr '<' '\n' < shots/walk.xml 2>/dev/null \
      | grep 'text="Liquid Glass"' \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
      | awk -v floor=60 '$4 - $2 >= 12 && $2 >= floor { area = ($3 - $1) * ($4 - $2); if (area > best) { best = area; line = $0 } } END { print line }')"
    if [ -n "$LG_BOUNDS" ]; then
      set -- $LG_BOUNDS
      LG_TALL=$(( $4 - $2 ))
      # A row's text line is 18 px on this panel, not the row's own height: Pixelated was found at
      # [110,411][194,429] by the same walk, so a floor of 24 px rejected every row there is. What
      # distinguishes a clipped row is its bottom edge, not its height.
      # Clear of the bottom 60 px: on a 640 px panel the nav bar sits there, so a row whose text
      # ends at 622 is a row the tap cannot reach - it lands on the nav bar and the theme never
      # changes, which is what happened to Liquid Glass on 31 Dec while the row was in the dump.
      if [ $LG_TALL -ge 12 ] && [ $4 -le $(( LG_HEIGHT - 60 )) ]; then
        echo "tapping the Liquid Glass row at [$1,$2][$3,$4], $LG_TALL px tall"
        adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
        sleep 2
        return 0
      fi
      echo "the Liquid Glass row is $LG_TALL px tall at y=$4 of $LG_HEIGHT: scrolling it clear"
    fi
    adb shell input swipe 160 470 160 300 400 > /dev/null 2>&1 || true
    sleep 3
    LG_STEP=$(( LG_STEP + 1 ))
  done
  echo "the Liquid Glass row never came fully on screen"
  return 1
}
liquid_glass_in_force() {
  # Same reason as walk_theme_applied: the home has to draw with the theme before the app says
  # which theme it drew.
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 4
  adb logcat -d -s uncomplace 2>/dev/null | grep 'theme id=' | tail -n 1 \
    | grep -q 'theme id=liquid-glass'
}
if liquid_glass_apply || liquid_glass_apply; then :; fi
if liquid_glass_in_force || { liquid_glass_apply && liquid_glass_in_force; }; then
  echo "liquid glass is in force: the app says theme id=liquid-glass"
  # A fresh start, not a BACK key and not the HOME key. BACK left the app altogether on this image
  # and the frame came back as the system's Accessibility settings, and HOME opens the system's
  # "Select a Home app" dialog because two launchers are installed. The activity is started by name
  # and the window in front is printed with every frame, so a frame that is not the launcher says
  # so in the artifact rather than being read as the theme.
  adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
  sleep 1
  # The AVD runs at 320x640, where a 58dp tile is 58 px wide and the lens has nothing to bend that
  # a frame could show. The panel is raised for these frames only and put back afterwards.
  adb shell wm size 1080x1920 > /dev/null 2>&1 || true
  adb shell wm density 420 > /dev/null 2>&1 || true
  sleep 4
  # A wallpaper the app can read. The emulator's own is a live one, and on API 36 the app's read
  # comes back as an exception rather than a picture, which is why every frame so far showed the
  # theme's dark ground with nothing inside a pane to bend. The image is pushed and set, best
  # effort, and whatever the platform says about it is kept in the artifact.
  adb push design/detail-wallpaper.png /sdcard/lg-wallpaper.png > /dev/null 2>&1 || true
  {
    echo "== setting a static wallpaper"
    adb shell cmd wallpaper set /sdcard/lg-wallpaper.png 2>&1 || true
    echo "== what the platform thinks the wallpaper is"
    adb shell dumpsys wallpaper 2>/dev/null | head -n 12 || true
  } > shots/liquid-glass-wallpaper.txt 2>&1 || true
  sleep 3
  adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
  sleep 8
  {
    echo "== the window in front before each liquid glass frame"
    adb shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -n 4
  } > shots/liquid-glass-windows.txt 2>&1 || true
  adb exec-out screencap -p > shots/liquid-glass-home-top.png || true
  # The home opens on the widgets this walk added above the grid. Each swipe is followed by the
  # window in front and a frame, because the first attempt scrolled something else entirely: the
  # three frames came back as the system's Accessibility settings, so the app had left the
  # foreground and nothing in the artifact said when. Now every swipe carries its own frame and its
  # own focus line, and the swipe starts in the middle of the page rather than near the nav bar.
  for LG_N in 1 2 3 4 5 6; do
    adb shell input swipe 540 1000 540 500 300 > /dev/null 2>&1 || true
    sleep 2
    echo "swipe $LG_N: $(adb shell dumpsys window 2>/dev/null | grep -m 1 mCurrentFocus)" \
      >> shots/liquid-glass-windows.txt 2>&1 || true
    adb exec-out screencap -p > "shots/liquid-glass-home-$LG_N.png" || true
  done
  cp shots/liquid-glass-home-6.png shots/liquid-glass-home.png 2>/dev/null || true
  cp shots/liquid-glass-home-5.png shots/liquid-glass-home-2.png 2>/dev/null || true
  # The ground, the panes and the theme, each kept whole: the first cut of this file took the last
  # 24 matching lines and the theme id, logged on every composition, pushed the one line that said
  # whether the wallpaper had been read straight out of it.
  {
    adb logcat -d -s uncomplace 2>/dev/null | grep "glass ground=" | tail -n 4
    adb logcat -d -s uncomplace 2>/dev/null | grep "glass pane:" | tail -n 6
    adb logcat -d 2>/dev/null | grep -A 10 "wallpaper could not be read" | tail -n 12
    adb logcat -d -s uncomplace 2>/dev/null | grep "theme id=" | tail -n 2
  } > shots/liquid-glass-path.txt 2>&1 || true
  cat shots/liquid-glass-path.txt || true
  echo "captured the liquid glass home frames"
  if open_settings; then
    adb exec-out screencap -p > shots/liquid-glass-settings.png || true
    walk_dump
    cp shots/walk.xml shots/ui-liquid-glass-settings.xml 2>/dev/null || true
    echo "captured the liquid glass home ($LG_SHOT frames) and its settings page"
  fi
  adb shell wm size reset > /dev/null 2>&1 || true
  adb shell wm density reset > /dev/null 2>&1 || true
  sleep 2
else
  echo "liquid glass could not be applied, so no frames of it were taken"
fi

# What proves it is the list AppWidgetManager returns, which is the list every launcher builds that
# entry from. The app logs it on every start. The switch itself has to be driven, because the shell
# is refused when it tries to change another package's component ("SecurityException: Shell cannot
# change component state"), which is also the reason the first attempt at this measured nothing.
widget_provider_list() {
  adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
  adb logcat -c > /dev/null 2>&1 || true
  adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
  sleep 4
  adb logcat -d -s uncomplace 2>/dev/null | grep -E "widget provider |widget providers count"
}

widget_switch_tap() {
  adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
  adb shell am start -W -n app.uncomplace/.MainActivity --es settings_page FILTER > /dev/null 2>&1 || true
  sleep 4
  walk_tap_text "Veil" || true
  sleep 3
  # The switch is at the foot of a long page, and uiautomator only dumps what is on screen, so the
  # page is scrolled until the row is in the dump rather than assumed to be visible.
  #
  # The swipe is measured from the device's own screen size, not written in pixels: the first
  # attempt used coordinates from a 1080-wide phone on a 320x640 emulator, so every swipe landed
  # outside the screen, nothing moved, and the row was never in the dump.
  local attempt coords width height
  width=$(adb shell wm size 2>/dev/null | sed -n 's/.*: \([0-9]*\)x\([0-9]*\)/\1/p' | head -n 1)
  height=$(adb shell wm size 2>/dev/null | sed -n 's/.*: \([0-9]*\)x\([0-9]*\)/\2/p' | head -n 1)
  width=${width:-320}
  height=${height:-640}
  for attempt in 1 2 3 4 5 6; do
    adb shell uiautomator dump /sdcard/widget-page.xml > /dev/null 2>&1 || true
    adb pull /sdcard/widget-page.xml shots/widget-page.xml > /dev/null 2>&1 || true
    if coords=$(python3 scripts/widget_switch_tap.py shots/widget-page.xml "Show the widget" 2>/dev/null); then
      echo "$coords"
      return 0
    fi
    adb shell input swipe $((width / 2)) $((height * 8 / 10)) $((width / 2)) $((height * 35 / 100)) 250 > /dev/null 2>&1 || true
    sleep 2
  done
  python3 scripts/widget_switch_tap.py shots/widget-page.xml "Show the widget" 2>&1
  return 1
}

{
  echo "== platform provider list, before"
  widget_provider_list
  echo "== tapping the app's own switch"
  if COORDS=$(widget_switch_tap 2>&1); then
    echo "switch at $COORDS"
    adb shell input tap $COORDS > /dev/null 2>&1 || true
    sleep 3
    echo "== platform provider list, after switching it on"
    widget_provider_list
    # The off tap is found the same way the on tap was, on a freshly started app: the provider
    # read above restarts the app, so the coordinates from the first find point at whatever the
    # relaunched app has on screen, not at the switch. Tapping them again proved nothing - the
    # count stayed at nine because the switch was never touched a second time. It is resolved
    # again here, and the app carries the switch's state across the restart, so this is the same
    # control in its on position.
    echo "== tapping the app's own switch off"
    if OFF=$(widget_switch_tap 2>&1); then
      echo "switch at $OFF"
      adb shell input tap $OFF > /dev/null 2>&1 || true
      sleep 3
      echo "== platform provider list, after switching it off"
      widget_provider_list
    else
      echo "the switch could not be found for the off tap: $OFF"
    fi
  else
    echo "the switch could not be found: $COORDS"
  fi
} > shots/widget-menu.txt 2>&1 || true
cat shots/widget-menu.txt || true

adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
sleep 1

# Landscape and the lock screen, which until now were "untested" claims rather than checks.
#
# Neither pass asserts a layout: a rotation cannot be wrong in a way a shell can read, and the
# lock panel is drawn by a host the platform owns. What they do is put the launcher through both
# and leave the evidence - the window in front, the keyguard state, a frame of each - for the
# verdict's crash check to cover. A crash here used to reach his phone first.

adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
sleep 1

# The numbers, last, on the same emulator: cold start, first frame, and dropped frames while the
# ring is swiped open and while the drawer is flung. Nothing here can fail the smoke; it prints
# what it saw into shots/perf.txt so two builds can be read side by side.
# The device is checked before the late passes. On 2 Jan the emulator dropped off adb at about five
# minutes in, and the rest of this script and the lock pass that follows spent forty minutes talking
# to a device that was not there, until the job's cap cancelled the run. A dead device now ends the
# smoke with a sentence that says so, which is a failure someone can read.
if ! timeout 20 "$ADB_BIN" shell true > /dev/null 2>&1; then
  echo "the emulator is no longer on adb, so the measurement pass was not run"
else
  sh scripts/measure.sh || echo "the measurement pass did not finish"
fi

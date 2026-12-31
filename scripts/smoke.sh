#!/bin/sh
# Starts the release APK on a booted emulator and leaves the evidence for the verdict step.
#
# This is a file rather than an inline block because the emulator action runs its script one line
# at a time through sh -c, so a multi-line if/fi is a syntax error there. Everything here is
# single statements on purpose.
set -eu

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

# The veil on the device. He said at 11:23 that he sees no effect, and the arithmetic says it
# cannot be invisible if it is on the screen: a 60 per cent black stripe over his own #241012
# ground takes red from 36 to 14. So the question is whether the overlay window is there at all.
# The overlay grant is the one thing no tap can give, so it is granted here; the veil is then
# switched on from its own page, and the window list is the proof rather than the frame.
adb shell appops set app.uncomplace SYSTEM_ALERT_WINDOW allow > /dev/null 2>&1 || true
adb shell dumpsys window windows > shots/windows-before-veil.txt 2>/dev/null || true
veil_switch_tap() {
  # The section header and the row are both called "Privacy veil", and this design prints labels
  # in caps, so the first run's exact match for the mixed-case name found nothing on a page that
  # was showing the section all along. The header's y is found case-insensitively, then the
  # switch is the checkable node below it, and the tap goes to that node's own centre. Tapping
  # the row's right edge instead lands on the label, which is the mistake that cost four takes on
  # the Action Center switch.
  VEIL_HEADER_Y=""
  VEIL_STEP=0
  while [ $VEIL_STEP -lt 7 ]; do
    walk_dump
    # The first dump is kept as its own artifact: if the section is never found, this is the page
    # the job was actually looking at, which is what the last attempt was missing.
    if [ $VEIL_STEP -eq 0 ]; then cp shots/walk.xml shots/ui-filter-page.xml 2>/dev/null || true; fi
    VEIL_HEADER_Y=$(tr '<' '\n' < shots/walk.xml 2>/dev/null \
      | grep -iE 'text="privacy display"' \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\2/p' \
      | sort -n | head -n 1)
    if [ -n "$VEIL_HEADER_Y" ]; then break; fi
    adb shell input swipe 160 470 160 220 400 > /dev/null 2>&1 || true
    sleep 3
    VEIL_STEP=$(( VEIL_STEP + 1 ))
  done
  if [ -z "$VEIL_HEADER_Y" ]; then echo "no Privacy display heading on the filter page after $VEIL_STEP scrolls"; return 1; fi
  VEIL_TAP=$(tr '<' '\n' < shots/walk.xml 2>/dev/null \
    | grep 'checkable="true"' \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
    | awk -v top="$VEIL_HEADER_Y" '{ if ($2 > top && (best == "" || $2 < best)) { best = $2; line = $0 } } END { print line }')
  if [ -z "$VEIL_TAP" ]; then echo "no switch below the Privacy display heading"; return 1; fi
  set -- $VEIL_TAP
  echo "tapping the veil switch at [$(($1)),$(($2))][$(($3)),$(($4))]"
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
  sleep 3
}
# The filter page is tabbed and the stripe veil is not on the first tab: the "Veil" tab is the
# black-out veil, a different feature. So every tab is opened and dumped, and the tab that carries
# a row mentioning privacy is the one the switch is on. The dumps are kept whether or not the row
# is found, so the next attempt knows where things are instead of guessing at tab names.
veil_find_tab() {
  for TAB in "Screen filter" "Permissions" "Per-app rules" "Schedules"; do
    walk_tap_text "$TAB" > /dev/null 2>&1 || continue
    sleep 2
    # Each tab is longer than the screen: the black-out veil fills the first screen of the Veil
    # tab, so the row being looked for can be several screens down and a single dump will never
    # show it. Scroll the tab, dumping as it goes, and stop on the first screen that carries it.
    STEP=0
    while [ $STEP -lt 6 ]; do
      walk_dump
      cp shots/walk.xml "shots/ui-tab-$(echo "$TAB" | tr ' ' '-')-$STEP.xml" 2>/dev/null || true
      if tr '<' '\n' < shots/walk.xml 2>/dev/null | grep -qiE 'text="[^"]*privacy|text="[^"]*veil"'; then
        echo "the privacy row is on the $TAB tab, screen $STEP"
        return 0
      fi
      adb shell input swipe 160 470 160 240 400 > /dev/null 2>&1 || true
      sleep 3
      STEP=$(( STEP + 1 ))
    done
  done
  echo "no tab on the filter page carries a privacy row"
  return 1
}
# From here the script gathers evidence and the verdict step decides what fails. `set -eu` was
# aborting it silently: on 31 Dec the run stopped after the liquid glass frames, kept going as a
# green job with no veil, landscape or lock evidence at all, and nothing said so.
set +e
echo "== evidence from here: the veil, the privacy display, landscape and the lock screen"

if open_settings && walk_tap_text "Screen filter and veil" && sleep 2 && veil_find_tab; then
  # The baseline the switch is judged against: the same home, before the display is on.
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 3
  adb exec-out screencap -p > shots/veil-off-home.png || true
  open_settings > /dev/null 2>&1 || true
  walk_tap_text "Screen filter and veil" > /dev/null 2>&1 || true
  sleep 2
  veil_find_tab > /dev/null 2>&1 || true
  veil_switch_tap || true
  # Kept whatever happens: this dump is the state the switch is actually in, which is the half of
  # the question a frame cannot answer.
  walk_dump
  cp shots/walk.xml shots/ui-veil-page.xml 2>/dev/null || true
  adb shell dumpsys window windows > shots/windows-after-veil.txt 2>/dev/null || true
  # The window list says whether the overlay is on the screen; this says whether the service that
  # draws it is alive, and the log says why it would not be. Without both, "no stripes" has two
  # very different causes that look the same from a frame.
  adb shell dumpsys activity services app.uncomplace > shots/veil-services.txt 2>/dev/null || true
  adb logcat -d -v brief > shots/veil-logcat.txt 2>/dev/null || true
  adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 2
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 4
  adb exec-out screencap -p > shots/veil-on-home.png || true
  echo "the privacy display was switched on and the home was captured under it"
  # And the arithmetic, because "I see no effect" is a claim a frame can settle.
  python3 scripts/veil_measure.py shots/veil-off-home.png shots/veil-on-home.png 2>&1 || \
    echo "the display frames could not be compared"
  # Off again, from the same row, so the pair differs in the veil and in nothing else.
  open_settings > /dev/null 2>&1 || true
  if walk_tap_text "Screen filter and veil" && sleep 2 && veil_find_tab; then
    veil_switch_tap || true
  fi
  adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 2
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 4
  adb exec-out screencap -p > shots/veil-off-home.png || true
  echo "the veil was switched off and the same home was captured without it"
fi

# The JSON page: paste, check, and the one line that says what is wrong. Every string for this page
# existed for weeks with no screen referencing them, so the page has to be opened and used on the
# emulator before anyone calls it built. The document pasted here is deliberately incomplete: the
# point of this step is that a bad document says what is wrong in one line rather than failing
# silently, and an incomplete document is the cheapest way to prove the whole path from the field
# to the verdict.
# The JSON page, reached by name rather than by walking to it: the walk to it failed once the
# page had been left, and a frame that depends on finding a row after backing out is a frame that
# disappears the next time a row moves. The activity takes the page as an extra.
# The document is handed in as base64 and the page puts it in the field itself. Typing it through
# adb lost characters on every run that tried, and a frame that depends on a hundred and twelve
# characters surviving two shells is a frame that may not arrive.
json_page() {
  adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
  # Long enough for the process to be gone before the start, so the start is a cold one: a start
  # that lands on a live task is delivered to the running instance, which is how a page named on
  # the command line opened on some runs and not others.
  sleep 3
  if [ -n "${1:-}" ]; then
    adb shell am start -W -n app.uncomplace/.MainActivity --es settings_page JSON \
      --es json_document_b64 "$1" > /dev/null 2>&1 || true
  else
    adb shell am start -W -n app.uncomplace/.MainActivity --es settings_page JSON > /dev/null 2>&1 || true
  fi
  sleep 6
}
INCOMPLETE_B64=$(printf '%s' '{"kind":"app"}' | base64 -w0)
# The page rendering is not the claim: the claim is that the field holds the document. So the
# dump has to carry a run from the document itself before any frame is taken. "Paste JSON" in the
# tree only says the page drew, and a page can draw with an empty field and pass that.
if json_page "$INCOMPLETE_B64" && walk_dump && grep -q 'Paste JSON' shots/walk.xml \
   && grep -q 'kind' shots/walk.xml; then
  if walk_bounds_small "Paste JSON" > /dev/null 2>&1 || true; then :; fi
  # The field is the largest node on the page; tapping its centre puts the cursor in it.
  walk_dump
  cp shots/walk.xml shots/ui-json-page.xml 2>/dev/null || true
  FIELD=$(tr '<' '\n' < shots/walk.xml 2>/dev/null \
    | grep 'class="android.widget.EditText"' \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
    | head -n 1)
  if [ -n "$FIELD" ]; then
    set -- $FIELD
    adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
    sleep 1
    # The quotes have to survive two shells to reach the field: a bare '{"kind":"app"}' arrives
    # with them eaten, and every check of this page so far was checking a document nobody wrote.
    # Backslashing them for the device shell is what puts real JSON in the field.
    walk_tap_text "Check the JSON" > /dev/null 2>&1 || true
    sleep 2
    adb exec-out screencap -p > shots/json-verdict.png || true
    walk_dump
    cp shots/walk.xml shots/ui-json-verdict.xml 2>/dev/null || true
    # Then add it. A document with one warning and no errors is valid, and the whole complaint
    # from the probe was that such a document could never land. If it lands, the page says so and
    # the installed list grows; the frame and the tree are the proof either way.
    walk_tap_text "Add it" > /dev/null 2>&1 || true
    sleep 2
    adb exec-out screencap -p > shots/json-added.png || true
    walk_dump
    cp shots/walk.xml shots/ui-json-added.xml 2>/dev/null || true
    # The refusal above is correct, and it is not the case the probe hit. The case that matters is
    # a document with no errors and one warning: it has to land. This one has an id and a screen,
    # so the only thing left to say about it is that it has no name, and that is a warning.
    #
    # The whole document goes to the device shell inside single quotes, so its braces, brackets
    # and quotes reach the field as written: nested quoting is the only way to get real JSON in
    # without the shell eating it.
    # Back into the page by name, not by walking: this step failed twice because the row could
    # not be found after backing out, and it is the only path that proves the grants ask.
    # The same document with one capability declared, so the page asks and the sheet can be
    # photographed with the ground behind it. The plain one proves a document lands; this one
    # proves the page asks for what the document says it needs.
    WARNING_B64=$(printf '%s' '{"kind":"app","id":"p","capabilities":["app.state"],"screens":[{"id":"m","content":{"type":"text","text":"x"}}]}' | base64 -w0)
    if json_page "$WARNING_B64" && sleep 1 && walk_dump && grep -q 'Paste JSON' shots/walk.xml \
       && grep -q 'screens' shots/walk.xml; then
      walk_dump
      FIELD=$(tr '<' '\n' < shots/walk.xml 2>/dev/null \
        | grep 'class="android.widget.EditText"' \
        | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
        | head -n 1)
      if [ -n "$FIELD" ]; then
        set -- $FIELD
        adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
        sleep 1
        walk_tap_text "Check the JSON" > /dev/null 2>&1 || true
        sleep 2
        adb exec-out screencap -p > shots/json-warning.png || true
        walk_dump
        cp shots/walk.xml shots/ui-json-warning.xml 2>/dev/null || true
        walk_tap_text "Add it" > /dev/null 2>&1 || true
        sleep 2
        adb exec-out screencap -p > shots/json-landed.png || true
        walk_dump
        cp shots/walk.xml shots/ui-json-landed.xml 2>/dev/null || true
        # The sheet asks about the capability the document declared. Both answers are taken: the
        # sheet itself, then Allow, then the app page that says what it now holds.
        walk_tap_text "Allow these" > /dev/null 2>&1 || true
        sleep 2
        adb exec-out screencap -p > shots/json-allowed.png || true
        walk_dump
        cp shots/walk.xml shots/ui-json-allowed.xml 2>/dev/null || true
        echo "a document with one warning was pasted, checked, added, and its capability asked about"
      fi
    fi
    echo "the JSON page was opened, a document pasted, checked and added"
    # The app page itself, opened by name, with the tree and the frame taken together. A tap that
    # lands somewhere other than what is drawn is the one defect that cannot be seen in a
    # screenshot alone: the tree carries the layout bounds, the frame carries the drawing, and the
    # two together say whether the offset is in the layout or in the input.
    adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
    sleep 1
    adb shell am start -W -n app.uncomplace/.MainActivity --es json_app app/p > /dev/null 2>&1 || true
    sleep 6
    adb exec-out screencap -p > shots/json-app.png || true
    walk_dump
    cp shots/walk.xml shots/ui-json-app.xml 2>/dev/null || true
    # One tap on a row, and a second frame: if the row below the tapped one changes, the offset is
    # real and the frames show which row moved.
    adb shell input tap 200 720 > /dev/null 2>&1 || true
    sleep 2
    adb exec-out screencap -p > shots/json-app-tapped.png || true
    echo "the JSON app page was opened by name, with its tree and two frames"
  else
    echo "the JSON page has no text field on it"
  fi
fi

# Said loudly, once, in the log and in the artifact: an empty field behind a page that drew is
# exactly the defect that cost four launches, and it must not read as a pass.
if ! grep -q 'kind' shots/ui-json-page.xml 2>/dev/null; then
  echo "THE JSON FIELD DID NOT HOLD THE HANDED-IN DOCUMENT"
  # Whether the extra arrived, whether it decoded, and whether the field ever saw it: three
  # different faults with one symptom, and the log separates them.
  adb logcat -d -v brief > shots/json-logcat.txt 2>/dev/null || true
  grep -E "handed-in document|json field initial" shots/json-logcat.txt | tail -5 || true
  walk_dump
  cp shots/walk.xml shots/ui-json-nofield.xml 2>/dev/null || true
fi

# Leaving the page: the grid is still composed in this build, so what the exit does is the cost.
# The exit, recorded rather than sampled: one screencap takes longer than the whole animation.
adb shell rm -f /sdcard/exit.mp4 > /dev/null 2>&1 || true
adb shell screenrecord --time-limit 4 --bit-rate 4000000 /sdcard/exit.mp4 > /dev/null 2>&1 &
sleep 1
adb shell input keyevent 4 > /dev/null 2>&1 || true
wait
adb pull /sdcard/exit.mp4 shots/exit.mp4 > /dev/null 2>&1 || true
sleep 2
adb shell input keyevent 3 > /dev/null 2>&1 || true
sleep 2
adb exec-out screencap -p > shots/home-after-settings.png || true
echo "home after settings captured"
echo "theme walk done"

# The filter's widget is declared disabled, and the reason is a menu entry.
#
# A package that declares a widget provider is offered a Widgets entry in every launcher's
# long-press menu for it. The user's rule for this app's own icon is that it carries none, and the
# filter's widget is a feature he keeps, so the provider is declared disabled and switched on from
# the filter's settings page.
#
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
rotation_pass() {
  adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
  sleep 4
  adb shell settings put system accelerometer_rotation 0 > /dev/null 2>&1 || true
  adb shell settings put system user_rotation 1 > /dev/null 2>&1 || true
  sleep 5
  timeout 20 adb shell screencap -p /sdcard/landscape.png > /dev/null 2>&1 || true
  adb pull /sdcard/landscape.png shots/landscape.png > /dev/null 2>&1 || true
  echo "== window in front, landscape"
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -2
  adb shell settings put system user_rotation 0 > /dev/null 2>&1 || true
  sleep 4
  timeout 20 adb shell screencap -p /sdcard/portrait-again.png > /dev/null 2>&1 || true
  adb pull /sdcard/portrait-again.png shots/portrait-again.png > /dev/null 2>&1 || true
  echo "== window in front, back in portrait"
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -2
}

lockscreen_pass() {
  adb shell input keyevent KEYCODE_SLEEP > /dev/null 2>&1 || true
  sleep 3
  adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1 || true
  sleep 3
  echo "== keyguard"
  adb shell dumpsys window 2>/dev/null | grep -E "mDreamingLockscreen|isKeyguardShowing|mKeyguardShowing" | head -3
  adb shell dumpsys activity 2>/dev/null | grep -E "KeyguardController|keyguardShowing" | head -2
  timeout 20 adb shell screencap -p /sdcard/lockscreen.png > /dev/null 2>&1 || true
  adb pull /sdcard/lockscreen.png shots/lockscreen.png > /dev/null 2>&1 || true
  echo "== what is in front while locked"
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -2
  adb shell wm dismiss-keyguard > /dev/null 2>&1 || true
  sleep 2
  # Awake and unlocked again, twice, because everything after this pass talks to the screen: a
  # device left asleep is a device whose next uiautomator dump never returns, which is how the run
  # of 31 Dec sat for forty minutes without printing anything.
  adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1 || true
  adb shell wm dismiss-keyguard > /dev/null 2>&1 || true
  adb shell input keyevent 82 > /dev/null 2>&1 || true
  sleep 2
  adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1 || true
  echo "== the screen after the lock pass, which must not be black"
  timeout 20 adb exec-out screencap -p > shots/after-lock.png 2>/dev/null || true
  python3 - <<'MEASURE' 2>/dev/null || true
from PIL import Image
im = Image.open('shots/after-lock.png').convert('L')
print('mean luminance after unlocking: %.1f' % (sum(im.getdata()) / (im.width * im.height)))
MEASURE
}

# The black-out veil: does it actually black the screen out, and does it hold?
#
# It is a different feature from the privacy display above and it is started a different way, from
# the shortcut that a long-press menu entry launches. The frame before, the frame under it and the
# arithmetic between them are the answer to "no effect".
blackout_pass() {
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 3
  timeout 20 adb exec-out screencap -p > shots/blackout-off.png || true
  adb shell am start -n app.uncomplace/.filter.FilterShortcutActivity \
    -a app.uncomplace.filter.SHORTCUT_VEIL > /dev/null 2>&1 || true
  sleep 4
  timeout 20 adb exec-out screencap -p > shots/blackout-on.png || true
  echo "== windows while the blackout veil is up"
  adb shell dumpsys window windows 2>/dev/null | grep -iE "uncomplace" | head -6
  python3 scripts/veil_measure.py shots/blackout-off.png shots/blackout-on.png 2>&1 || \
    echo "the blackout frames could not be compared"
  # And it has to come off again, or every later pass is measured through a black screen.
  adb shell am start -n app.uncomplace/.filter.FilterShortcutActivity \
    -a app.uncomplace.filter.SHORTCUT_VEIL > /dev/null 2>&1 || true
  sleep 3
  timeout 20 adb exec-out screencap -p > shots/blackout-lifted.png || true
  python3 scripts/veil_measure.py shots/blackout-off.png shots/blackout-lifted.png 2>&1 || \
    echo "the lifted frame could not be compared"
}

{
  echo "== black-out veil"
  blackout_pass
  echo "== landscape"
  rotation_pass
  echo "== lock screen"
  lockscreen_pass
} > shots/landscape-and-lock.txt 2>&1 || true
cat shots/landscape-and-lock.txt || true

adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
sleep 1

# The numbers, last, on the same emulator: cold start, first frame, and dropped frames while the
# ring is swiped open and while the drawer is flung. Nothing here can fail the smoke; it prints
# what it saw into shots/perf.txt so two builds can be read side by side.
sh scripts/measure.sh || echo "the measurement pass did not finish"

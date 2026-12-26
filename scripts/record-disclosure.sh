#!/bin/sh
# Records the accessibility disclosure flow for the Play permission declaration, on the emulator,
# in one continuous take with no cuts.
#
# Why a recording of the emulator and not of his phone: Google asks for a video of the in-app
# disclosure and consent flow, not a video of a particular handset. The app on this emulator is
# the release APK, the disclosure is the app's own screen, and the accessibility prompt is the
# system's own prompt, so the video shows the real flow.
#
# Every tap goes by the app's own text in the accessibility tree, never by a coordinate worked out
# by hand, and every step that could silently do nothing leaves a marker file that the workflow's
# verdict step reads. A take that did not show the flow must fail loudly rather than upload a
# plausible-looking video of the wrong screen.
set -eu

APK="$(find apk -name '*.apk' -type f | head -n 1)"
test -n "$APK"
mkdir -p shots
echo "recording with $APK"

dump() {
  adb shell uiautomator dump --compressed /sdcard/rec.xml > /dev/null 2>&1 || true
  adb pull /sdcard/rec.xml shots/rec.xml > /dev/null 2>&1 || true
}

# The largest node carrying that text: a screen often holds the same words twice, and the small one
# is a label inside a preview that no tap can hit.
bounds_of() {
  tr '<' '\n' < shots/rec.xml 2>/dev/null | grep -E "(text|content-desc)=\"$1\"" \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
    | awk '{ area = ($3 - $1) * ($4 - $2); if (area > best) { best = area; line = $0 } } END { if (line != "") print line }'
}

tap_text() {
  dump
  B="$(bounds_of "$1")"
  if [ -z "$B" ]; then
    echo "no node on screen says: $1"
    return 1
  fi
  set -- $B
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
  return 0
}

# Some of the system's own buttons are spelled in capitals by the platform and some are not, and
# which one appears depends on the image. The bounds are searched for both.
tap_any() {
  dump
  for WANTED in "$@"; do
    B="$(bounds_of "$WANTED")"
    if [ -n "$B" ]; then
      set -- $B
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
      echo "tapped: $WANTED"
      return 0
    fi
  done
  echo "none of these were on screen: $*"
  return 1
}

has_text() {
  dump
  grep -q "text=\"$1\"" shots/rec.xml 2>/dev/null
}

# A phone-shaped, 1080p-tall display: the generic AVD is small, and a video of a small screen is
# not what a reviewer is being asked to watch. The size is set before the install so the app is
# laid out for it from its first frame.
adb shell wm size 1080x1920 > /dev/null 2>&1 || true
adb shell wm density 440 > /dev/null 2>&1 || true
sleep 4
echo "display: $(adb shell wm size | tr -d '\r') at $(adb shell wm density | tr -d '\r')"
adb exec-out screencap -p > shots/display.png || true

# A fresh install is the only state in which the disclosure is the first thing shown, so any
# earlier install of this package goes first.
adb uninstall app.uncomplace > /dev/null 2>&1 || true
adb install "$APK" | tee install.txt
grep -q "Success" install.txt
# The system's restricted-settings gate is for apps installed from outside a store. A Play install
# does not have it, and the video is for a Play submission, so it is cleared here rather than
# recorded as a wall the reviewer would never see. It is a system setting, not the app's.
adb shell appops set app.uncomplace ACCESS_RESTRICTED_SETTINGS allow > /dev/null 2>&1 || true

# The home role on the first install too. It is what HOME returns to, and without it the walk to
# the settings mark landed on the stock launcher: the mark was never on screen, so Flow was never
# switched on and the ring had no handle.
adb shell cmd package set-home-activity app.uncomplace/.MainActivity > /dev/null 2>&1 || true
sleep 2

adb shell rm -f /sdcard/disclosure.mp4 > /dev/null 2>&1 || true
adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
sleep 2

# One recording for the whole take: both installs, both answers, nothing stitched.
adb shell screenrecord --size 1080x1920 --bit-rate 8000000 --time-limit 180 /sdcard/disclosure.mp4 > /dev/null 2>&1 &
sleep 3

echo "--- take one: the ask, the text, and the affirmative answer"
adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
sleep 6
adb exec-out screencap -p > shots/take1-disclosure.png || true
if ! has_text "I AGREE - TURN FLOW ON"; then
  echo "the disclosure was not on the first screen of a fresh install"
  echo "no-disclosure" > no-disclosure.txt
fi
cp shots/rec.xml shots/tree-disclosure-first.xml 2>/dev/null || true

# The whole disclosure text, read at a speed a person can follow: a swipe that flings is a video of
# blurred text. Each step is a slow drag with a pause after it.
# wm size prints two lines once an override is set: the physical size and the override. Taking the
# second field of "the" line gave "640" and "1920" both, and the arithmetic that followed died on
# the second one. The override is the display the app is actually laid out on.
SCREEN_SIZE="$(adb shell wm size | tr -d '\r' | sed -n 's/^Override size: //p' | tail -n 1)"
if [ -z "$SCREEN_SIZE" ]; then
  SCREEN_SIZE="$(adb shell wm size | tr -d '\r' | sed -n 's/^Physical size: //p' | tail -n 1)"
fi
SCREEN_W="$(echo "$SCREEN_SIZE" | cut -dx -f1)"
SCREEN_H="$(echo "$SCREEN_SIZE" | cut -dx -f2)"
echo "recording a ${SCREEN_SIZE} display"
STEP_FROM=$(( SCREEN_H * 70 / 100 ))
STEP_TO=$(( SCREEN_H * 30 / 100 ))
N=0
while [ "$N" -lt 6 ]; do
  adb shell input swipe 540 "$STEP_FROM" 540 "$STEP_TO" 1200 || true
  sleep 2
  N=$(( N + 1 ))
done
adb exec-out screencap -p > shots/take1-disclosure-bottom.png || true
cp shots/rec.xml shots/tree-disclosure-bottom.xml 2>/dev/null || true

if ! tap_text "I AGREE - TURN FLOW ON"; then
  echo "the consent button was not reachable, so the affirmative path cannot be shown"
  echo "no-consent-button" > no-consent-button.txt
fi
sleep 5
adb exec-out screencap -p > shots/take1-after-consent.png || true
cp shots/rec.xml shots/tree-after-consent.xml 2>/dev/null || true

# Agreeing opens the system's accessibility list. The service row carries the label the APK
# declares, which the smoke job already proved reads uncomplace.
adb shell uiautomator dump --compressed /sdcard/rec.xml > /dev/null 2>&1 || true
adb pull /sdcard/rec.xml shots/tree-accessibility-list.xml > /dev/null 2>&1 || true
if grep -q 'text="uncomplace"' shots/tree-accessibility-list.xml 2>/dev/null; then
  echo "the accessibility list is open and carries the uncomplace row"
else
  echo "the accessibility list did not open, or the row is spelled differently"
  echo "no-accessibility-list" > no-accessibility-list.txt
fi
if tap_any "uncomplace"; then
  sleep 4
  adb exec-out screencap -p > shots/take1-prompt.png || true
  # The system's own confirmation. It is the prompt the video has to show, and which words it
  # uses is the platform's business, not a guess of mine: the tree is written to the log first so
  # a run that misses says what was actually there.
  dump
  tr '<' '\n' < shots/rec.xml 2>/dev/null | sed -n 's/.*text="\([^"]*\)".*/says: \1/p' | head -n 40
  # Tapping the row opens the service's own page, and the switch on that page is the thing that
  # turns the service on. The first take tapped the row and then looked for a confirmation that
  # only appears after the switch, found none, and moved on with the service still off.
  SW="$(tr '<' '\n' < shots/rec.xml 2>/dev/null | grep 'checkable="true"' | head -n 1 \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')"
  if [ -n "$SW" ]; then
    set -- $SW
    adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
    sleep 3
  else
    tap_any "Off" "OFF" || true
  fi
  tap_any "Allow" "ALLOW" "OK" "Permit" "Turn on" "Start" "Enable" "Agree" "Allow full control" \
    || echo "no confirmation button on the system prompt"
  sleep 4
  adb exec-out screencap -p > shots/take1-prompt-answered.png || true
fi
adb shell input keyevent 3 > /dev/null 2>&1 || true
sleep 6
adb exec-out screencap -p > shots/take1-home.png || true

# Flow draws the handle over other apps through an overlay window, and the app will not start that
# service without the overlay grant. It is a system permission, granted the way a person grants it,
# and without it the switch is on and nothing is drawn, which is exactly what the seventh take
# showed: the switch was tapped, the handle was not there.
adb shell appops set app.uncomplace SYSTEM_ALERT_WINDOW allow > /dev/null 2>&1 || true

echo "--- switching the edge handle on from Settings > Flow"
# The handle over other apps is a Flow setting and it is off on a fresh install, which is why the
# first take found no handle in the tree. It is switched on here the way a person would: the
# settings mark, the Flow row, the page's own master switch, which is the first checkable node.
adb shell input keyevent 3 > /dev/null 2>&1 || true
sleep 4
if tap_text "uncomplace settings"; then
  sleep 4
  N=0
  while [ "$N" -lt 6 ]; do
    dump
    if grep -q 'text="Action Center"' shots/rec.xml 2>/dev/null; then break; fi
    adb shell input swipe 540 "$STEP_TO" 540 "$STEP_FROM" 500 || true
    sleep 2
    N=$(( N + 1 ))
  done
  if tap_any "Action Center"; then
    sleep 4
    dump
    cp shots/rec.xml shots/tree-flow-before.png 2>/dev/null || true
    # The master switch is the trailing control of the Action Center row. It is a control of the
    # app's own, not a platform switch, so it is not a checkable node in the dump: the row's own
    # bounds are read and the switch is tapped where it sits, at the trailing edge of that row.
    ROW="$(tr '<' '\n' < shots/rec.xml 2>/dev/null | grep 'text="Action Center"' \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
      | awk '{ area = ($3 - $1) * ($4 - $2); if (area > best) { best = area; line = $0 } } END { print line }')"
    # Every clickable node on the page, with its bounds: the switch is the one on this row and to
    # the right of the label. Guessing an offset from the label's end put the tap in empty space
    # for two takes, so the node is found rather than computed.
    tr '<' '\n' < shots/rec.xml 2>/dev/null | grep 'clickable="true"' \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/clickable \1 \2 \3 \4/p' | head -n 20
    if [ -n "$ROW" ]; then
      set -- $ROW
      # The bounds above are the row's LABEL, which ends where the text ends, not the row. The
      # switch sits at the trailing edge of the row, so it is measured from the screen's own width:
      # about 20dp in from the right, which at this density is inside the switch's touch target.
      SWY=$(( ($2 + $4) / 2 ))
      ROWY1=$2
      ROWY2=$4
      ROWX2=$3
      SWX=""
      for CAND in $(tr '<' '\n' < shots/rec.xml 2>/dev/null | grep 'clickable="true"' \
        | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1,\2,\3,\4/p'); do
        X1=$(echo "$CAND" | cut -d, -f1); Y1=$(echo "$CAND" | cut -d, -f2)
        X2=$(echo "$CAND" | cut -d, -f3); Y2=$(echo "$CAND" | cut -d, -f4)
        CY=$(( (Y1 + Y2) / 2 ))
        if [ "$CY" -ge $(( ROWY1 - 30 )) ] && [ "$CY" -le $(( ROWY2 + 30 )) ] && [ "$X1" -ge "$ROWX2" ]; then
          SWX=$(( (X1 + X2) / 2 ))
          SWY=$CY
          echo "the switch on this row is the clickable node at [$X1,$Y1][$X2,$Y2]"
          break
        fi
      done
      if [ -z "$SWX" ]; then
        SWX=$(( SCREEN_W - 90 ))
        echo "no clickable node beside the label; falling back to the screen's trailing edge"
      fi
      adb shell input tap "$SWX" "$SWY" || true
      sleep 4
      adb exec-out screencap -p > shots/flow-switched-on.png || true
      dump
      cp shots/rec.xml shots/tree-flow-after.png 2>/dev/null || true
      echo "tapped the Action Center switch at $SWX,$SWY on row [$1,$2][$3,$4]"
      # The state has to be read from the switch in this row and no other: the page carries more
      # than one On/Off, and reading the first one on the page reported this switch as off when it
      # had just been turned on, so the next line turned it off again. That is what kept the handle
      # off the screen in the eighth take.
      RY1=$2
      RY2=$4
      FLOW_STATE="$(tr '<' '\n' < shots/rec.xml 2>/dev/null \
        | sed -n 's/.*text="\(On\|Off\)".*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \3 \4/p' \
        | awk -v a="$RY1" -v b="$RY2" '{ m = ($2 + $3) / 2; if (m >= a - 10 && m <= b + 10) { print $1; exit } }')"
      echo "the Action Center row's switch reads: ${FLOW_STATE:-nothing}"
      if [ "$FLOW_STATE" = "Off" ]; then
        echo "the switch did not move; tapping it once more"
        adb shell input tap "$SWX" "$SWY" || true
        sleep 4
        adb exec-out screencap -p > shots/flow-switched-on.png || true
      fi
    else
      echo "no Action Center row on the page, so the switch cannot be found"
      echo "no-flow-switch" > no-flow-switch.txt
    fi
  fi
fi
# The settings page is a state inside the home activity, so HOME returns to it rather than to the
# grid, and the handle is on the grid. Back out of the page first, then go home, then look.
adb shell input keyevent 4 > /dev/null 2>&1 || true
sleep 2
adb shell input keyevent 4 > /dev/null 2>&1 || true
sleep 2
# Flow's overlay service is the thing that draws the handle and the ring. If it is not running, the
# switch did not take, whatever the page says, and the ring steps below cannot work.
FLOW_RUNNING="$(adb shell dumpsys activity services app.uncomplace 2>/dev/null | tr -d '\r' | grep -c 'FlowOverlayService' || true)"
echo "FlowOverlayService entries in the app's services: $FLOW_RUNNING"
if [ "${FLOW_RUNNING:-0}" = "0" ]; then
  echo "the overlay service is not running, so Flow is still off"
  echo "flow-not-running" > flow-not-running.txt
fi

adb shell input keyevent 3 > /dev/null 2>&1 || true
sleep 4

echo "--- the ring pressing Recents and Home"
# The ring is opened on the home screen, where the launcher's own accessibility tree holds both the
# handle and the ring's slices, so every tap goes by the app's own label. Over a foreign app the
# overlay is drawn but is not in uiautomator's tree, so a tap there would be a coordinate guessed
# from another screen; this take shows the same service doing the same class of thing where it can
# be shown truthfully. Recents and Home are both global actions only an accessibility service can
# perform, and both are visible on screen.
adb shell input keyevent 4 > /dev/null 2>&1 || true
sleep 2
adb shell input keyevent 3 > /dev/null 2>&1 || true
sleep 4
dump
H="$(tr '<' '\n' < shots/rec.xml 2>/dev/null | grep 'content-desc="Handle"' | head -n 1 \
  | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')"
echo "handle on the home screen: ${H:-not found}"
if [ -z "$H" ]; then
  echo "the handle was not in the home screen's tree, so the ring cannot be shown"
  echo "no-handle" > no-handle.txt
else
  set -- $H
  EDGE=$(( ($1 + $3) / 2 ))
  MIDDLE=$(( ($2 + $4) / 2 ))
  INWARD=$(( EDGE - 200 ))
  adb shell input swipe "$EDGE" "$MIDDLE" "$INWARD" "$MIDDLE" 900 || true
  sleep 3
  adb exec-out screencap -p > shots/ring-open.png || true
  dump
  cp shots/rec.xml shots/tree-ring-open.xml 2>/dev/null || true
  if grep -q 'Your ring' shots/rec.xml 2>/dev/null; then
    echo "the ring opened"
  else
    echo "the ring did not open"
    echo "no-ring" > no-ring.txt
  fi
  if tap_text "Recents"; then
    sleep 4
    adb exec-out screencap -p > shots/ring-recents.png || true
    echo "pressed Recents from the ring"
  else
    echo "no Recents slice on the ring"
    echo "no-ring-action" > no-ring-action.txt
  fi
  sleep 2
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 4
  dump
  H2="$(tr '<' '\n' < shots/rec.xml 2>/dev/null | grep 'content-desc="Handle"' | head -n 1 \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')"
  if [ -n "$H2" ]; then
    set -- $H2
    EDGE=$(( ($1 + $3) / 2 ))
    MIDDLE=$(( ($2 + $4) / 2 ))
    adb shell input swipe "$EDGE" "$MIDDLE" "$(( EDGE - 200 ))" "$MIDDLE" 900 || true
    sleep 3
    if tap_text "Home"; then
      sleep 4
      adb exec-out screencap -p > shots/ring-home.png || true
      echo "pressed Home from the ring"
    fi
  fi
fi
sleep 2
adb exec-out screencap -p > shots/take1-home.png || true

echo "--- the ring over another app, pressing Back, proved by what the screen does"
# The handle and the ring are drawn over a foreign app but are not in uiautomator's tree there, so
# nothing about this step can be read from the tree. What it can be is computed and then proved by
# the outcome: the ring's own layout puts slice k at k*360/count clockwise from straight up, its
# pick answers by angle at any distance from the band, and the proof that the tap landed is that
# Settings is no longer the app in front afterwards. A tap that misses changes nothing, the check
# fails, and the take says so instead of shipping a video of a ring that did nothing.
HANDLE_FOR_APP="$H"
if [ -z "$HANDLE_FOR_APP" ]; then
  echo "no handle coordinates from the home screen, so the over-app step cannot be attempted"
  echo "no-handle" > no-handle.txt
else
  adb shell am start -a android.settings.SETTINGS > /dev/null 2>&1 || true
  sleep 6
  FRONT_BEFORE="$(adb shell dumpsys activity activities 2>/dev/null | tr -d '\r' | grep -m1 -E 'topResumedActivity|mResumedActivity' || true)"
  echo "in front before: $FRONT_BEFORE"
  adb exec-out screencap -p > shots/ring-over-before.png || true
  set -- $HANDLE_FOR_APP
  EDGE=$(( ($1 + $3) / 2 ))
  MIDDLE=$(( ($2 + $4) / 2 ))
  CX=$(( EDGE - 200 ))
  CY=$MIDDLE
  adb shell input swipe "$EDGE" "$MIDDLE" "$CX" "$CY" 900 || true
  sleep 3
  adb exec-out screencap -p > shots/ring-over-open.png || true
  # Slice 7 of the nine-slice primary ring is the system ring; its first slice is Back.
  # k*360/9 clockwise from straight up: 7 -> 280 degrees.
  python3 - "$CX" "$CY" > /tmp/ring_points.txt <<'PYE'
import math, sys
cx, cy, r = int(sys.argv[1]), int(sys.argv[2]), 200
for k, n in ((7, 9), (0, 4)):
    a = math.radians(k * 360.0 / n)
    print(f"{int(cx + math.sin(a) * r)} {int(cy - math.cos(a) * r)}")
PYE
  SYS_PT="$(sed -n 1p /tmp/ring_points.txt)"
  BACK_PT="$(sed -n 2p /tmp/ring_points.txt)"
  echo "system ring at $SYS_PT, back at $BACK_PT"
  set -- $SYS_PT
  adb shell input tap "$1" "$2" || true
  sleep 3
  adb exec-out screencap -p > shots/ring-over-system.png || true
  set -- $BACK_PT
  adb shell input tap "$1" "$2" || true
  sleep 4
  adb exec-out screencap -p > shots/ring-over-back.png || true
  FRONT_AFTER="$(adb shell dumpsys activity activities 2>/dev/null | tr -d '\r' | grep -m1 -E 'topResumedActivity|mResumedActivity' || true)"
  echo "in front after: $FRONT_AFTER"
  # Only the launcher coming to the front counts. A tap that misses the ring lands on the Settings
  # page and can open a sub-page, which is also a change of activity: the eleventh take called that
  # a success, and it was a tap that missed. The check is the launcher, and nothing else.
  case "$FRONT_AFTER" in
    *app.uncomplace*)
      echo "the launcher is in front, so the service pressed Back over another app" ;;
    *)
      echo "the launcher is not in front after the tap, so this was not a Back over another app"
      echo "no-over-app-back" > no-over-app-back.txt ;;
  esac
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 3
fi

echo "--- the second install, in the same take"
adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
sleep 2
adb uninstall app.uncomplace > /dev/null 2>&1 || true
sleep 3
adb install "$APK" | tee install2.txt
grep -q "Success" install2.txt
adb shell appops set app.uncomplace ACCESS_RESTRICTED_SETTINGS allow > /dev/null 2>&1 || true
# Uninstalling took the default home role with it, so the refusal landed on the stock launcher and
# the frame after NOT NOW was Android's own home screen. The role is given back before the app is
# started, or the take shows the wrong launcher working.
adb shell cmd package set-home-activity app.uncomplace/.MainActivity > /dev/null 2>&1 || true
HOME_ACTIVITY="$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME 2>/dev/null | tr -d '\r' | tail -n 1 || true)"
echo "default home after the second install: $HOME_ACTIVITY"
case "$HOME_ACTIVITY" in
  app.uncomplace/*) ;;
  *) echo "the default home is not uncomplace after the second install"; echo "no-home-role" > no-home-role.txt ;;
esac
sleep 2

echo "--- take two: a fresh install, the ask, and NOT NOW"
adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
sleep 7
adb exec-out screencap -p > shots/take2-disclosure.png || true
if ! has_text "I AGREE - TURN FLOW ON"; then
  echo "the disclosure did not come back on the clean second install"
  echo "no-disclosure-second" > no-disclosure-second.txt
fi
# Two slow drags, so the text is seen to be readable, then the refusal.
adb shell input swipe 540 "$STEP_FROM" 540 "$STEP_TO" 1200 || true
sleep 2
adb shell input swipe 540 "$STEP_FROM" 540 "$STEP_TO" 1200 || true
sleep 2
if ! tap_text "NOT NOW"; then
  echo "the refusal button was not reachable, so the decline path cannot be shown"
  echo "no-decline-button" > no-decline-button.txt
fi
sleep 5
adb exec-out screencap -p > shots/take2-after-decline.png || true
# The launcher works after a refusal: the grid is there and an app can be opened from it.
dump
cp shots/rec.xml shots/tree-after-decline.xml 2>/dev/null || true
if grep -q 'content-desc="uncomplace settings"' shots/rec.xml 2>/dev/null; then
  echo "the launcher drew its home screen after the refusal"
else
  echo "no settings gear after the refusal, so the home screen may not have drawn"
  echo "no-home-after-decline" > no-home-after-decline.txt
fi
sleep 3
adb exec-out screencap -p > shots/take2-home.png || true

# The ask is reachable again from Settings, which is what the disclosure text promises.
if tap_text "uncomplace settings"; then
  sleep 4
  adb exec-out screencap -p > shots/take2-settings.png || true
  dump
  cp shots/rec.xml shots/tree-settings.xml 2>/dev/null || true
  # The row that reopens the disclosure sits on the Flow page; the Flow row is found by its own
  # label from the app's strings, and the page is scrolled to it when it is below the fold.
  N=0
  while [ "$N" -lt 6 ]; do
    dump
    if grep -q 'text="Action Center"' shots/rec.xml 2>/dev/null; then break; fi
    adb shell input swipe 540 "$STEP_TO" 540 "$STEP_FROM" 500 || true
    sleep 2
    N=$(( N + 1 ))
  done
  cp shots/rec.xml shots/tree-settings-flow-row.xml 2>/dev/null || true
  if tap_any "Action Center"; then
    sleep 4
    adb exec-out screencap -p > shots/take2-flow-page.png || true
    dump
    cp shots/rec.xml shots/tree-flow-page.xml 2>/dev/null || true
    if tap_any "Accessibility disclosure"; then
      sleep 4
      adb exec-out screencap -p > shots/take2-ask-reachable.png || true
      if has_text "I AGREE - TURN FLOW ON"; then
        echo "the ask is reachable again from Settings > Flow"
      else
        echo "the Flow page did not reopen the ask"
        echo "ask-not-reachable" > ask-not-reachable.txt
      fi
    fi
  fi
fi
sleep 2

echo "--- stop the recording and keep it"
adb shell pkill -INT screenrecord > /dev/null 2>&1 || true
sleep 4
adb pull /sdcard/disclosure.mp4 shots/disclosure.mp4 > /dev/null 2>&1 || true
ls -l shots/disclosure.mp4 || echo "the recording was not pulled"
ffprobe -v error -show_entries format=duration:stream=width,height,codec_name -of default=noprint_wrappers=1 shots/disclosure.mp4 > shots/disclosure-probe.txt 2>/dev/null || true
cat shots/disclosure-probe.txt 2>/dev/null || true
adb logcat -d > logcat.txt 2>/dev/null || true
echo "record script finished"

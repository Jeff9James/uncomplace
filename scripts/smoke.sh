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

adb shell am force-stop app.uncomplace
adb logcat -c
adb shell am start -W -n app.uncomplace/.MainActivity
sleep 10

mkdir -p shots
adb exec-out screencap -p > shots/home.png
echo "captured the home screen"

# The pie: drag the handle inward from the right edge, then let go. The ring has to stay open
# after the finger lifts, so the second screenshot is taken a moment after the swipe ends.
SIZE="$(adb shell wm size | tr -d '\r' | sed 's/.*: //')"
WIDTH="$(echo "$SIZE" | cut -dx -f1)"
HEIGHT="$(echo "$SIZE" | cut -dx -f2)"
MIDDLE=$((HEIGHT / 2))
EDGE=$((WIDTH - 4))
INWARD=$((WIDTH - 220))
echo "swiping from $EDGE to $INWARD at y=$MIDDLE on ${WIDTH}x${HEIGHT}"
adb shell input swipe "$EDGE" "$MIDDLE" "$INWARD" "$MIDDLE" 400 || true
sleep 2
adb exec-out screencap -p > shots/pie-open.png
echo "captured the pie"

adb logcat -d > logcat.txt
adb shell dumpsys activity activities > activities.txt
adb shell pidof app.uncomplace > pid.txt || true
echo "smoke script finished"

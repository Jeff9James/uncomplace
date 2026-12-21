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

# The pie: the handle's bounds come from the app's own accessibility tree, so the swipe starts on
# the mark the person can actually see. It used to start at a coordinate worked out by hand from a
# 28 dp hit box and a 24 dp gesture inset, which is not evidence that a finger on the handle does
# anything: that swipe could sit inside the box, miss the visible mark, and still be reported green.
SIZE="$(adb shell wm size | tr -d '\r' | sed 's/.*: //')"
WIDTH="$(echo "$SIZE" | cut -dx -f1)"
HEIGHT="$(echo "$SIZE" | cut -dx -f2)"
DENSITY="$(adb shell wm density | tr -d '\r' | sed 's/.*: //')"
test -n "$DENSITY"

# A dump can come back empty while the window is still settling, so try a few times.
attempt=0
while [ "$attempt" -lt 3 ]; do
  adb shell uiautomator dump --compressed /sdcard/window.xml > /dev/null 2>&1 || true
  adb pull /sdcard/window.xml shots/window.xml > /dev/null 2>&1 || true
  if grep -q 'content-desc="Handle"' shots/window.xml 2>/dev/null; then break; fi
  attempt=$((attempt + 1))
  sleep 3
done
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
# The middle of the mark itself, dragged inward past the open distance.
EDGE=$(( (X1 + X2) / 2 ))
MIDDLE=$(( (Y1 + Y2) / 2 ))
INWARD=$(( EDGE - 160 * DENSITY / 160 ))
echo "handle bounds [$X1,$Y1][$X2,$Y2] on ${WIDTH}x${HEIGHT}; swiping from $EDGE to $INWARD at y=$MIDDLE"
# Slow enough for the drag threshold to be crossed rather than read as a fling.
adb shell input swipe "$EDGE" "$MIDDLE" "$INWARD" "$MIDDLE" 900 || true
sleep 2
adb exec-out screencap -p > shots/pie-open.png
echo "captured the pie"

# And whether it actually opened: the ring's slices carry the app and action names, and none of
# them is in the tree until the ring is up. A screenshot alone does not say that.
opened=0
attempt=0
while [ "$attempt" -lt 3 ]; do
  adb shell uiautomator dump --compressed /sdcard/after.xml > /dev/null 2>&1 || true
  adb pull /sdcard/after.xml shots/after.xml > /dev/null 2>&1 || true
  if grep -q 'content-desc="Flashlight"' shots/after.xml 2>/dev/null; then opened=1; break; fi
  attempt=$((attempt + 1))
  sleep 3
done
if [ "$opened" = "1" ]; then
  echo "the ring opened: its slices are in the tree after the swipe"
else
  echo "the ring did not open: no slice is in the tree after the swipe on the handle"
  echo "ring-closed" > ring-closed.txt
fi
sleep 4
adb exec-out screencap -p > shots/pie-after.png
echo "captured the pie four seconds later"

adb logcat -d > logcat.txt
adb shell dumpsys activity activities > activities.txt
adb shell pidof app.uncomplace > pid.txt || true
echo "smoke script finished"

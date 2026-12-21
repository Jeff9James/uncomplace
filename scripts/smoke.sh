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
# The handle sits at the middle of the usable band by default (handlePosition 0.5), so the middle
# of the screen is inside its 132dp-tall box. This used to swipe at 40% of the height, which
# landed above the mark and missed it: the instrumented test proved the handle is on the edge and
# that a swipe from the mark opens the ring, so the finger was the thing in the wrong place.
MIDDLE=$((HEIGHT / 2))
# The handle's touch target is 48dp wide and starts at the screen edge, so 38dp in from the edge
# lands on it with 10dp to spare.
DENSITY="$(adb shell wm density | tr -d '\r' | sed 's/.*: //')"
test -n "$DENSITY"
OFFSET=$((38 * DENSITY / 160))
EDGE=$((WIDTH - OFFSET))
INWARD=$((WIDTH - OFFSET - 160 * DENSITY / 160))
echo "swiping from $EDGE to $INWARD at y=$MIDDLE on ${WIDTH}x${HEIGHT}"
# Slow enough for the drag threshold to be crossed rather than read as a fling.
adb shell input swipe "$EDGE" "$MIDDLE" "$INWARD" "$MIDDLE" 900 || true
sleep 2
adb exec-out screencap -p > shots/pie-open.png
echo "captured the pie"
sleep 4
adb exec-out screencap -p > shots/pie-after.png
echo "captured the pie four seconds later"

adb logcat -d > logcat.txt
adb shell dumpsys activity activities > activities.txt
adb shell pidof app.uncomplace > pid.txt || true
echo "smoke script finished"

# The two pictures have to differ. They came back byte-identical for three runs while the ring
# never opened, and the job still passed: a screenshot comparison that two identical images
# satisfy is not a test of the gesture. This is the cheap half of the check; the instrumented
# tests are the half that can say what actually happened.
# Both checks run, and the script reports every failure it found rather than stopping at the
# first: a run that says "the screenshots are identical" and nothing else has not told us whether
# the handle is even where it is drawn.
FAILED=""
# The screenshots are evidence, not a gate. Comparing them proved nothing twice: two identical
# images passed for three runs while the ring was shut, and then two different images passed
# while the swipe had opened the widget page instead of the ring. The gate is the instrumented
# test below, which asserts the ring exists; it also writes the picture.
echo "screenshots captured"

# The instrumented tests run on this same emulator: they can assert where the handle is and
# whether a real gesture opened the ring, which no screenshot can.
if ! sh scripts/instrumented.sh; then
    echo "FAILED: the instrumented tests did not pass."
    FAILED="$FAILED instrumented-tests"
fi

# The picture the instrumented test took, pulled out of the app's own files.
adb pull /sdcard/Android/data/app.uncomplace/files/pie-open.png shots/pie-open-instrumented.png \
    || echo "no instrumented screenshot"

if [ -n "$FAILED" ]; then
    echo "FAILED:$FAILED"
    exit 1
fi
echo "the ring opened, and the instrumented tests passed"

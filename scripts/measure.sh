#!/bin/sh
# The numbers a launcher is judged on, taken on the emulator the smoke job already booted.
#
# Nothing here decides whether a build is good: it prints what it saw and leaves perf.txt behind,
# so two builds can be compared by reading their logs side by side. The app is the release APK the
# smoke job installed, so what is measured is what the release page serves.
#
#   cold start        am start -W after a force-stop, three times, in ms
#   first frame       the "Displayed" line the system logs, in ms
#   the dial          janky frames while the ring is swiped open
#   the app grid      janky frames while the drawer is flung up three times
#
# Every measurement resets gfxinfo first, so each number is about one gesture and not the run.

PKG=app.uncomplace
OUT=shots/perf.txt
mkdir -p shots
: > "$OUT"

say() {
    echo "$@" | tee -a "$OUT"
}

# The screen's own size, so gestures land where a thumb would put them.
SIZE="$(adb shell wm size 2>/dev/null | sed -n 's/.*: \([0-9]*x[0-9]*\).*/\1/p' | head -n 1)"
W="$(echo "$SIZE" | cut -dx -f1)"
H="$(echo "$SIZE" | cut -dx -f2)"
[ -n "$W" ] || W=1080
[ -n "$H" ] || H=2400
say "screen ${W}x${H}"

# --- cold start and first frame ----------------------------------------------------------------

i=0
while [ "$i" -lt 3 ]; do
    adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
    sleep 2
    adb logcat -c > /dev/null 2>&1 || true
    START="$(adb shell am start -W -n "$PKG/.MainActivity" 2>/dev/null)"
    TOTAL="$(echo "$START" | sed -n 's/.*TotalTime: *\([0-9]*\).*/\1/p' | head -n 1)"
    WAIT="$(echo "$START" | sed -n 's/.*WaitTime: *\([0-9]*\).*/\1/p' | head -n 1)"
    sleep 1
    DISPLAYED="$(adb logcat -d 2>/dev/null | sed -n 's/.*Displayed '"$PKG"'\/.MainActivity: +\([0-9]*\)ms.*/\1/p' | head -n 1)"
    say "cold-start run $i: total=${TOTAL:-?}ms wait=${WAIT:-?}ms displayed=${DISPLAYED:-?}ms"
    i=$((i + 1))
done

# --- the dial: janky frames while the ring is swiped open -------------------------------------

adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
sleep 1
adb shell am start -W -n "$PKG/.MainActivity" > /dev/null 2>&1 || true
sleep 6

# The handle's own bounds, the same way the smoke script finds them: it is the one node whose
# content description is "Handle".
adb shell uiautomator dump --compressed /sdcard/measure.xml > /dev/null 2>&1 || true
adb pull /sdcard/measure.xml /tmp/measure.xml > /dev/null 2>&1 || true
BOUNDS="$(tr '<' '\n' < /tmp/measure.xml 2>/dev/null | grep 'content-desc="Handle"' | head -n 1 \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')"
if [ -n "$BOUNDS" ]; then
    set -- $BOUNDS
    EDGE=$(( ($1 + $3) / 2 ))
    MIDDLE=$(( ($2 + $4) / 2 ))
    INWARD=$(( EDGE - W / 5 ))
    adb shell dumpsys gfxinfo "$PKG" reset > /dev/null 2>&1 || true
    adb shell input swipe "$EDGE" "$MIDDLE" "$INWARD" "$MIDDLE" 900 > /dev/null 2>&1 || true
    sleep 2
    say "dial-swipe: $(adb shell dumpsys gfxinfo "$PKG" 2>/dev/null | grep -E 'Total frames rendered|Janky frames' | tr '\n' ' ')"
else
    say "dial-swipe: the handle was not in the tree, so nothing was swiped"
fi
adb shell input keyevent 4 > /dev/null 2>&1 || true
sleep 1

# --- the app grid: janky frames while the drawer is flung -------------------------------------

adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
sleep 1
adb shell am start -W -n "$PKG/.MainActivity" > /dev/null 2>&1 || true
sleep 6
adb shell dumpsys gfxinfo "$PKG" reset > /dev/null 2>&1 || true
# Up from the bottom edge is how the drawer opens on this launcher.
adb shell input swipe $((W / 2)) $((H * 9 / 10)) $((W / 2)) $((H / 2)) 300 > /dev/null 2>&1 || true
sleep 2
i=0
while [ "$i" -lt 3 ]; do
    adb shell input swipe $((W / 2)) $((H * 8 / 10)) $((W / 2)) $((H * 3 / 10)) 200 > /dev/null 2>&1 || true
    sleep 1
    i=$((i + 1))
done
sleep 1
say "grid-scroll: $(adb shell dumpsys gfxinfo "$PKG" 2>/dev/null | grep -E 'Total frames rendered|Janky frames|50th percentile|90th percentile|95th percentile|99th percentile' | tr '\n' ' ')"

# --- what the process costs while it sits there -----------------------------------------------

say "memory: $(adb shell dumpsys meminfo "$PKG" 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/total-pss=\1kB/p' | head -n 1)"
say "done"

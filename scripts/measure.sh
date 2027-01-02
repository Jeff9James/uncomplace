#!/bin/sh
# The numbers a launcher is judged on, taken on the emulator the smoke job already booted.
#
# Nothing here decides whether a build is good: it prints what it saw and leaves shots/perf.txt
# behind, so two builds can be compared by reading their logs side by side. The app is the release
# APK the smoke job installed, so what is measured is what the release page serves.
#
#   cold start        am start -W -S after the log is cleared: a real cold start, in ms
#   first frame       the "Displayed" line the system logs, in ms
#   the dial          janky frames while the ring is opened by tapping the handle
#   the home screen   janky frames while the home pages are swiped across
#
# Every measurement clears gfxinfo first, so each number is about one gesture, not the whole run.
# A launcher is the home app: force-stopping it and starting it again races Android's own relaunch,
# which is why the start uses -S and the first frame is read from logcat rather than from the
# start's own report.

PKG=app.uncomplace
OUT=shots/perf.txt

# Every adb call on a clock, the same wrapper the smoke script uses. On 2 Jan the emulator dropped
# off adb mid-run ("device 'emulator-5554' not found"), and the first call after that sat for the
# rest of the job's fifty minutes with nothing in the log. A dead device has to end this pass, not
# stall it.
ADB_BIN="$(command -v adb)"
adb() { timeout 90 "$ADB_BIN" "$@"; }
if ! timeout 20 "$ADB_BIN" shell true > /dev/null 2>&1; then
    say "no device on adb, so nothing was measured"
    exit 0
fi
mkdir -p shots
: > "$OUT"

say() {
    echo "$@" | tee -a "$OUT"
}

SIZE="$(adb shell wm size 2>/dev/null | sed -n 's/.*: \([0-9]*x[0-9]*\).*/\1/p' | head -n 1)"
W="$(echo "$SIZE" | cut -dx -f1)"
H="$(echo "$SIZE" | cut -dx -f2)"
[ -n "$W" ] || W=1080
[ -n "$H" ] || H=2400
say "screen ${W}x${H}"

# Frames rendered over the gesture, and how many of them were late. The share is what matters:
# this image draws in software, so its raw count is a property of the emulator, not of the app.
frames() {
    adb shell dumpsys gfxinfo "$PKG" 2>/dev/null \
        | grep -E 'Total frames rendered|Janky frames' | tr '\n' ' '
}

# --- cold start and first frame ---------------------------------------------------------------
#
# The app is the home app, so force-stopping it makes Android relaunch it at once: an `am start`
# after a force-stop reports 0ms because it is already up. The cold start is therefore read from
# the system's own "Displayed" line for the relaunch it performs.

i=0
while [ "$i" -lt 3 ]; do
    adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
    adb logcat -c > /dev/null 2>&1 || true
    sleep 7
    DISPLAYED="$(adb logcat -d 2>/dev/null | sed -n 's/.*Displayed '"$PKG"'\/\([A-Za-z.]*\): +\([0-9]*\)ms.*/ /p' | head -n 1)"
    say "cold-start run $i: displayed=${DISPLAYED:-?} (activity then ms)"
    i=$((i + 1))
done

# --- the dial: the ring opened by a tap on the handle ------------------------------------------

adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
sleep 1
adb shell am start -W -n "$PKG/.MainActivity" > /dev/null 2>&1 || true
sleep 6

adb shell uiautomator dump --compressed /sdcard/measure.xml > /dev/null 2>&1 || true
adb pull /sdcard/measure.xml /tmp/measure.xml > /dev/null 2>&1 || true
BOUNDS="$(tr '<' '\n' < /tmp/measure.xml 2>/dev/null | grep 'content-desc="Handle"' | head -n 1 \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p')"
if [ -n "$BOUNDS" ]; then
    set -- $BOUNDS
    EDGE=$(( ($1 + $3) / 2 ))
    MIDDLE=$(( ($2 + $4) / 2 ))
    adb shell dumpsys gfxinfo "$PKG" reset > /dev/null 2>&1 || true
    adb shell input tap "$EDGE" "$MIDDLE" > /dev/null 2>&1 || true
    sleep 2
    say "dial-open: $(frames)"
    adb shell input keyevent 4 > /dev/null 2>&1 || true
else
    say "dial-open: the handle was not in the tree, so nothing was tapped"
fi
sleep 1

# --- the home screen: swiping across the pages ------------------------------------------------

adb shell am force-stop "$PKG" > /dev/null 2>&1 || true
sleep 1
adb shell am start -W -n "$PKG/.MainActivity" > /dev/null 2>&1 || true
sleep 6
adb shell dumpsys gfxinfo "$PKG" reset > /dev/null 2>&1 || true
i=0
while [ "$i" -lt 3 ]; do
    adb shell input swipe $((W * 8 / 10)) $((H / 2)) $((W / 10)) $((H / 2)) 200 > /dev/null 2>&1 || true
    sleep 1
    adb shell input swipe $((W / 10)) $((H / 2)) $((W * 8 / 10)) $((H / 2)) 200 > /dev/null 2>&1 || true
    sleep 1
    i=$((i + 1))
done
say "home-swipe: $(frames)"

# --- what the process costs while it sits there -----------------------------------------------

say "memory: $(adb shell dumpsys meminfo "$PKG" 2>/dev/null | sed -n 's/.*TOTAL PSS: *\([0-9]*\).*/total-pss=\1kB/p' | head -n 1)"
say "done"

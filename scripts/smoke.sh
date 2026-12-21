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

adb logcat -d > logcat.txt
adb shell dumpsys activity activities > activities.txt
adb shell pidof app.uncomplace > pid.txt || true
echo "smoke script finished"

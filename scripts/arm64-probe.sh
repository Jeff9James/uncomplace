#!/bin/sh
# One question, one number: how long does an arm64 image take to reach boot_completed here, and
# does it get there at all inside the job's limit. Nothing is installed and nothing is measured on
# screen except that the launcher drew.
set -u

START=$(date +%s)
echo "probe start: $(date -u +%FT%TZ)" | tee probe.txt
adb devices | tee -a probe.txt

# wait-for-device returns as soon as adbd answers, which is long before the system is up.
adb wait-for-device || true
echo "device answered after $(( $(date +%s) - START ))s" | tee -a probe.txt

# Poll the property rather than sleeping a guessed number of seconds.
i=0
while [ $i -lt 120 ]; do
  BOOT=$(adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)
  if [ "$BOOT" = "1" ]; then break; fi
  i=$((i + 1))
  sleep 10
done
ELAPSED=$(( $(date +%s) - START ))
echo "sys.boot_completed=$BOOT after ${ELAPSED}s" | tee -a probe.txt

if [ "$BOOT" = "1" ]; then
  echo "booted=true seconds=${ELAPSED}" | tee -a probe.txt
  adb shell wm size | tee -a probe.txt
  adb shell getprop ro.product.cpu.abi | tee -a probe.txt
  sleep 5
  adb exec-out screencap -p > probe.png || true
else
  echo "booted=false after ${ELAPSED}s" | tee -a probe.txt
fi

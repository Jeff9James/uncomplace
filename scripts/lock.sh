#!/bin/sh
# The lock screen, at the very end of the emulator session.
#
# It sleeps the device and wakes it again, and on 31 Dec the emulator was gone six minutes later -
# "adb: device 'emulator-5554' not found" - which took the rest of the run with it. Whatever the
# cause, nothing that touches the power state belongs in front of other work.
set +e
mkdir -p shots
echo "== lock screen, started $(date -u +%H:%M:%S)"
{
  adb shell input keyevent KEYCODE_SLEEP > /dev/null 2>&1 || true
  sleep 3
  adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1 || true
  sleep 3
  echo "== keyguard"
  adb shell dumpsys window 2>/dev/null | grep -E "mDreamingLockscreen|isKeyguardShowing|mKeyguardShowing" | head -3
  timeout 20 adb exec-out screencap -p > shots/lockscreen.png 2>/dev/null || true
  echo "== what is in front while locked"
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -2
  adb shell wm dismiss-keyguard > /dev/null 2>&1 || true
  sleep 2
  adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1 || true
  adb shell wm dismiss-keyguard > /dev/null 2>&1 || true
  adb shell input keyevent 82 > /dev/null 2>&1 || true
  sleep 2
  echo "== the screen after unlocking, which must not be black"
  timeout 20 adb exec-out screencap -p > shots/after-lock.png 2>/dev/null || true
  python3 - <<'MEASURE' 2>/dev/null || true
from PIL import Image
im = Image.open('shots/after-lock.png').convert('L')
print('mean luminance after unlocking: %.1f' % (sum(im.getdata()) / (im.width * im.height)))
MEASURE
} > shots/lock-evidence.txt 2>&1
cat shots/lock-evidence.txt
echo "== lock screen finished $(date -u +%H:%M:%S)"

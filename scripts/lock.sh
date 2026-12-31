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
  # The tab on the lock screen is drawn by the accessibility service, so it is switched on here
  # the way the settings page switches it on, and a PIN is set so the lock screen is a real lock
  # rather than a swipe. Without both, "the tab is there" would be a claim about nothing.
  echo "== the accessibility service, switched on for this check"
  adb shell settings put secure enabled_accessibility_services \
    app.uncomplace/app.uncomplace.flow.FlowAccessibilityService > /dev/null 2>&1 || true
  adb shell settings put secure accessibility_enabled 1 > /dev/null 2>&1 || true
  adb shell locksettings set-pin 1234 > /dev/null 2>&1 || echo "the PIN could not be set"
  sleep 3
  adb shell dumpsys accessibility 2>/dev/null | grep -iE "uncomplace" | head -3

  adb shell input keyevent KEYCODE_SLEEP > /dev/null 2>&1 || true
  sleep 3
  adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1 || true
  sleep 3
  echo "== keyguard"
  adb shell dumpsys window 2>/dev/null | grep -E "mDreamingLockscreen|isKeyguardShowing|mKeyguardShowing" | head -3
  timeout 20 adb exec-out screencap -p > shots/lockscreen.png 2>/dev/null || true
  echo "== what is in front while locked"
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -2
  echo "== the lock tab's own window, which is the thing this check is for"
  adb shell dumpsys window windows 2>/dev/null \
    | grep -iE "uncomplace|ACCESSIBILITY_OVERLAY|LockTab" | head -8
  echo "== the keyguard state"
  adb shell dumpsys window 2>/dev/null | grep -iE "mDreamingLockscreen|isKeyguardShowing|mKeyguardShowing|KeyguardOccluded" | head -4
  adb shell input keyevent KEYCODE_WAKEUP > /dev/null 2>&1 || true
  sleep 2
  # The PIN, typed the way a person types it, because a lock that opens without it was not a lock.
  adb shell input text 1234 > /dev/null 2>&1 || true
  adb shell input keyevent 66 > /dev/null 2>&1 || true
  sleep 3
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

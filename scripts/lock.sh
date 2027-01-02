#!/bin/sh
# The lock screen, at the very end of the emulator session.
#
# It sleeps the device and wakes it again, and on 31 Dec the emulator was gone six minutes later -
# "adb: device 'emulator-5554' not found" - which took the rest of the run with it. Whatever the
# cause, nothing that touches the power state belongs in front of other work.
set +e
mkdir -p shots

# The same two things the smoke script learned on 2 Jan: every adb call on a clock, and no work at
# all when the device has already gone. The lock pass runs last, so it is the first thing to be
# reached after an emulator that died during the earlier passes, and a call to a device that is not
# there used to sit for the rest of the job's cap.
ADB_BIN="$(command -v adb)"
adb() { timeout 90 "$ADB_BIN" "$@"; }
echo "== lock screen, started $(date -u +%H:%M:%S)"
if ! timeout 20 "$ADB_BIN" shell true > /dev/null 2>&1; then
  echo "no device on adb, so the lock screen was not checked"
  exit 0
fi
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

  # The second claim: the panel opens from the tab on a locked phone. The tab's own window carries
  # its frame, so the frame is read and its middle is tapped, exactly where a person's thumb goes.
  adb shell dumpsys window windows > shots/lock-windows.txt 2>/dev/null || true
  TAB=$(awk '/Window #/{name=$0} /app\.uncomplace/ && name != "" {print name}' shots/lock-windows.txt | head -n 1)
  FRAME=$(awk '/Window #/{block=""} {block = block "\n" $0} /app\.uncomplace/ {found=1} found && /mFrame=|frame=\[/ {print; found=0; exit}' shots/lock-windows.txt | head -n 1)
  echo "== the tab window: $TAB"
  echo "== its frame: $FRAME"
  BOX=$(echo "$FRAME" | sed -n 's/.*\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\].*/\1 \2 \3 \4/p' | head -n 1)
  if [ -n "$BOX" ]; then
    set -- $BOX
    echo "tapping the tab at [$(($1)),$(($2))][$(($3)),$(($4))] while the phone is locked"
    adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
    sleep 4
    echo "== what is in front after tapping the tab"
    adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -2
    echo "== still locked?"
    adb shell dumpsys window 2>/dev/null | grep -iE "isKeyguardShowing|mKeyguardShowing" | head -2
    timeout 20 adb exec-out screencap -p > shots/lock-panel.png 2>/dev/null || true

    # The third claim in LOCK-SCREEN.md: a hosted widget draws on the panel. The panel's own Add
    # button opens the same picker the home uses, and what it places belongs to the lock surface.
    panel_dump() {
      timeout 30 adb shell uiautomator dump --compressed /sdcard/lp.xml > shots/lock-dump.log 2>&1 || true
      timeout 20 adb pull /sdcard/lp.xml shots/lock-panel.xml >> shots/lock-dump.log 2>&1 || true
    }
    panel_tap() {
      panel_dump
      B=$(tr '<' '\n' < shots/lock-panel.xml 2>/dev/null | grep "text=\"$1\"" \
        | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)
      if [ -z "$B" ]; then return 1; fi
      set -- $B
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
      sleep 3
      return 0
    }
    # The panel's tabs are drawn in title case - Notifications, Widgets, Controls - not in the
    # capitals the page headers use, which is why the first run found no WIDGETS tab on a panel that
    # was showing one.
    echo "== the panel's widgets page"
    panel_tap "Widgets" || echo "no Widgets tab on the panel"
    echo "== what the panel says about widgets"
    panel_dump
    tr '<' '\n' < shots/lock-panel.xml 2>/dev/null | sed -n 's/.*text="\([^"]\+\)".*/  \1/p' | head -8
    if panel_tap "Add"; then
      echo "== the picker the panel opened"
      panel_dump
      tr '<' '\n' < shots/lock-panel.xml 2>/dev/null | sed -n 's/.*text="\([^"]\+\)".*/  \1/p' | head -10
      # The picker lists the app first, then each widget it offers under it: Clock, then
      # Analog clock. Either one places a clock; the widget's own name is tried first.
      if panel_tap "Analog clock" || panel_tap "Clock"; then
        echo "the clock was picked; waiting for the panel to draw it"
        sleep 4
        timeout 20 adb exec-out screencap -p > shots/lock-widget.png 2>/dev/null || true
        echo "== the appwidget host bindings while the panel holds a widget"
        adb shell dumpsys appwidget 2>/dev/null | grep -iE "app.uncomplace" | head -6
        echo "== the panel after adding"
        panel_dump
        tr '<' '\n' < shots/lock-panel.xml 2>/dev/null | sed -n 's/.*text="\([^"]\+\)".*/  \1/p' | head -8
      else
        echo "no Clock in the panel's picker"
      fi
    else
      echo "no Add button on the panel's widgets page"
    fi

    adb shell input keyevent 4 > /dev/null 2>&1 || true
    sleep 2
  else
    echo "no frame for the tab window, so it could not be tapped"
  fi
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

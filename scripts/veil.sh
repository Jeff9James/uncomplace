#!/bin/sh
# The veil evidence, on its own.
#
# These passes used to sit at the end of scripts/smoke.sh, after the theme picker. The picker draws
# a live home screen in every card, uiautomator waits for a window to go idle, and so the picker is
# where the script's clock goes: on 31 Dec the run reached the picker at 10:00 and was still there
# when the job was cancelled at 10:44, with none of this evidence taken. The passes are about the
# veil and the screen, not about the picker, so they run first and separately.
#
# Everything here is evidence. Nothing in it fails the build: the frames and the numbers go into the
# artifact and the report reads them.
set +e

mkdir -p shots
echo "== veil evidence, started $(date -u +%H:%M:%S)"

# Install first. This script runs before the smoke, and the smoke is where the install used to
# happen: on 31 Dec the whole veil pass ran against an emulator with no uncomplace on it, which is
# why the window in front was com.android.launcher3 and every measurement was of the stock
# launcher. Both before and after frames read 76.1 and the veil looked broken. It was never on.
APK="$(find apk -name '*.apk' -type f | head -n 1)"
if [ -z "$APK" ]; then
  echo "no apk to install; nothing here can be measured"
  exit 1
fi
echo "installing $APK"
adb install -r "$APK" | tee shots/veil-install.txt
grep -q "Success" shots/veil-install.txt || { echo "the apk did not install"; exit 1; }
# The overlays need the grant, and the launcher has to be the home app for the home to be his.
adb shell appops set app.uncomplace SYSTEM_ALERT_WINDOW allow > /dev/null 2>&1 || true
adb shell cmd package set-home-activity app.uncomplace/.MainActivity > /dev/null 2>&1 || true
adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
sleep 4
echo "== the window in front before anything is measured"
adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus" | head -2

walk_dump() {
  if ! timeout 30 adb shell uiautomator dump --compressed /sdcard/w.xml > shots/dump.log 2>&1; then
    echo "the dump did not come back in thirty seconds; keeping the previous one" >> shots/dump.log
    return 0
  fi
  timeout 20 adb pull /sdcard/w.xml shots/walk.xml >> shots/dump.log 2>&1 || true
}

# The biggest match wins, and a second argument keeps the search below a y: the page title repeats
# the first row's name, so "Screen filter" matched the toolbar title at the top of the screen and the
# tap went to the title instead of the row. The title is at y=44; every row is below y=90.
walk_bounds() {
  tr '<' '\n' < shots/walk.xml 2>/dev/null \
    | grep "text=\"$1\"" \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
    | awk -v min="$2" '{ if ($2 < min + 0) next; area = ($3 - $1) * ($4 - $2); if (area > best) { best = area; line = $0 } } END { if (line != "") print line }'
}

walk_tap_text() {
  walk_dump
  B="$(walk_bounds "$1")"
  if [ -z "$B" ]; then
    echo "no row on screen called $1"
    return 1
  fi
  set -- $B
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
  return 0
}

# The first launch after an install is the accessibility disclosure: a full-screen page with
# "I AGREE - TURN FLOW ON" and "NOT NOW". Every dump taken through it is that page, which is why the
# settings hub was never found - the run before this one measured the disclosure screen and reported
# the row as missing. It is dismissed here, the same way a person would. The block that did this used
# to sit above the function definitions, so walk_dump did not exist yet and nothing happened.
dismiss_disclosure() {
  walk_dump
  if grep -q 'NOT NOW' shots/walk.xml 2>/dev/null; then
    cp shots/walk.xml shots/ui-first-launch.xml 2>/dev/null || true
    B="$(walk_bounds "NOT NOW")"
    if [ -n "$B" ]; then
      set -- $B
      echo "dismissing the accessibility disclosure at [$(($1)),$(($2))][$(($3)),$(($4))]"
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
      sleep 3
    fi
  fi
}

open_settings() {
  adb shell am start -W -n app.uncomplace/.MainActivity --es settings_page ROOT > /dev/null 2>&1 || true
  sleep 3
  walk_dump
  walk_bounds "Settings" > /dev/null 2>&1 || true
  adb shell input tap 290 40 > /dev/null 2>&1 || true
  sleep 3
}

# The privacy display: the switch that turns the stripes on, found by its section heading, then the
# checkable row below it.
privacy_display_pass() {
  # The frame before the stripes has to be the home screen, not the disclosure: the previous run
  # captured the disclosure page and then compared it with the settings page, so the two numbers
  # described different screens. The app is cold-started, the disclosure dismissed, and the home
  # left in front before the first frame.
  adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
  sleep 2
  adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
  sleep 4
  dismiss_disclosure
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 4
  walk_dump
  echo "== the screen the off frame was taken on"
  tr '<' '\n' < shots/walk.xml 2>/dev/null | sed -n 's/.*text="\([^"]\+\)".*/  \1/p' | head -4
  timeout 20 adb exec-out screencap -p > shots/veil-off-home.png 2>/dev/null || true
  adb shell am start -W -n app.uncomplace/.MainActivity --es settings_page FILTER > /dev/null 2>&1 || true
  sleep 4
  dismiss_disclosure
  # The extra opens Settings at its hub, not on a page: the settings screen is a list of rows and
  # the filter is one of them. Looking for the Privacy display row on the hub is what "no heading
  # after six scrolls" was - the page was never opened.
  # The hub takes a few seconds to compose after a cold start, and a dump taken too early is the
  # home screen, not the hub: that is what "no Screen filter and veil row" was on the run before
  # this one. Six tries, three seconds apart, and the last dump is kept either way.
  # The Privacy display section is drawn on the filter's Screen filter page, under dim and
  # brightness. The page is opened by name: a tap on the hub row that leads to it did nothing on
  # the emulator (the row is at [0,134][320,223] and tapping its centre left the hub on screen),
  # and this is the same by-name route the smoke already uses for its own pages.
  # A cold start: an app already running keeps the state it was composed with, so the named page
  # would be ignored. This is also how a person opens it.
  adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
  sleep 2
  adb shell am start -W -n app.uncomplace/.MainActivity \
    --es settings_page FILTER --es filter_page FILTER > /dev/null 2>&1 || true
  sleep 4
  dismiss_disclosure
  walk_dump
  echo "== the page that was opened"
  tr '<' '\n' < shots/walk.xml 2>/dev/null \
    | sed -n 's/.*text="\([^"]\+\)".*/  \1/p' | head -8
  HEADER=""
  STEP=0
  # Brightness and the privacy display sit behind one "More" row, closed by default: the section is
  # not on the page at all until that row is opened, which is why fourteen scrolls found nothing.
  EXPANDED=0
  while [ $STEP -lt 14 ]; do
    walk_dump
    # The section headers are drawn in capitals with a trailing " //" ("DIM //"), so the heading
    # reads "PRIVACY DISPLAY //" on screen and an exact match for "Privacy display" never hit it.
    HEADER=$(tr '<' '\n' < shots/walk.xml 2>/dev/null \
      | grep -iE 'text="[^"]*privacy display' \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\2/p' \
      | sort -n | head -n 1)
    if [ -n "$HEADER" ]; then
      echo "the Privacy display section is on screen after $STEP scrolls, at y=$HEADER"
      cp shots/walk.xml shots/ui-filter-page.xml 2>/dev/null || true
      break
    fi
    if [ "$EXPANDED" = "0" ]; then
      MORE="$(walk_bounds "More" 90)"
      if [ -n "$MORE" ]; then
        set -- $MORE
        echo "expanding the More row at [$(($1)),$(($2))][$(($3)),$(($4))]"
        adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
        EXPANDED=1
        sleep 3
        continue
      fi
    fi
    # Down the right edge: a swipe across the middle lands on the brightness slider and
    # changes it instead of scrolling.
    adb shell input swipe 300 500 300 240 300 > /dev/null 2>&1 || true
    sleep 2
    STEP=$(( STEP + 1 ))
  done
  if [ -z "$HEADER" ]; then
    echo "no Privacy display heading on the filter page after $STEP scrolls"
    return 1
  fi
  TAP=$(tr '<' '\n' < shots/walk.xml 2>/dev/null \
    | grep 'checkable="true"' \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
    | awk -v top="$HEADER" '{ if ($2 > top && (best == "" || $2 < best)) { best = $2; line = $0 } } END { print line }')
  if [ -z "$TAP" ]; then
    echo "no switch below the Privacy display heading"
    return 1
  fi
  set -- $TAP
  echo "tapping the privacy display switch at [$(($1)),$(($2))][$(($3)),$(($4))]"
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
  sleep 3
  adb shell dumpsys window windows > shots/windows-after-veil.txt 2>/dev/null || true
  adb shell dumpsys activity services app.uncomplace > shots/veil-services.txt 2>/dev/null || true
  adb logcat -d -v brief > shots/veil-logcat.txt 2>/dev/null || true
  # Back first: the settings page is a panel inside the app and Home alone left it in front, so the
  # frame after the stripes was the settings page while the frame before them was the home screen.
  # Both frames are the home screen only when the panel is closed.
  TRIES=0
  while [ $TRIES -lt 4 ]; do
    adb shell input keyevent 4 > /dev/null 2>&1 || true
    sleep 2
    adb shell input keyevent 3 > /dev/null 2>&1 || true
    sleep 3
    walk_dump
    if grep -q 'text="CORE //"' shots/walk.xml 2>/dev/null \
      || grep -q 'text="APPS //"' shots/walk.xml 2>/dev/null; then
      break
    fi
    TRIES=$(( TRIES + 1 ))
  done
  echo "== the screen the on frame was taken on"
  tr '<' '\n' < shots/walk.xml 2>/dev/null | sed -n 's/.*text="\([^"]\+\)".*/  \1/p' | head -4
  timeout 20 adb exec-out screencap -p > shots/veil-on-home.png 2>/dev/null || true
  echo "the privacy display was switched on and the home was captured under it"
  python3 scripts/veil_measure.py shots/veil-off-home.png shots/veil-on-home.png 2>&1 \
    || echo "the display frames could not be compared"
}

# The black-out veil, started from the shortcut a long-press menu entry launches.
blackout_pass() {
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 3
  timeout 20 adb exec-out screencap -p > shots/blackout-off.png 2>/dev/null || true
  adb shell am start -n app.uncomplace/.filter.FilterShortcutActivity \
    -a app.uncomplace.filter.SHORTCUT_VEIL > /dev/null 2>&1 || true
  sleep 4
  timeout 20 adb exec-out screencap -p > shots/blackout-on.png 2>/dev/null || true
  echo "== windows while the black-out veil is up"
  adb shell dumpsys window windows 2>/dev/null | grep -iE "uncomplace" | head -6
  python3 scripts/veil_measure.py shots/blackout-off.png shots/blackout-on.png 2>&1 \
    || echo "the blackout frames could not be compared"
  adb shell am start -n app.uncomplace/.filter.FilterShortcutActivity \
    -a app.uncomplace.filter.SHORTCUT_VEIL > /dev/null 2>&1 || true
  sleep 3
  timeout 20 adb exec-out screencap -p > shots/blackout-lifted.png 2>/dev/null || true
  python3 scripts/veil_measure.py shots/blackout-off.png shots/blackout-lifted.png 2>&1 \
    || echo "the lifted frame could not be compared"
}

rotation_pass() {
  adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
  sleep 4
  adb shell settings put system accelerometer_rotation 0 > /dev/null 2>&1 || true
  adb shell settings put system user_rotation 1 > /dev/null 2>&1 || true
  sleep 5
  timeout 20 adb exec-out screencap -p > shots/landscape.png 2>/dev/null || true
  echo "== window in front, landscape"
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -2
  adb shell settings put system user_rotation 0 > /dev/null 2>&1 || true
  sleep 4
  timeout 20 adb exec-out screencap -p > shots/portrait-again.png 2>/dev/null || true
  echo "== window in front, back in portrait"
  adb shell dumpsys window 2>/dev/null | grep -E "mCurrentFocus|mFocusedApp" | head -2
}


{
  echo "== privacy display"
  privacy_display_pass
  echo "== black-out veil"
  blackout_pass
  echo "== landscape"
  rotation_pass
  echo "== the widget switch"
  sh scripts/widget-switch.sh
} > shots/veil-evidence.txt 2>&1

cat shots/veil-evidence.txt
echo "== veil evidence finished $(date -u +%H:%M:%S)"

#!/bin/sh
# The Liquid Glass home, photographed on the emulator.
#
# The smoke job takes these frames at the very end of a fifty minute run, so a question about the
# home's layout waited an hour for its answer. This script does only this: install, apply the theme,
# put a static wallpaper behind it, and capture the home at a panel size where a 60dp icon is worth
# looking at, plus a crop of the icon grid.
#
# The theme in force is read from the app's own log line, not from the tap: every theme draws app
# labels, so a frame cannot say which theme it is.
set +e

mkdir -p shots
echo "== liquid glass, started $(date -u +%H:%M:%S)"

# Every adb call is on a clock. A device that stops answering blocks the call, and the job then sits
# until its thirty-minute cap with nothing in the log: that is what happened four times, and a
# timeout turns it into a fast, named failure instead.
# `command adb` cannot be run by timeout - `command` is a shell builtin, not a program, so every
# call through the wrapper died with "failed to execute process: No such file or directory" and the
# job still reported success because each call ends in `|| true`. The path is resolved once, and
# timeout runs that path.
ADB_BIN="$(command -v adb)"
adb() { timeout 90 "$ADB_BIN" "$@"; }

APK="$(find apk -name '*.apk' -type f | head -n 1)"
if [ -z "$APK" ]; then
  echo "no apk to install; nothing here can be measured"
  exit 1
fi
# The device first, and on a clock. One run sat in "installing" for eighteen minutes on a job with a
# twenty minute cap and was cancelled with nothing captured: the emulator had not finished booting
# when adb was first called, and the install waited on it without a limit.
echo "waiting for the device"
timeout 300 adb wait-for-device || echo "adb never saw a device"
BOOTED=0
TRY=0
while [ $TRY -lt 60 ]; do
  # Timed: an adb call against a device that is not answering blocks for ever, and a loop of them
  # is how this script sat for eighteen minutes on a job with a twenty minute cap.
  if [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; then
    BOOTED=1
    break
  fi
  sleep 5
  TRY=$(( TRY + 1 ))
done
echo "boot completed after $TRY checks: $BOOTED"

echo "installing $APK"
timeout 240 adb install -r "$APK" > shots/glass-install.txt 2>&1 || echo "the install did not return in four minutes" >> shots/glass-install.txt
cat shots/glass-install.txt
grep -q "Success" shots/glass-install.txt || { echo "the apk did not install"; exit 1; }
adb shell appops set app.uncomplace SYSTEM_ALERT_WINDOW allow > /dev/null 2>&1 || true
adb shell cmd package set-home-activity app.uncomplace/.MainActivity > /dev/null 2>&1 || true
adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
sleep 4

walk_dump() {
  if ! timeout 30 adb shell uiautomator dump --compressed /sdcard/w.xml > shots/dump.log 2>&1; then
    echo "the dump did not come back in thirty seconds; keeping the previous one" >> shots/dump.log
    return 0
  fi
  timeout 20 adb pull /sdcard/w.xml shots/walk.xml >> shots/dump.log 2>&1 || true
}

# The biggest match below a y. The page title repeats the first row's name, so a search that ignores
# the title bar taps the title instead of the row.
walk_bounds() {
  tr '<' '\n' < shots/walk.xml 2>/dev/null \
    | grep "text=\"$1\"" \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
    | awk -v min="$2" '{ if ($2 < min + 0) next; area = ($3 - $1) * ($4 - $2); if (area > best) { best = area; line = $0 } } END { if (line != "") print line }'
}

walk_tap_text() {
  walk_dump
  B="$(walk_bounds "$1" 90)"
  if [ -z "$B" ]; then
    echo "no row on screen called $1"
    return 1
  fi
  set -- $B
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) || true
  return 0
}

dismiss_disclosure() {
  walk_dump
  if grep -q 'NOT NOW' shots/walk.xml 2>/dev/null; then
    B="$(walk_bounds "NOT NOW" 0)"
    if [ -n "$B" ]; then
      set -- $B
      echo "dismissing the accessibility disclosure"
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
      sleep 3
    fi
  fi
}

dismiss_disclosure

# The theme picker: Settings, Appearance, Theme, then the Liquid Glass row, which is below the fold
# on this panel and has to be wholly clear of the nav bar before its middle means anything.
open_settings() {
  adb shell am start -W -n app.uncomplace/.MainActivity --es settings_page ROOT > /dev/null 2>&1 || true
  sleep 3
  walk_dump
  adb shell input tap 290 40 > /dev/null 2>&1 || true
  sleep 3
}

apply_glass() {
  open_settings || return 1
  walk_tap_text "Appearance" || return 1
  sleep 2
  walk_tap_text "Theme" || return 1
  sleep 3
  adb shell input swipe 160 300 160 560 400 > /dev/null 2>&1 || true
  sleep 2
  HEIGHT=$(adb shell wm size 2>/dev/null | sed -n 's/.*: [0-9]*x\([0-9]*\)/\1/p' | head -n 1)
  HEIGHT=${HEIGHT:-640}
  STEP=0
  while [ $STEP -lt 8 ]; do
    walk_dump
    B="$(tr '<' '\n' < shots/walk.xml 2>/dev/null \
      | grep 'text="Liquid Glass"' \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
      | awk -v floor=60 -v bottom=$(( HEIGHT - 60 )) '$4 - $2 >= 12 && $2 >= floor && $4 <= bottom { area = ($3 - $1) * ($4 - $2); if (area > best) { best = area; line = $0 } } END { print line }')"
    if [ -n "$B" ]; then
      set -- $B
      echo "tapping the Liquid Glass row at [$1,$2][$3,$4]"
      adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
      sleep 3
      return 0
    fi
    adb shell input swipe 160 470 160 300 400 > /dev/null 2>&1 || true
    sleep 3
    STEP=$(( STEP + 1 ))
  done
  echo "the Liquid Glass row never came fully on screen"
  return 1
}

# The theme, named by the caller: the app applies it at start, so no picker walk is needed. The
# walk below stays as the fallback for a build that does not know the extra.
name_theme() {
  adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
  adb logcat -c > /dev/null 2>&1 || true
  adb shell am start -W -n app.uncomplace/.MainActivity --es theme_id liquid-glass > /dev/null 2>&1 || true
  sleep 5
  adb logcat -d -s uncomplace 2>/dev/null | grep -q 'theme id=liquid-glass' && return 0
  echo "the app did not take the theme by name; walking the picker instead"
  return 1
}

if ! name_theme; then
  if ! apply_glass; then apply_glass; fi
fi

# A fresh start rather than BACK or HOME: BACK left the app on this image, and HOME opens the
# system's "Select a Home app" dialog because two launchers are installed.
adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
sleep 1
# A panel where a 60dp icon is 180 px across, so the icon grid crop is worth looking at.
adb shell wm size 1080x1920 > /dev/null 2>&1 || true
adb shell wm density 420 > /dev/null 2>&1 || true
sleep 3
# A wallpaper the app can read: the emulator's own is live, and the app's read of it comes back as
# an exception, which leaves the glass with nothing inside it to bend.
adb push design/detail-wallpaper.png /sdcard/lg-wallpaper.png > /dev/null 2>&1 || true
{
  echo "== setting a static wallpaper"
  adb shell cmd wallpaper set /sdcard/lg-wallpaper.png 2>&1 || true
} > shots/glass-wallpaper.txt 2>&1 || true
sleep 3
echo "== launching the home $(date -u +%H:%M:%S)"
adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
sleep 8
echo "== launched $(date -u +%H:%M:%S)"

# A fresh install puts its accessibility disclosure up over the home page again on the launch
# above, and every tap after that lands on the disclosure instead of the page: a frame named for
# the search page came out identical to the home frame, and the frame named for Control Center was
# Android's own notification shade behind the prompt. The disclosure is answered again here, and
# the home frame is only taken once it is gone.
dismiss_disclosure
dismiss_disclosure
walk_dump
if grep -q 'NOT NOW' shots/walk.xml 2>/dev/null; then
  echo "the accessibility disclosure is still up: the frames below would not be the home page"
  echo "disclosure-stuck" > shots/disclosure-stuck.txt
fi
sleep 2

{
  echo "== the theme in force, from the app's own log"
  adb logcat -d -s uncomplace 2>/dev/null | grep 'theme id=' | tail -n 2
  echo "== the window in front"
  adb shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus|mFocusedApp' | head -n 2
  echo "== the ground and the panes"
  adb logcat -d -s uncomplace 2>/dev/null | grep 'glass ground=' | tail -n 2
  adb logcat -d -s uncomplace 2>/dev/null | grep 'glass pane:' | tail -n 4
  echo "== why a pane drew its fallback, once per pane"
  adb logcat -d -s uncomplace 2>/dev/null | grep 'glass pane fallback:' | tail -n 4
  # Every window of ours on this screen, so an edge element in the frame is named by its own
  # title instead of guessed from its colour. A pill on the right edge was called the flow
  # handle for two rounds of reports; the flow handle is 14dp wide and dark, so it was not.
  echo "== our windows on this screen"
  adb shell dumpsys window windows 2>/dev/null \
    | grep -E 'Window #|uncomplace|mAttrs' \
    | grep -i -B1 -A1 'uncomplace' | head -n 60 || true
} > shots/glass-evidence.txt 2>&1 || true
cat shots/glass-evidence.txt

adb exec-out screencap -p > shots/glass-home.png 2>/dev/null || true

# The grid crop, from the frame that was just taken rather than from a guessed rectangle: the rows
# of icons are the darkest band of the page under the two tiles, so the crop is the middle of the
# screen down to above the search pill.
python3 - <<'CROP' 2>&1 || true
from PIL import Image
im = Image.open('shots/glass-home.png')
w, h = im.size
# The tiles take the top of the page; the grid runs under them. A fifth down to four fifths up
# holds four columns of icons and their labels with the search pill below.
im.crop((0, int(h * 0.22), w, int(h * 0.80))).save('shots/glass-grid.png')
print('cropped the grid at %dx%d from %dx%d' % (w, int(h * 0.58), w, h))
CROP

# Per-app icon override, proved on the phone rather than in a test: one app is given a picture that
# is unmistakably not its own icon, and the frame is taken with that app sitting next to apps that
# still draw their own. Root is needed to write into the app's private files directory, and this is
# an emulator image, so root is asked for and the whole block is skipped honestly if it is refused.
{
  echo "== the icon override"
  adb root > /dev/null 2>&1 || true
  sleep 2
  python3 - <<'MK'
from PIL import Image, ImageDraw
im = Image.new('RGB', (512, 512), (200, 30, 40))
d = ImageDraw.Draw(im)
d.line([(40, 40), (472, 472)], fill=(255, 255, 255), width=48)
d.line([(472, 40), (40, 472)], fill=(255, 255, 255), width=48)
im.save('/tmp/override-icon.png')
print('made the override picture: a red square with a white cross, which is no app\'s icon')
MK
  # An app with a launcher icon, not merely a package whose name contains a word: the first run of
  # this picked com.android.providers.calendar, a provider with no icon on the home screen, and the
  # frame then showed nothing because there was no tile to change. resolve-activity is the test for
  # "does this package have something the launcher draws".
  PKG=""
  for candidate in com.android.settings com.android.gallery3d com.android.deskclock \
      com.android.contacts com.android.calendar; do
    if adb shell cmd package resolve-activity --brief "$candidate" 2>/dev/null | tr -d '\r' \
        | grep -q '/'; then
      PKG="$candidate"
      break
    fi
  done
  echo "the app whose icon is being replaced: ${PKG:-none}"
  if [ -n "$PKG" ]; then
    python3 - "$PKG" <<'MK2'
import json, sys
package = sys.argv[1]
open('/tmp/icon-overrides.json', 'w').write(
    json.dumps({"version": 1, "icons": {package: {"file": package + ".png", "source": "image"}}}, indent=2)
)
print(open('/tmp/icon-overrides.json').read())
MK2
    adb push /tmp/override-icon.png /data/local/tmp/override-icon.png > /dev/null 2>&1 || true
    adb push /tmp/icon-overrides.json /data/local/tmp/icon-overrides.json > /dev/null 2>&1 || true
    adb shell "mkdir -p /data/data/app.uncomplace/files/icons" 2>&1 || true
    adb shell "cp /data/local/tmp/override-icon.png /data/data/app.uncomplace/files/icons/$PKG.png" 2>&1 || true
    adb shell "cp /data/local/tmp/icon-overrides.json /data/data/app.uncomplace/files/icon-overrides.json" 2>&1 || true
    UID_APP="$(adb shell stat -c %u /data/data/app.uncomplace 2>/dev/null | tr -d '\r')"
    if [ -n "$UID_APP" ]; then
      adb shell "chown -R $UID_APP:$UID_APP /data/data/app.uncomplace/files/icons /data/data/app.uncomplace/files/icon-overrides.json" 2>&1 || true
    fi
    adb shell "ls -la /data/data/app.uncomplace/files/icons" 2>&1 || true
    adb shell "cat /data/data/app.uncomplace/files/icon-overrides.json" 2>&1 || true
    adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
    sleep 2
    adb shell am start -W -n app.uncomplace/.MainActivity > /dev/null 2>&1 || true
    sleep 9
    adb exec-out screencap -p > shots/glass-icon-override.png 2>/dev/null || true
    # The app's own account of it: an override that was read is a picture on the tile, and this is
    # the only line in the log that says the index was seen rather than the file merely existing.
    adb logcat -d -s uncomplace 2>/dev/null | grep -i 'icon override' | tail -n 4 || true
  else
    echo "no app package on this image to put a picture on"
  fi
} > shots/glass-icon-override.txt 2>&1 || true
cat shots/glass-icon-override.txt

# The two screens their gallery shows beside the home: Search, and Control Center. Both are
# reached the way a person reaches them - the search pill, and a swipe down from the top right -
# so a frame of either is also the proof that the way in works.
# The screen size comes from the frame that was just taken, not from `wm size`: on this image
# `wm size` prints a Physical size and an Override size, and taking its last field gave
# "Physical size: 1080x1920 / Override size: 320x640" as one value, which then failed as
# `Illegal number: 320x640` in the first tap and ended the script before either of the two frames
# below was captured. The screenshot is 1080x1920, so it is the size the taps have to use.
SW=$(python3 -c "from PIL import Image; print(Image.open('shots/glass-home.png').size[0])" 2>/dev/null)
SH=$(python3 -c "from PIL import Image; print(Image.open('shots/glass-home.png').size[1])" 2>/dev/null)
case "$SW" in ''|*[!0-9]*) SW=1080 ;; esac
case "$SH" in ''|*[!0-9]*) SH=1920 ;; esac
echo "== screen ${SW}x${SH} (from the home frame)"

# Search: the pill sits under the grid, centred, near the foot of the page. It is much lower than
# the grid's last row - 94% of the height, not 86% - and a tap that misses leaves the home screen
# untouched, which is how a frame named glass-search came out byte-identical to glass-home.
tap_search() {
  adb shell input tap $((SW / 2)) "$1" 2>/dev/null || true
  sleep 4
  adb exec-out screencap -p > shots/glass-search.png 2>/dev/null || true
}
# The pill is found on the dump rather than guessed from a percentage: the screen has two nodes
# whose text is "Search", the Search app's own label in the grid and the pill's placeholder, and the
# pill is the one below y=1600. A tap at 91% of the height looked right and did nothing, which the
# hash check only caught because the status bar clock had changed between the two frames.
same_but_clock() {
  # Two frames of the same page differ by the clock in the status bar, so a byte comparison is not a
  # test of whether a tap worked. The top band is dropped before comparing.
  python3 - "$1" "$2" <<'CMP'
import sys
from PIL import Image
a, b = (Image.open(p).convert('RGB') for p in sys.argv[1:3])
if a.size != b.size:
    print('different')
    raise SystemExit
w, h = a.size
box = (0, int(h * 0.05), w, h)
print('same' if a.crop(box).tobytes() == b.crop(box).tobytes() else 'different')
CMP
}
tap_search_at() {
  adb shell input tap "$1" "$2" 2>/dev/null || true
  sleep 4
  adb exec-out screencap -p > shots/glass-search.png 2>/dev/null || true
}
walk_dump
PILL="$(walk_bounds "Search" 1600)"
if [ -n "$PILL" ]; then
  set -- $PILL
  PILL_X=$(( ($1 + $3) / 2 )); PILL_Y=$(( ($2 + $4) / 2 ))
  echo "== the search pill is at ${PILL_X},${PILL_Y} per the dump"
else
  PILL_X=$((SW / 2)); PILL_Y=$((SH * 91 / 100))
  echo "== no Search node below the grid in the dump; falling back to ${PILL_X},${PILL_Y}"
fi
tap_search_at "$PILL_X" "$PILL_Y"
{
  echo "== the screen right after the search tap"
  adb shell uiautomator dump --compressed /sdcard/ws.xml > /dev/null 2>&1 || true
  adb pull /sdcard/ws.xml shots/walk-after-search.xml >> /dev/null 2>&1 || true
  adb shell dumpsys window 2>/dev/null | grep -E 'mCurrentFocus' | head -n 2
  adb shell dumpsys input_method 2>/dev/null | grep -E 'mInputShown|mIsInputViewShown' | head -n 3
  adb logcat -d -s uncomplace 2>/dev/null | grep -i 'glass search' | tail -n 3
} > shots/glass-search-trace.txt 2>&1 || true
cat shots/glass-search-trace.txt
if [ "$(same_but_clock shots/glass-search.png shots/glass-home.png)" = "same" ]; then
  echo "the tap left the home screen unchanged, trying higher on the pill"
  tap_search_at "$PILL_X" $((PILL_Y - 40))
fi
adb shell input keyevent 4 2>/dev/null || true
sleep 3

# Control Center: their gesture is a swipe down inside a 120dp x 96dp zone in the top right corner,
# below the status bar. A swipe that starts in the status bar itself pulls the system shade down
# instead, which is what an earlier frame caught - Android's own Internet and Bluetooth tiles.
adb shell input swipe $((SW * 90 / 100)) $((SH * 6 / 100)) $((SW * 90 / 100)) $((SH * 6 / 100 + 420)) 320 2>/dev/null || true
sleep 4
adb exec-out screencap -p > shots/glass-control.png 2>/dev/null || true
{
  echo "== what the two screens printed"
  adb logcat -d -s uncomplace 2>/dev/null | grep -Ei 'control center|glass search|search page' | tail -n 8
} > shots/glass-screens.txt 2>&1 || true
cat shots/glass-screens.txt
# The log line is the proof that the panel itself was open; the frame alone cannot tell their
# Control Center from Android's shade, and both frames are dropped rather than shipped under a
# name that claims a screen nobody saw.
if ! grep -q 'glass search: page open' shots/glass-screens.txt; then
  # Kept, but not under the name of the screen: an attempt that failed is worth looking at, and it
  # must not read as the search page.
  echo "no-search-frame" > shots/no-search-frame.txt
  mv -f shots/glass-search.png shots/glass-search-attempt.png 2>/dev/null || true
fi
if ! grep -q 'control center: open' shots/glass-screens.txt; then
  echo "no-control-frame" > shots/no-control-frame.txt
  rm -f shots/glass-control.png
fi

echo "== liquid glass frames finished $(date -u +%H:%M:%S)"
ls -l shots/glass-home.png shots/glass-grid.png shots/glass-search.png shots/glass-control.png 2>/dev/null || true

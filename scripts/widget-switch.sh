#!/bin/sh
# The widget switch, before and after, on the device.
#
# uncomplace ships exactly one widget, the filter's, and the manifest declares it disabled so no
# launcher's long-press menu offers a Widgets entry for this app. The rule for this app's own icon
# is that it carries none until someone asks for the widget from the filter's settings.
#
# That is an argument from the manifest until it is read off a device. This pass reads three things
# with the switch off, flips the switch, and reads the same three again:
#   - the component's own enabled state, from dumpsys package;
#   - the app's own "Add a widget" picker, which is what a long press on empty space opens and what
#     is built from the installed providers;
#   - the home screen's long-press menu, when the icon is on the grid at all.
# Nothing here fails the build: it writes the evidence and the report reads it.
set +e

mkdir -p shots

# The component's state as the system sees it. `dumpsys appwidget` is the registry every picker
# reads from, so a provider missing here cannot appear in any launcher's menu. `dumpsys package`
# is read too, for the component's own enabled flag.
read_component() {
  echo "  -- appwidget registry"
  adb shell dumpsys appwidget 2>/dev/null | grep -iE "uncomplace" | head -6
  echo "  -- package, this component"
  adb shell dumpsys package app.uncomplace 2>/dev/null \
    | grep -iE "enabledComponents|disabledComponents" -A6 | grep -iE "uncomplace|none|:" | head -8
}

# What the app's own picker offers. Long press on empty space opens it when widgets are on the home.
read_picker() {
  adb shell input keyevent 3 > /dev/null 2>&1 || true
  sleep 3
  adb shell input swipe 160 300 160 300 900 > /dev/null 2>&1 || true
  sleep 3
  # The picker keeps the list it was opened with, and its own "Refresh the list" is how a person
  # makes it read the providers again. Without this the after-dump showed the before-list.
  timeout 20 adb shell uiautomator dump --compressed /sdcard/r.xml > /dev/null 2>&1 || true
  timeout 20 adb pull /sdcard/r.xml /tmp/r.xml > /dev/null 2>&1 || true
  REFRESH=$(tr '<' '\n' < /tmp/r.xml 2>/dev/null | grep 'text="Refresh the list"' \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)
  if [ -n "$REFRESH" ]; then
    set -- $REFRESH
    adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
    sleep 3
  fi
  timeout 30 adb shell uiautomator dump --compressed /sdcard/p.xml > shots/widget-dump.log 2>&1 || true
  timeout 20 adb pull /sdcard/p.xml shots/widget-picker.xml >> shots/widget-dump.log 2>&1 || true
  tr '<' '\n' < shots/widget-picker.xml 2>/dev/null \
    | sed -n 's/.*text="\([^"]\+\)".*/  \1/p' > shots/widget-picker.txt
  echo "  -- the picker, in full: $(wc -l < shots/widget-picker.txt) lines"
  sed -n '1,40p' shots/widget-picker.txt
  # What this dump is, honestly: the picker opens on a long press on empty space only while
  # widgets are on the home, and on this emulator they are off, so the long press brings the hidden
  # home widgets back instead. The lines above are then the home's own widgets, not a picker. The
  # registry above is the list every picker is built from, and it is the evidence this pass rests on.
  if grep -qi "uncomplace" shots/widget-picker.txt 2>/dev/null; then
    echo "  -- this app's own widget appears in this dump"
  else
    echo "  -- this app's own widget does not appear in this dump (see the note in the script)"
  fi
  if grep -q "Add a widget" shots/widget-picker.txt 2>/dev/null; then
    echo "  -- the picker itself was open for this dump"
  else
    echo "  -- the picker was not open: this dump is the home screen, not the picker"
  fi
  adb shell input keyevent 4 > /dev/null 2>&1 || true
  sleep 2
}

echo "== the widget switch, started $(date -u +%H:%M:%S)"

echo "== with the switch off: the component"
read_component
echo "== with the switch off: the picker"
read_picker

# Flip it the way a person does: the filter's Veil page, the widget switch at the bottom.
adb shell am force-stop app.uncomplace > /dev/null 2>&1 || true
sleep 2
adb shell am start -W -n app.uncomplace/.MainActivity \
  --es settings_page FILTER --es filter_page VEIL > /dev/null 2>&1 || true
sleep 4
timeout 30 adb shell uiautomator dump --compressed /sdcard/v.xml > shots/widget-dump.log 2>&1 || true
timeout 20 adb pull /sdcard/v.xml shots/widget-veil-page.xml >> shots/widget-dump.log 2>&1 || true
if grep -q "NOT NOW" shots/widget-veil-page.xml 2>/dev/null; then
  B=$(tr '<' '\n' < shots/widget-veil-page.xml | grep 'text="NOT NOW"' \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' | head -n 1)
  if [ -n "$B" ]; then
    set -- $B
    adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
    sleep 3
    adb shell am start -W -n app.uncomplace/.MainActivity \
      --es settings_page FILTER --es filter_page VEIL > /dev/null 2>&1 || true
    sleep 4
  fi
fi

# The widget section is at the bottom of the veil page, under the sleep timer, and the page has
# other switches above it: the first run tapped the floating-button switch and called it the widget
# one. The row is found by its own label, "Show the widget", and the switch is the checkable in that
# row's band.
SWITCH=""
STEP=0
while [ $STEP -lt 14 ]; do
  timeout 30 adb shell uiautomator dump --compressed /sdcard/v.xml > shots/widget-dump.log 2>&1 || true
  timeout 20 adb pull /sdcard/v.xml shots/widget-veil-page.xml >> shots/widget-dump.log 2>&1 || true
  ROW_Y=$(tr '<' '\n' < shots/widget-veil-page.xml 2>/dev/null \
    | grep 'text="Show the widget"' \
    | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\2 \4/p' | head -n 1)
  if [ -n "$ROW_Y" ]; then
    set -- $ROW_Y
    TOP=$1
    BOTTOM=$2
    SWITCH=$(tr '<' '\n' < shots/widget-veil-page.xml 2>/dev/null \
      | grep 'checkable="true"' \
      | sed -n 's/.*bounds="\[\([0-9]*\),\([0-9]*\)\]\[\([0-9]*\),\([0-9]*\)\]".*/\1 \2 \3 \4/p' \
      | awk -v top="$TOP" -v bottom="$BOTTOM" '{ if ($2 >= top - 20 && $4 <= bottom + 20) { print } }' | head -n 1)
    if [ -n "$SWITCH" ]; then break; fi
  fi
  adb shell input swipe 300 500 300 240 300 > /dev/null 2>&1 || true
  sleep 2
  STEP=$(( STEP + 1 ))
done
if [ -n "$SWITCH" ]; then
  set -- $SWITCH
  echo "turning the widget switch on at [$(($1)),$(($2))][$(($3)),$(($4))]"
  adb shell input tap $(( ($1 + $3) / 2 )) $(( ($2 + $4) / 2 )) > /dev/null 2>&1 || true
  sleep 4
else
  echo "no widget switch found on the veil page after $STEP scrolls"
fi
adb shell input keyevent 4 > /dev/null 2>&1 || true
sleep 2

echo "== with the switch on: the component"
read_component
echo "== with the switch on: the picker"
read_picker

echo "== the widget switch finished $(date -u +%H:%M:%S)"

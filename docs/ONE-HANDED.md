# The pie

A handle on the edge of the home screen. Swipe inward and a ring opens beside it; slide onto a
slice and let go. Apps, actions and sliders, all of it reachable with one thumb.

This is the launcher's answer to **Pie**, published on Google Play as
[Sensu: One-Hand Controls](https://play.google.com/store/apps/details?id=com.piyush.pie)
(`com.piyush.pie`, Piyush M., released 3 November 2026, 10K+ installs). Read that listing and the
developer's [privacy policy](https://github.com/Piyush7890/PrivacyPolicy/blob/main/Sensu.md) for
what it claims; this page records what of it uncomplace has, and what it cannot have.

## What Pie is, and why this is not a copy of it

Pie is **not a launcher**. It is a pie menu drawn by an **accessibility service** over whatever app
is on screen: the handle floats on the edge everywhere, the ring opens over other apps, and the
slices are system actions (back, recents, the shade, quick settings, lock, screenshot).

The action catalog itself is now 74 actions and has its own page: `docs/ONE-HANDED-ACTIONS.md`
records every one of them, which grant it needs, and what is deliberately absent.

A home screen has no accessibility service, so the same ring can only be drawn on the home screen,
and the actions it can perform are the ones a launcher is allowed to perform. That is the honest
line this page draws.

## Reproduced

| Pie | Here |
| --- | --- |
| A handle on the left or right edge, size and position up to you | `handle.side`, `handle.lengthDp`, `handle.position`, `handle.opacity` |
| Eight handle shapes | `handle.shape`: capsule, line, dot, notch, tab, chevron, wedge, pill. All eight, no purchase |
| Swipe in from the handle, slide onto a slice, let go | The handle owns the whole gesture; release runs the slice |
| Ready-made rings, plus one ring of your own | Four rings ship: your ring, toggles, sound and screen, recent apps. Any number more |
| Rings inside rings (Pro in Pie) | A slice of kind `ring` opens that ring in place |
| Apps and their icons in the ring | Slice kind `app`, with the app's own label and icon |
| Sliders that bend round the ring | Slice kind `slider`: media, ring and alarm volume, brightness. Dragged along its own arc, written while the finger moves |
| Recent apps | A ring of the apps this launcher opened, most recent first |
| Ring size, hole, gap, and how fast it opens down to instant | `look.sizeDp`, `look.holeDp`, `look.gapDeg`, `look.speedMs` (0 is instant) |
| Haptics, and soft sounds | `look.haptic` 0-3, `look.sound` |
| Colour styles | `look.theme`: tonal, AMOLED black, one colour of your own |
| Hold a slice for a second action (Pro in Pie) | A slice's `hold` field, run when the slice is held 500 ms |
| Backup and restore of the whole setup (Pro in Pie) | The setup is JSON: copy it out, paste one in, hand the schema to a model |
| Pause it without turning it off | `enabled` in the setup, and the switch at the top of its settings |

## Approximated

| Pie | Here | Why it differs |
| --- | --- | --- |
| The ring opens under the thumb | The ring is centred beside the handle, fully on screen | Pie draws over any app, so its ring can hang off the edge; a home screen ring has to fit inside the home screen |
| A tap on a handle that does not open the pie passes through to the app underneath | A tap on the handle opens the ring | There is no app underneath on the home screen; passing a tap through to the grid below would be a silent miss |
| Recent apps are the apps that were in front | Recent apps are the apps this launcher launched | Android never tells a launcher which app is in front; the honest source is our own launch history |
| Haptics as strong as you like | Four levels: off, on open, on open and on each slice, on open, each slice and the choice | Compose exposes haptic *types*, not amplitude |
| Now playing, calendar and current app in the ring (Pro in Pie) | Not built | Each needs a service or a permission that is its own project: a notification listener, READ_MEDIA/READ_CALENDAR, and the accessibility service respectively |
| Flashlight strength as a slider | Not built | `FLASH_INFO_STRENGTH_MAXIMUM_LEVEL` exists, but almost no phone exposes a usable level range; the torch is a switch |

## Reproduced through the accessibility service

Back, home, recents, the notification shade, quick settings, the power menu, lock and screenshot
are global actions: only an accessibility service can perform them. uncomplace has exactly one,
serial 13's `FlowAccessibilityService`, and the pie does not bring a second. A slice with one of
those actions goes through `FlowRuntime.runner(context)` / `FlowRunner.globalAction()`, so the
action, its label and its failure reporting are the same code Flow uses.

With the service off, the slice still shows, and pressing it says what it needs and opens the
accessibility page. Nothing else in the ring depends on it: apps, the launcher's own actions and
the sliders all work with the service off, and the app stays fully usable.

The system ring (`rings[].id = "system"`) is the eight of them. It is a ring, not a separate
feature, so it can be edited, renamed, or deleted like any other.

## Not built, and why

- Page up / page down, scroll to top / bottom, act on the current app: these need the service to
  read or drive the screen's content, which `canRetrieveWindowContent=false` deliberately does not
  do.
- Steps aside in games, full-screen video, landscape and the lock screen: a launcher is not on
  screen there to step aside.
- The Shizuku/adb actions: Night Light, grayscale, animation speed, show taps.

## Two handles, two edges

The flow handle and the pie's handle are different interactions and they do not merge: the pie
keeps the right edge by default, the flow handle takes the left, and both sides are configurable
in their own settings.

## What is real, and what is not

Every number on the ring's settings is the value in force. Nothing is stubbed, nothing is
pretended:

- The torch's on/off state is what **this app** last set. Android does not hand it back.
- Auto-rotate and brightness read and write `Settings.System`, and both need `WRITE_SETTINGS`,
  which the user grants from Settings; the first slice that needs it says so and opens that page.
- Do Not Disturb needs notification-policy access, and does the same.
- Volume is `AudioManager`, stream by stream.
- Wi-Fi is the system's own Wi-Fi panel.

## The setup, as JSON

Every field has a default, an unknown field is reported and ignored, and a number out of range is
clamped. A setup that says `{}` is a working ring. The schema is in the app (Settings → One Handed Mode →
Schema), in `OneHandedSetup.SCHEMA_DOC`, and here:

```json
{
  "schemaVersion": 1,
  "enabled": true,
  "handle": {
    "side": "left | right",
    "shape": "capsule | line | dot | notch | tab | chevron | wedge | pill",
    "lengthDp": "64-240", "position": "0.0-1.0 along the edge", "opacity": "0.15-1.0"
  },
  "look": {
    "sizeDp": "160-320", "holeDp": "40-120, smaller than half the size",
    "gapDeg": "0-12", "speedMs": "0-400, 0 is instant", "haptic": "0-3", "sound": true,
    "theme": "tonal | amoled | custom", "color": "ARGB int, custom only"
  },
  "primaryRing": "the id of the ring the handle opens",
  "rings": [
    { "id": "string", "kind": "static | recent", "name": "string, optional",
      "slices": [
        { "kind": "app", "value": "com.example/.Main" },
        { "kind": "action", "value": "any action id; docs/ONE-HANDED-ACTIONS.md lists all 74" },
        { "kind": "slider", "value": "media-volume | ring-volume | alarm-volume | brightness" },
        { "kind": "ring", "value": "the id of another ring" },
        { "kind": "action", "value": "flashlight", "hold": "do-not-disturb", "label": "optional" }
      ] }
  ]
}
```

## Screenshots

`docs/screenshots/pie-ring-0.png` is the ring drawn by `OneHandedRenderTest`, through the same code the
launcher runs. Regenerate it with:

```bash
./gradlew testDebugUnitTest --tests '*OneHandedRenderTest*' -PrecordRoborazzi
```

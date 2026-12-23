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

The action catalog itself is now 83 actions and has its own page: `docs/ONE-HANDED-ACTIONS.md`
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
| Rings inside rings (Pro in Pie) | A slice of kind `ring` opens that ring in place, and one tap in the ring's centre goes back to the ring it came from rather than closing everything |
| Apps and their icons in the ring | Slice kind `app`, with the app's own label and icon |
| Sliders that bend round the ring | Slice kind `slider`: media, ring and alarm volume, brightness. Dragged along its own arc, written while the finger moves |
| Recent apps | A ring of the apps this launcher opened, most recent first |
| Ring size, hole, gap, and how fast it opens down to instant | `look.sizeDp`, `look.holeDp`, `look.gapDeg`, `look.speedMs` (0 is instant) |
| Haptics, and soft sounds | `look.haptic` 0-3, `look.sound` |
| Colour styles | `look.theme`: tonal, AMOLED black, one colour of your own |
| Hold a slice for a second action (Pro in Pie) | A slice's `hold` field, run when the slice is held 500 ms. It can run an action, open an app, open another ring, or show that app's own info page |
| Hold a group or a ring for a second action (Pro in Pie) | A group is a `ring` slice and a ring has its own `hold`; the same 500 ms on a group slice or on the ring's centre runs it |
| Steps aside in the apps you pick (Pro in Pie) | `stepAside` in the setup: a list of packages, and the ring does not open in them |
| App info for a chosen app (Pro in Pie) | A hold target `appinfo` on an app slice opens that app's own settings page |
| Ring themes that change the form, not only the colour | `look.ringTheme`: `expressive` (the ring as it has always been drawn), `glass` (a pane: translucent wedges that take the wallpaper's colour, no tiles, a hairline rim, rounded ends), `monolith` (one stone: gaps closed, no tiles, the middle filled with the same colour, a hairline rim, a heavy set label) or `retro` (printed: every wedge outlined in ink on a paper ground, warm palette, flat ink). The form itself is `OneHandedRingForm` in `data/OneHandedLook.kt`. Expressive is the default, so every saved setup renders exactly as before |
| Backup and restore of the whole setup (Pro in Pie) | The setup is JSON: copy it out, paste one in, hand the schema to a model |
| Pause it without turning it off | `enabled` in the setup, and the switch at the top of its settings |

## Approximated

| Pie | Here | Why it differs |
| --- | --- | --- |
| The ring opens under the thumb | The ring is centred beside the handle, fully on screen | Pie draws over any app, so its ring can hang off the edge; a home screen ring has to fit inside the home screen |
| A tap on a handle that does not open the pie passes through to the app underneath | A tap on the handle opens the ring | There is no app underneath on the home screen; passing a tap through to the grid below would be a silent miss |
| Recent apps are the apps that were in front | Recent apps are the apps this launcher launched | Android never tells a launcher which app is in front; the honest source is our own launch history |
| Haptics as strong as you like | Four levels: off, on open, on open and on each slice, on open, each slice and the choice | Compose exposes haptic *types*, not amplitude |
| Now playing, calendar and current app in the ring (Pro in Pie) | Built, from the sources the app already holds | Now playing and the song position come from the media session the capsule already reads through the notification listener; the current app comes from usage access; the calendar needs `READ_CALENDAR`, which is asked for when a ring first carries a calendar slice, and a ring with no grant shows the row that asks rather than an empty slice |
| Flashlight strength as a slider | Built | `FLASH_INFO_STRENGTH_MAXIMUM_LEVEL` exists; where a phone exposes no usable level range the slider says so and the torch stays a switch |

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

- Steps aside in full-screen video. The list, the gate and the other two triggers are built (see
  below); video is the one Sensu reads from its own overlay and a launcher cannot see: no other
  app's window state is readable here, so that answer stays with the overlay host rather than
  being guessed at from "a media session is playing".
- Force stop, for the app a slice points at. It needs either `KILL_BACKGROUND_PROCESSES`, which
  cannot stop a foreground app and which this app does not hold, or a click-by-text step in the
  flow runner, which does not exist yet. App info is built; force stop is the one row left open.
- The Shizuku/adb actions: Night Light, grayscale, animation speed, show taps.

Page up and page down, scroll to the top and to the bottom, and acting on the app in front were
on this list until the action catalog was rebuilt; all eight are built now, through the service's
gestures and through usage access, and `docs/ONE-HANDED-ACTIONS.md` says how each one runs.

## Second actions, rings inside rings, and stepping aside

The one handed mode's four structural pieces, added together because they are one shape: a ring
can hold another ring, a group can do something else when held, and the whole thing can keep out
of the apps you choose.

- **A ring inside a ring has a way back.** Releasing a `ring` slice pushes the ring it names onto
  a stack. A tap in the centre of a ring that has a parent pops one level and leaves the ring
  open; a tap in the centre of the ring the handle opened closes it, and so does a tap outside the
  slices. The stack is `OneHandedRings`, and it is pure and tested.
- **A hold runs a target, not just an action.** `hold` on a slice and on a ring is written as
  `action:<id>`, `app:<flattened component>`, `ring:<ring id>` or `appinfo`. A bare action id is
  still read as an action, so every setup written before targets existed keeps working. A group's
  hold naming a ring opens that ring; anything else runs. The ring's own centre gets the same
  treatment, so a ring is a group with a second action of its own. Both use the same 500 ms the
  slice hold already used, so there is one hold threshold in the app, not two.
- **Step-aside is a list, a rule and a gate.** `stepAside` holds package names; `OneHandedStepAside`
  decides whether a package is on it; `OneHandedAside` decides whether the ring stays shut, and in
  what order the reasons win: the lock screen first, then a chosen app, then full-screen video,
  then landscape. The handle asks before it opens, the settings page lists every app with a
  switch, and the two answers it can read itself are read on every resume rather than once:
  `KeyguardManager` for the lock screen and the phone's own orientation for landscape. An
  unreadable keyguard answer counts as unlocked, because the ring shows nothing private and a
  wrong "locked" would only take the ring away. The chosen-app list fires the moment a host that
  draws the ring over other apps passes the real package; the home screen is itself the app in
  front, so it passes nothing and the list stays quiet there. That is the honest status: the gate
  is built and tested, and it needs the overlay host to hand over the package.

The two surfaces a person sets this on are captured from the same composables the app draws, so a
row that loses its switch or a picker that flattens seventy actions into one list shows up in a
frame: `docs/screenshots/onehanded-step-aside-rows.png` is the list of apps the ring stays out of,
and `docs/screenshots/onehanded-hold-picker.png` is the hold picker, actions under their groups and
what a hold can open under its own. Both come from `OneHandedHoldRenderTest`, which also holds the
search field to what it does: it waits for a finger rather than taking focus when the list opens,
and typing in it narrows the rows to the ones that match.

The same list inside the dialog it opens in is `docs/screenshots/onehanded-step-aside.png`, taken
on a device rather than by a test. A text field inside a dialog window does not report idle under
Robolectric in this project, which four runs established, so that frame is committed from a phone
and not from the harness. Nothing about the dialog is untested for it: the list, the switches and
the search are the rows above, and the dialog is the same composable with the window around it.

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
  "stepAside": ["com.example.game", "the packages the ring stays shut in"],
  "rings": [
    { "id": "string", "kind": "static | recent", "name": "string, optional",
      "hold": "what a hold on the ring's centre runs",
      "slices": [
        { "kind": "app", "value": "com.example/.Main" },
        { "kind": "action", "value": "any action id; docs/ONE-HANDED-ACTIONS.md lists all 74" },
        { "kind": "slider", "value": "media-volume | ring-volume | alarm-volume | brightness" },
        { "kind": "ring", "value": "the id of another ring" },
        { "kind": "action", "value": "flashlight", "hold": "action:do-not-disturb", "label": "optional" }
      ] }
  ],
  "hold targets": "action:<id> | app:<flattened component> | ring:<ring id> | appinfo"
}
```

## Screenshots

`docs/screenshots/pie-ring-0.png` is the ring drawn by `OneHandedRenderTest`, through the same code the
launcher runs. Regenerate it with:

```bash
./gradlew testDebugUnitTest --tests '*OneHandedRenderTest*' -PrecordRoborazzi
```

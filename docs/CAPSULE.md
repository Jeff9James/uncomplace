# The capsule: what it is, what it needs, and what has not been checked on a phone

The capsule is the island and notch feature: one overlay window around the front camera cutout
that shows what is happening right now and takes a gesture to run an action. The feature list and
its status live in [FEATURES-CAPSULE.md](FEATURES-CAPSULE.md); this file is the engineering record.

## How it is put together

| File | What it owns |
|---|---|
| `capsule/CapsuleService.kt` | the overlay window, the foreground service that keeps it, the battery receiver |
| `capsule/CapsuleNotifications.kt` | the notification listener, and `CapsuleRuntime`, which turns notifications into activities |
| `capsule/CapsuleMediaWatcher.kt` | the media session behind the music card |
| `capsule/CapsuleReply.kt` | sending a reply through the notification's own `RemoteInput` |
| `capsule/CapsuleActivity.kt` | what the capsule can be showing, and which one wins |
| `capsule/CapsuleController.kt` | the live state the overlay draws |
| `capsule/CapsuleGeometry.kt` | shape, size and pixel position, as pure maths |
| `capsule/CapsuleGesture.kt` | gestures, the actions they can run, and what each action needs |
| `capsule/CapsuleActions.kt` | running an action |
| `capsule/CapsuleSettings.kt` | everything a person can change, one store read by the overlay and the settings page |
| `capsule/CapsuleUi.kt` | the pill, which surface is open, and the dialer |
| `capsule/CapsuleCard.kt` | the expanded card, including its landscape arrangement |
| `capsule/CapsuleLook.kt` | the look store: layout, motion, vibration and mirror settings, and the layout presets |
| `capsule/CapsuleMotion.kt` | the 59 named animations and the four timing styles |
| `capsule/CapsuleLandscape.kt` | where the window goes on its side, as pure maths |
| `capsule/CapsuleHaptics.kt` | the vibration settings, actually played |
| `capsule/CapsuleMirror.kt` | Quick Notch Mirror: the front camera, previewed and mirrored |
| `capsule/CapsuleBootReceiver.kt` | the capsule coming back after a reboot |
| `capsule/CapsuleMenu.kt` | the notch menu's contents: favourites, folders, and how they are written down |
| `capsule/CapsuleMenuStore.kt` | that list, in the capsule's own preferences |
| `capsule/CapsuleMenuPanel.kt` | the panel: the grid, the folders, the scratch note |
| `capsule/CapsuleMenuIcons.kt` | the menu's icons, read through `LauncherApps` |
| `capsule/QuickNotes.kt` | the scratch notes and their store |
| `capsule/CapsuleHalo.kt` | the charging ring: where it sits, and the ring itself |
| `ui/settings/CapsuleScreen.kt` | the settings page |
| `ui/settings/CapsuleLookSections.kt` | the four look sections on that page |

The rules that decide what the capsule does are pure objects with no Android in them
(`CapsuleGeometry`, `CapsuleGestures`, `CapsuleActivities`, `NotificationReading`, `CapsuleClock`),
which is why they are tested on the JVM in `CapsuleTest`.

## The look layer (serial 10)

Four rows of the parity matrix are one layer a person tunes after the capsule works: layout (H2),
animation (A10 and H3), vibration (H5) and the mirror (H6). They are a second store,
`CapsuleLookSettings`, kept apart from `CapsuleSettings` so the look and the wiring do not edit the
same lines, and read by the overlay and the settings page alike.

- **Layout.** Four built-in layouts (Notch, Island, Bare, Glass), corners that can follow the shape
  or override it, card width (300, 344 or 400 dp), density, background (surface, tinted,
  translucent, outline), opacity for the see-through grounds, the pill's own fill colour, the room
  inside the pill, the opening direction, the landscape mode, and named layouts a person saves and
  puts back in one tap. A saved layout is the same numbers the controls write, so it cannot drift
  from them.
- **The fill.** A ground says what kind of fill it is; the fill says what colour. Ten swatches and a
  hex field, with "Theme" meaning no fill at all, and the label's colour chosen from the fill's own
  luminance so a black pill does not get black text. The pill and the card read one function, so
  they cannot disagree about what the capsule is made of.
- **The opening direction.** Down by default. Up is a real arrangement rather than a flipped card:
  the overlay measures the card, publishes how far the window must rise, and the service subtracts
  that from the window's y. The room above the pill is published by the service on every placement,
  and where a card cannot fit above it the card opens down and the reason is logged, because a
  setting that silently does nothing is worse than one that says why it could not be honoured.
- **Animation.** 59 named animations in six families (fades, slides, scales, pops, wipes, drifts),
  each a distinct combination of fade, scale, slide and expand with its own numbers. One is chosen
  for opening, one for closing, and one for a new event taking over the card. Four timing styles
  (Material, Snappy, Gentle, Playful) and a speed control multiply the durations, and a still style
  or the phone's own reduced-motion setting drops everything to a fade. `CapsuleLookTest` proves the
  count and proves no two presets share a signature, which is what stops 59 names being one fade.
  The notch menu keeps its own sheet curve: it is a sheet, not the card, and the settings say so.
- **Vibration.** On or off, three strengths that change the amplitude (70, 140, 255) and the
  duration, and separate switches for a tap, an opening and an action. The rules are in the store
  so they can be tested without a device; `CapsuleHaptics` only talks to the vibrator.
- **Quick mirror.** The front camera, mirrored, opened from the card's own button or from a gesture,
  and closed by itself after 5 to 60 seconds so a camera is never left running. **The feature's
  meaning is inferred**: the vendor's 2.2.0 release note says only "Added Quick Notch Mirror", on
  the Play listing and on quarkstudios.si, and no page, review or developer post describes it. The
  plain reading of the name, a mirror at the notch, is what is built.

The composition is still one place. The card, the dialer, the notch menu and the mirror are four
surfaces of one capsule and only one is open at a time; the look layer changes what each looks like
and how it arrives, not which one is allowed to be open.

## Landscape (A8)

In portrait the capsule sits on the cutout: its top edge is the cutout's top edge, at the top
centre. On a phone on its side the same
cutout is on the left edge, halfway down, so the old build drew the pill where the camera was not
and clamped a 344 dp portrait card into a 2400 px wide screen. `CapsuleLandscape` answers three
questions as pure maths: which edge the cutout is on, where the pill goes (beside the camera, gap
8 dp, centred on it, never off the screen), and how much room the card has (up to 480 dp wide, at
most 72% of the screen's height). The service registers a display listener beside the foreground
poll, so a rotation places the window again instead of leaving it where portrait put it. The card
lays its content beside itself on a wide screen: the track on the left and its transport on the
right, a download's name and percentage on one line with the bar under both.

The cutout is read twice, on purpose: `cutoutRectPx` reads `boundingRectTop` because the charging
ring belongs on a cutout on the top edge, and `cutoutRect` reads the real rect because the window
has to know where the camera is when that edge is the side of the screen.

## Surviving a reboot (I3)

`CapsuleBootReceiver` starts the service again on `BOOT_COMPLETED` and `MY_PACKAGE_REPLACED`, but
only when the person left the capsule on and `SYSTEM_ALERT_WINDOW` is still held: a reboot that
turns a setting back on is worse than one that leaves it off. The notification access behind it is
rebound by the system on its own, which is why the old behaviour was the confusing kind of broken:
every grant looked right and the pill was simply gone.

## What it asks the person to grant

1. **Draw over other apps** (`SYSTEM_ALERT_WINDOW`) — the capsule is an overlay window.
2. **Notification access** — how it learns a download is running, a timer is counting, a call is
   ringing, and what the media session is playing. Also the only way an app may read media sessions
   it does not own.
3. **Modify system settings** (`WRITE_SETTINGS`) — only for the brightness gestures, asked for the
   first time one is used.
4. **Notifications** (`POST_NOTIFICATIONS`) — for the foreground-service notification.
5. **Camera** — only for the torch action, which turns the LED on and off.
6. **Usage access** — how the capsule knows which app is in front, so per-app rules and hiding the
   capsule in a chosen app work. Read-only, granted from Settings, polled every four seconds while
   the capsule is on screen.

An accessibility service is approved and not yet built. When it lands it is a seventh grant, and the
one that buys screenshot, back, recents, the notification shade and scroll to top.

Nothing is granted at install. Each is asked for where it is needed, and an action whose grant is
missing sends the person to the grant instead of failing silently.

## The notch menu, and the charging ring

Serial item 10's E rows, from Smart Action Notch: a menu of favourite apps that drops from the
notch, folders inside it, a scratch note, and a ring around the cutout while the phone charges.

- **The panel is drawn inside the capsule's own window, under the pill.** One window means the
  pill's position is untouched and the panel arrives attached to it. The cost, accepted: the
  window is only as big as the panel, so a tap outside it goes to whatever app is underneath
  instead of dismissing it. A tap on the pill closes the panel, and the panel has its own Done.
- **The menu is a mode.** While it is open the pill's tap closes it and the other gestures wait,
  so a swipe cannot run an action behind a panel.
- **Swipe down now opens the menu by default**, not brightness down. That is what both notch apps
  do with a downward swipe from the cutout, and brightness is still one entry in the action list.
  This changes a default; the setting itself is per gesture, so anyone who set it keeps it.
- **Favourites and folders are text, one row per entry, with every field URL-encoded.** A folder
  name with a tab, a newline, a comma or a semicolon survives a round trip, and a line the reader
  cannot parse is skipped rather than guessed at. Both rules are tested on the JVM.
- **An app is never in two places.** Adding an app to a folder takes it out of the top level and
  out of any other folder, and an app already in the menu is not added again.
- **Launching from the menu** starts the app's launcher intent from the service. Android 10 limits
  background activity starts, and holding draw-over-other-apps is one of the exemptions, which is
  why this works from an overlay and not from an ordinary background service.
- **The halo is a second window**, never touchable, square, centred on the cutout, with
  `layoutInDisplayCutoutMode = ALWAYS` so it is allowed over the cutout area. Its inner radius is
  the cutout's radius plus 2.5dp, so the ring is drawn around the camera hole and never over it. A
  device that reports no cutout gets no ring, and the ring is only drawn while charging.
- **Notes are kept on the device**, newest first, twenty of them, and editing one to nothing
  deletes it.

What is untested here, beyond the list below: the keyboard opening in the panel (the window only
takes focus while the note page is open), whether One UI lets an overlay window draw over the
cutout area at all, and whether the launch from the overlay is allowed on his phone.

## Android 16 and One UI (Samsung SM-M076B)

The capsule draws over other apps, over the status bar and over the lock screen, and Samsung's
build of Android is where that is most likely to behave differently from AOSP. What the code does
about it, and what is still unknown:

- **Foreground service type.** Android 14 and later refuse to start a special-use foreground
  service without a declared subtype. The manifest declares
  `android:foregroundServiceType="specialUse"` and a `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` string.
- **Drawing over the status bar.** The window is `TYPE_APPLICATION_OVERLAY` with
  `FLAG_LAYOUT_IN_SCREEN | FLAG_LAYOUT_NO_LIMITS`, so it is laid out against the whole display
  rather than inside the system bars. The pill's top is the bottom of the reported cutout plus the
  user's own nudge.
- **Drawing over the lock screen.** There is no public API that promises this. An overlay window is
  drawn over the keyguard on some OEM builds and not others, and One UI has its own rules. The code
  does not depend on it: if the window is hidden on the lock screen, the capsule is simply not
  there until the phone is unlocked. **Untested on his phone.**
- **The camera cutout is the floor.** The full cutout rect (left, top, right, bottom) is read from
  the DisplayManager on every layout and again on every configuration change, so a rotation cannot
  leave a stale rect behind. The capsule's top edge is the cutout's top edge, its centre is the
  cutout's centre, and its width and height are the larger of the shape's own size and the cutout's.
  At Position 0dp the two top edges are the same line, which is what "no gap, overlay them" means.
  A device that reports no cutout falls back to the status bar's height and the capsule's own size,
  and the Dynamic Island page prints the rect it read, in dp, so a screenshot says which case the
  phone is in. **Untested on his phone.**
- **Samsung killing the service.** One UI puts unused apps to sleep and can remove permissions from
  an app it thinks is unused. A foreground service survives that far better than a background one,
  but the person has to set uncomplace to **Unrestricted** battery usage (Settings → Battery →
  Background usage limits) for the capsule to survive a night. That is a step in the setup, not
  something the app can do for itself.
- **Notification access on Samsung** is under Settings → Notifications → Advanced settings →
  Special access → Notification access, not in the app's own permission list.

## What has not been checked

Nothing in this feature has run on a phone, and it has not been compiled. The agent that wrote it
could not build it: its sandbox has one CPU, and the Gradle configuration phase alone (AGP 9.5.3,
Kotlin 2.5, Compose) did not finish inside the 108-second ceiling it is allowed per command, so no
compile task ever started. The toolchain itself is fine - JDK 17, Android SDK platform 37.1,
build-tools 36.0.0 and the dependency graph (181 MB) all resolved - the sandbox is simply too slow
for a first build. The project's own CI compiles every branch, so a push is the cheapest way to
find out whether this compiles.

The order to check it in, once it builds:

1. Toggle the capsule on, grant draw-over and notification access, confirm the pill appears under
   the camera and that the camera is not covered.
2. Start a timer, play music, start a download, plug in the charger: one at a time, confirm the
   pill shows it and the card opens on tap.
3. Send a message from another phone and reply from the capsule.
4. Leave an app in front for ten minutes: does the capsule stay?
5. Lock and unlock: does the capsule come back?
6. Reboot: the capsule should come back by itself (row I3). If it does not, the boot
   receiver or the OEM's auto-start list is the thing to look at.
7. Turn the phone on its side with the landscape setting on "Beside the cutout": the pill should
   be beside the camera, not at the top of the screen, and the card should open wide with the
   track on the left and its transport on the right.
8. In the capsule's Animation section, play ten animations and pick a different entry and exit:
   the card should move differently each time, and the speed control should be felt.
9. Set vibration to Strong, then to Light: the difference should be felt, and each of the three
   switches should silence its own moment.
10. Turn the mirror on, grant the camera, open it from the card: the image should be mirrored, and
    the card should close it by itself after the time set.

Rows A8, A10, H2, H3, H5, H6 and I3 are written and self-checked but not compiled where they were
written, so the first thing CI answers is whether they build at all.

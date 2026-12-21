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
| `capsule/CapsuleUi.kt` | the pill and the card |
| `ui/settings/CapsuleScreen.kt` | the settings page |

The rules that decide what the capsule does are pure objects with no Android in them
(`CapsuleGeometry`, `CapsuleGestures`, `CapsuleActivities`, `NotificationReading`, `CapsuleClock`),
which is why they are tested on the JVM in `CapsuleTest`.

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
- **The camera cutout.** `display.cutout` is read on Android 10 and later; a device that reports no
  cutout gets top 0 and the pill sits at the top edge. A punch-hole reports a cutout, so the pill
  should clear the camera. **Untested on his phone.**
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
6. Reboot: the service does not restart itself yet (row I3).

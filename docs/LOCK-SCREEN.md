# The lock screen

Two things are true at once about an Android lock screen: it is the most useful place to put a
widget, and there is no API for putting one there. This document says what the app does instead,
what each route costs, and what has and has not been seen working on a phone.

## What is built

- A widget belongs to a **surface**. `WidgetStore` keeps `HOME` and `LOCK` slots side by side;
  a slot remembers its surface across a restart, and a slot written by an older build reads back
  as a home slot. Moving one is an action on the slot, not a copy.
- A **tab** sits at the edge of the lock screen. Tap it and the panel opens over the keyguard,
  still locked.
- The **panel** has pages: Widgets, Notifications, Controls, Notes, Calendar, Status. Which pages
  are on, and in what order, is the user's choice.
- The **Widgets page hosts any installed app's widget**, at the widget's own size, through the
  same `AppWidgetHost` mechanism the home screen uses. A widget placed there is bound by the
  system, so the id is the system's and the widget's app does not know or care that it is on a
  lock screen.

## The two routes over the keyguard

### 1. An accessibility overlay (`LockTabService`)

An `AccessibilityService` may add a window of type `TYPE_ACCESSIBILITY_OVERLAY`, and that window
is drawn above the keyguard. This is the only non-root way to put something of your own on top of
a locked screen that works on Android 10 and later.

What it needs:

- The user enables the service in Settings → Accessibility. There is no runtime permission for
  this and no way to ask for it programmatically; the app can only open the settings screen.
- The service declares `android:canRetrieveWindowContent="false"`. It is not allowed to read the
  screen, and it does not try: the only event it subscribes to is "a window came to the front",
  which it uses as a clock to re-check whether the phone is locked.
- Play policy: an accessibility service must have a single, stated purpose and must not be used
  to read other apps. Drawing a lock-screen surface is such a purpose, and this is the route
  Sillby itself is published on. The declaration is in `res/xml/lock_tab_service.xml`.

What it costs:

- An overlay window is not an activity. It cannot raise the keyboard reliably, it cannot host
  some widgets' interactive content, and a few device makers drop accessibility overlays on the
  keyguard (they are allowed to; the API is "best effort" there).
- The service can be killed by the system, and the tab goes with it. `LockTabService.running`
  reports the truth, and the settings page shows it rather than assuming.

### 2. A full-screen activity over the keyguard (`LockPanelActivity`)

An activity with `setShowWhenLocked(true)` and `setTurnScreenOn(true)` draws above the keyguard,
holds the input focus, can host an `AppWidgetHost` and can show the keyboard. It is a normal
window with normal Compose, which is why the panel itself is an activity and not an overlay.

What it needs:

- Nothing extra to *be* shown over the keyguard. What it cannot do is **start itself** there:
  Android 10 blocks background activity starts, and a service, a receiver or a scheduled job
  cannot raise an activity over the keyguard on its own.
- So something must start it. Two things do:
  - **The tab** (`LockTabService`), which is allowed to start an activity because the user just
    tapped the service's own visible window, and because an accessibility service is one of the
    components Android lets start activities anyway.
  - **A full-screen intent**, for anyone who wants the panel without the accessibility service.
    A notification with `setFullScreenIntent` is the one documented way a background app may
    raise an activity over the keyguard. On Android 14 and later `USE_FULL_SCREEN_INTENT` is a
    user-granted permission, and using it once per screen-on is hostile, so this app does not
    post one by itself; the manifest allows the activity to be started that way by whoever wants
    to wire it up.

What it costs:

- It covers the whole screen while it is up, including the system's own clock and notification
  shade. That is the point of a panel, but it is also why the panel has a visible Close, and why
  it finishes itself when `ACTION_USER_PRESENT` says the phone was unlocked underneath it.
- Unlocking from the panel is `KeyguardManager.requestDismissKeyguard`, which asks the system;
  the app never sees and cannot bypass the user's credential or biometrics.

## Permissions, and what each one buys

| Thing | Permission | Asked how | Without it |
| --- | --- | --- | --- |
| Tab over the lock screen | Accessibility service (`BIND_ACCESSIBILITY_SERVICE`) | Settings → Accessibility | No tab, and no panel on a locked phone |
| Notifications page | Notification access (`BIND_NOTIFICATION_LISTENER_SERVICE`) | Settings → Notification access | Page shows "Nothing to show"; dismissing and opening do nothing |
| Media controls | the same notification access | — | The music row says "Nothing playing" |
| Brightness control | `WRITE_SETTINGS` | Settings → Special access → Modify system settings | The slider is replaced by the button that opens that screen |
| Do not disturb | notification policy access | Settings → Do not disturb access | The row offers to open that screen instead of toggling |
| Flashlight | none | — | Row is disabled when no rear camera reports a flash |
| Camera | none (an intent to the camera app) | — | Nothing to open |
| Everything else | none | — | — |

No internet permission is requested. That is deliberate: it is the one claim about this app that
the phone itself can check, and it is what makes "the history stays here" true rather than a
promise.

## What was verified, and what was not

Verified in this environment:

- The widget store round-trips a lock slot through a restart, and a store written before the lock
  screen existed reads back as home slots. Covered by `WidgetStoreTest`.
- Whether the app builds: see the build status at the end of this file, which says what was run.

Verified on an emulator (Android 16, API 36, x86_64), in the veil job's lock pass, runs 53010512024
at commit cda05d7 and 53012746676 at commit e74fd82:

- **The tab draws over the keyguard.** With the accessibility service on
  (`Enabled services:{{app.uncomplace/app.uncomplace.flow.FlowAccessibilityService}}`) and the phone
  locked (`isKeyguardShowing=true`, `mDreamingLockscreen=true`), the window dump shows
  `Window #2 Window{2cfc4a4 u0 uncomplace lock tab}` with `appop=CREATE_ACCESSIBILITY_OVERLAY` and
  `ty=ACCESSIBILITY_OVERLAY`, 48x96, parked at `gr=END CENTER`. It is a window of this app, over a
  locked screen, which is the one thing the accessibility route exists to do.
- **The panel opens from the tab on a locked phone.** The tab's frame was
  `frame=[272,272][320,368]`, its middle was tapped at (296,320), and the window in front became
  `mCurrentFocus=Window{8ee521f u0 app.uncomplace/app.uncomplace.lock.LockPanelActivity}` with
  `isKeyguardShowing=true` still true afterwards. So an activity of this app was raised over the
  keyguard by a tap on the tab, which is the route Android is supposed to refuse to everything else.
  The frame taken at that moment shows the panel over the lock screen: its clock line, "Nothing to
  show" on the notifications page, and the Notifications / Widgets / Controls tabs at the bottom.
- **The screen after unlocking is not black:** mean luminance 172.3 with the PIN typed on the
  lock screen.

Still not verified, because no phone was available:

- Whether a given maker draws that overlay on its own keyguard. The API is best effort there, and
  Samsung is the maker that matters here.
- **That a hosted widget draws on the panel.** Attempted on 1 Jan and not yet proven. The panel's
  own Add button is the only route that puts a widget on the lock surface (there is no home-side
  "to lock" action), and driving it from the harness has failed three ways so far, each recorded
  here rather than glossed: the pass first looked for a "WIDGETS" tab on a panel whose tabs are
  drawn in title case, then, once it looked for "Widgets", the dump taken immediately after that tap
  was the lock screen again, so the panel closed on the tap and no Add button was ever reached. The
  code path is the one the home picker uses, and the home picker has been driven successfully; what
  is missing is the automation, not the implementation.
- That a hosted widget draws and receives touches on the panel.
- That the panel activity opens from the tab on the maker's own lock screen, where the overlay may
  not be drawn at all.
- That notification access, brightness and do-not-disturb grants behave as described on each
  Android version from 8 to 16.

None of the above is claimed to work on the phone. The code paths are written and they are the
documented routes; whether a given phone allows them is a question only that phone can answer.

## Known gaps

- **Replying from the panel** is not implemented. It needs the keyboard over the keyguard, which
  an overlay cannot do, and a `RemoteInput` reply from an activity over the keyguard is not
  something this app can verify without a device. The card offers open and dismiss.
- **Grouping by person** is stored and shown as a setting but the panel still groups by app: the
  sender is read from a notification's messaging style, which not every app sets, so grouping by
  person would silently fall back to app for most of them. Doing it honestly needs the sender
  read from the notification's own person extras, which is the next step.
- **Picture and avatar previews** are counted, not drawn: `hasPicture` says a notification
  carries a picture, and the media hide rule acts on that. Drawing it means holding bitmaps from
  another app's notification in this process, which needs its own pass.
- **The full-screen-intent route** is allowed by the manifest and not wired to a notification.

## Build status

Run and recorded by the agent that wrote this, so the next person knows what was actually
checked rather than what was intended:

- `:app:compileDebugKotlin` **passes** on this branch, against the repository's own Gradle 9.9.4,
  AGP 9.5.3, Kotlin 2.5.0 and compileSdk 37.1, with JDK 17. The manifest merge
  (`processDebugManifestForPackage`) and resource compile (`processDebugResources`) pass with it,
  which is what validates the two new service declarations, the accessibility XML and the new
  strings.
- `:app:testDebugUnitTest` **passes**: 63 tests, 0 failures. That includes the three new
  `WidgetStoreTest` cases (a lock slot and a home slot stay apart across a restart, a slot
  written before the lock screen reads back as home, a slot can move between surfaces).
- One existing test needed a change and it is worth knowing why: `SettingsEntryTest` asserted
  that "Grid columns" was on screen after the settings mark was pressed. Adding the lock screen
  section above the layout section pushed that row below the fold, and a lazy list does not
  compose what is off screen, so the assertion was really asserting the page's length. It now
  asserts the page's first section heading and its back affordance, which is what "the mark opens
  settings" means.

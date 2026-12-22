# The one handed mode: the action catalog

83 actions, in six groups. Every one is either done with a public Android API, sent to the single
grant it needs, or reported as impossible on this phone. Nothing in this list is a stub that
reports success.

This file is the list, not the code. The list lives in `data/OneHanded.kt` (the `OneHandedAction`
enum) and the order the picker offers it in lives in `onehanded/OneHandedActions.kt`
(`OneHandedCatalog.groups`). A test, `OneHandedActionCatalogTest`, holds the two to the same set,
so an action added to one and forgotten in the other fails the build.

There are pictures too, because a list is not a ring: `OneHandedActionShotsTest` renders
`docs/screenshots/onehanded-picker.png` (the picker, with a group heading and the grant a row
needs), `onehanded-picker-rows.png` (the same rows without the dialog window) and
`onehanded-ring-actions.png` (a ring carrying eight slices, one mark from every group). Glyphs
are drawn at about 39 px in the ring, which is small enough that the shape has to carry the
meaning: that is why the cog has six teeth and the switch has a thinner outline than the rest.

Nothing here changes a stored key, a resource id, a test tag or a rule id. `pie.hintShown`,
`pieSetup`, `pieRecent`, the rule id `pie`, the `pie_action_*` resource ids and the `pie`,
`pie_handle` and `pie_ring` test tags are all deliberately unchanged, so a saved setup survives
the update. Only code names say OneHanded.

## What changed against Sensu's count

Sensu publishes "over 70 actions". Before this work the ring had 13. It now has 83: the original
13, and 70 that are new.

| Group | Count | What is in it |
| --- | --- | --- |
| System | 19 | back, home, recents, notifications, quick settings, power menu, lock screen, screenshot, scroll down, scroll up, page down, page up, scroll to the bottom, scroll to the top, screen timeout, clear notifications, lock to portrait, lock to landscape, rotate with the phone |
| This app | 3 | split screen, app info, notification settings, each acting on the app in front |
| Media | 6 | play or pause, next track, previous track, stop playing, forward, rewind |
| Toggles | 20 | flashlight, auto-rotate, Do Not Disturb, Wi-Fi, adaptive brightness, ring, vibrate, silent, volume up, volume down, brighter, dimmer, volume panel, Wi-Fi and mobile data, NFC, cast, Bluetooth, location, airplane mode, hotspot |
| Apps | 15 | camera, phone, alarms, timers, voice assistant, search the web, calculator, calendar, contacts, email, photos, maps, Play Store, messages, music |
| Settings | 20 | settings, battery, battery saver, display, Night Light, sound, apps, notifications, network, storage, accessibility, language, keyboard, privacy, security, accounts, date and time, about phone, developer options, default home app |

Two sliders are new as well: flashlight strength and song position. The ring now offers six
sliders, four of which were already there.

## How each one runs

- **System** goes through the app's one accessibility service, `flow/FlowAccessibilityService`,
  by way of `OneHandedRuntime.runFlow`, which is the same call the drawer's rules make. Scrolling
  and rotation are `FlowAction`s of the types the runner already has. All six scrolling actions
  are swipes up or down the middle of the screen through the accessibility gesture API, not
  "page down by name": the service is declared without `canRetrieveWindowContent`, so it cannot
  read what is on the screen to find a list. Scroll down and up are one flick, page down and up
  are one longer, slower swipe, and scroll to the top and to the bottom are six flicks dispatched
  as a single gesture, because a service that cannot see the screen cannot know when a list ends.
  `flow/FlowScroll.kt` holds the distances and the timing as data, `FlowRunner.scroll` turns them
  into a gesture, and `ScrollPlanTest` holds them inside what `dispatchGesture` accepts (ten
  strokes, one minute). Rotation is `Settings.System`, which needs modify-system-settings.

  Screen timeout steps `SCREEN_OFF_TIMEOUT`, a system setting rather than a secure one, along a
  short ladder (15 seconds, 30, a minute, 2, 5, 10, 30) and says the new value in a toast.
  Clear notifications cancels every notification through the app's own listener, `RuleService`:
  the listener is the only door Android gives an app to another app's notifications and the app
  already holds it for the rules and the capsule, so the action costs no new grant. Ongoing
  notifications are left alone by the platform, which is correct.
- **Media** goes through the capsule's one action set, `capsule/CapsuleActions`, with the session
  found by `OneHandedMedia`. Stop, forward and rewind were added to that set rather than
  reimplemented, so a play from the ring and a play from the capsule are the same call.
- **Toggles** are real system reads and writes: `Settings.System` for rotation, adaptive
  brightness and brightness; `AudioManager` for volume and the ringer; `Settings.Panel` for the
  panels Android publishes, with the settings page as the fallback below Android 10. Android
  publishes no hotspot panel, so the hotspot slice opens the internet panel, the closest thing to
  a hotspot control the platform exposes. Notifications opens the all-apps notification page,
  because `ACTION_NOTIFICATION_SETTINGS` is not public API.
- **Apps** are found by the categories Android reserves for them (`CATEGORY_APP_CALENDAR` and the
  rest), so nothing here names a package. A phone with no app for a category says so.
- **Settings pages** are documented `Settings.ACTION_*` intents.
- **This app** is the app the ring is drawn over, and none of the three carries a target: which
  app it means is worked out when the slice is pressed, from the same usage-access answer the
  current-app slice shows (`OneHandedLive.foreground`), so one slice works over every app. Split
  screen is `GLOBAL_ACTION_TOGGLE_SPLIT_SCREEN` through the accessibility service, the same thing
  a long press on Recents does. App info and notification settings are the two settings pages
  that take a package, `ACTION_APPLICATION_DETAILS_SETTINGS` and `ACTION_APP_NOTIFICATION_SETTINGS`.
  On the home screen the answer is "no app in front", because the launcher is what is in front,
  and the slice says so instead of acting on itself or on whatever was open before.

## What is deliberately absent

**Shizuku.** Night Light as a toggle, grayscale, animation speed and show taps all need secure
settings, which means Shizuku or adb. The user ruled Shizuku out as a privilege path, so none of
them is offered here even though Sensu sells them. The parity audit keeps those rows open by that
decision, not by oversight. Night Light is reachable as a settings page, which is the honest
version of it for a launcher.

**Force stop.** It needs Shizuku or a path through the accessibility service into the system
Settings app. Not offered.

**Force stop for the app in front**, for the reason above. **Uninstall for the app in front** is not
offered either: Android's uninstall intent is a confirmation dialog for a package name, and a
slice that can delete an app is not something a ring should carry without the person having picked
the app first. App info and notification settings for the app in front are offered, in their own
group, because they open a page and change nothing.

**Anything that reads the screen.** The service is declared without `canRetrieveWindowContent`, so
no action can look at what is on the display, tap a named button, or read a list's end. Every
action in this catalog works from public APIs, gestures and settings, which is why the two
"scroll to the end" actions are a fixed run of flicks rather than a loop that stops when the list
stops.

## The grants

The picker shows, under each row, what the action will ask for:

| Grant | Actions |
| --- | --- |
| None | the toggles, the app launches, the settings pages |
| The accessibility service | the seventeen system actions that press, swipe or open a system window |
| Modify system settings | rotation, adaptive brightness, brighter, dimmer, screen timeout |
| Do Not Disturb access | Do Not Disturb, ring, vibrate, silent |
| Notification access | the six media actions, clear notifications, and the song position slider |
| Usage access | app info and notification settings for the app in front, because that is how the app knows which app is in front without reading the screen |

An action without its grant opens the page that grants it and says why, rather than doing nothing.

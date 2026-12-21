# Screen filter and veil

Two apps are being matched here, feature for feature: **Screen & Notifications Dimmer**
(`com.github.ericytsang.screenfilter.app.android`, by Eric Ying Chao Tsang) and **ScreenVeil**
(`com.screenveil.app`, by Abu Hasan Al Mobarak). This file is the feature list of each, what was
built, and what could not be built on a stock Android phone.

## Screen & Notifications Dimmer — what the app does

From its Play listing (updated 9 July 2025) and its own site and FAQ
(`ericytsang.github.io/app.android.screenfilter`):

| Feature | Free or paid | Notes from the listing |
| --- | --- | --- |
| Dim the screen | Free | The core function. |
| Dim the notification shade as well | Free | Described as what "sets us apart from the rest". It is done with an accessibility service. |
| Adjustable opacity / intensity / transparency | Free | Adjustable from the app **and from the notification drawer**. |
| Colour control | Free | "Adjust the screen filter tint color to anything that suits your preference." |
| Scheduler | Free | Fixed times. |
| Sun scheduler | Free | Sunrise and sunset "in your location". |
| Shake to disable | Free | For getting back to full brightness in a hurry. |
| Notification toggle | Free | Ongoing notification. |
| Quick settings tile | Free | One tap from the shade. |
| Accessibility service | — | The mechanism the app uses to dim, including the shade. |
| Ads | Free tier | The listing is marked "Contains ads". |
| In-app purchase | Paid tier | The listing is marked "In-app purchases". |

**On the paid tier:** the store listing carries an in-app purchase, but neither the listing, the
app's site, its FAQ nor its subreddit (`r/etsangapps`) names any feature that the purchase
unlocks. What is publicly documented is a free, ad-supported app with one purchase available.
Nothing in this repository is paywalled, so there is nothing to mirror there; if a pro feature
list surfaces later, it can be checked against this file.

## ScreenVeil — what the app does

From its Play listing (updated 11 October 2026) and `applass.com/apps/screenveil`:

| Feature | Free or paid | Notes from the listing |
| --- | --- | --- |
| True black overlay | Free | Meant for AMOLED/OLED, where a black pixel is a pixel that is off. |
| Dim mode | Free | "A low glow instead of full black." |
| Sleep timer | Free | "Blacks the screen out on its own after the time you set." |
| Floating button | Free | Draggable, parks anywhere on screen, one tap goes dark. |
| Quick settings tile | Free | One swipe, one tap. |
| Pocket mode | Free | Goes black when the phone goes into a pocket. |
| Biometric unlock | Free | Only a fingerprint brings the screen back. |
| Clock and date on the black screen | Free | So the phone still works as a clock. |
| Touch blocking | Free | The black screen eats touches until it is unlocked on purpose. |
| Account, sign-up, tutorial | None | "No account, no setup wizard, no tutorial." |
| Permissions | One | Display over other apps, and nothing else. |
| Paid tier | None found | The listing and the app's site describe a free app with no in-app purchase. |

## What is built here

Everything below is in `app/src/main/java/app/uncomplace/filter/`, with the page in
`ui/settings/FilterScreen.kt`.

| Feature | Where | Permission it needs |
| --- | --- | --- |
| Screen dimming, 0–90 % | `FilterService` + `FilterOverlayView` | Draw over other apps |
| Colour temperature, 1900–6500 K | `ColorTemperature` (blackbody approximation) | Draw over other apps |
| Red light mode | `ColorTemperature` (pure red, no temperature reaches it) | Draw over other apps |
| Brightness below the system minimum | the dim layer: it darkens whatever the backlight is doing | Draw over other apps |
| Real system brightness control | `FilterPermissions.writeSystemBrightness` | Write settings |
| Dim adjustment from the notification | notification actions, ±5 % | Notifications |
| Quick settings tile | `FilterTileService` | none (the tile is the system's) |
| Clock schedules, per-day | `ScheduleEngine` | none |
| Sun schedules (sunrise/sunset ± minutes) | `SolarTimes` + `ScheduleEngine` | Location (coarse) |
| Per-app rules: lift or force | `AppRuleEngine` + `FilterService.currentForegroundPackage` | Usage access |
| Shake to switch off | `SensorWatch` (accelerometer) | none |
| Black veil, dim veil | `VeilController` | Draw over other apps |
| Clock and date on the veil | `VeilController` | Draw over other apps |
| Touch blocking while the veil is up | the veil window is focusable and consumes touches | Draw over other apps |
| Deliberate unlock | `VeilUnlockActivity` + the device lock | Draw over other apps |
| Floating button, draggable | `VeilController.showBubble` | Draw over other apps |
| Pocket mode | `SensorWatch` (proximity) | none |
| Sleep timer | `VeilController.startSleepTimer` | Draw over other apps |
| Restore after a reboot | `FilterBootReceiver` | none |

## What is not replicated, and why

- **Dimming the notification shade.** Screen Dimmer's headline feature is done with an
  accessibility service. An app overlay — including this one — is drawn under the notification
  shade and the status bar, so the shade stays at full brightness. Reaching it needs an
  accessibility service with a different Play-policy story, and that is not in this build.
  The status bar and the shade are therefore the one part of the screen this filter leaves alone.
- **The accessibility service itself.** This build uses the overlay route for everything, so it
  asks for "draw over other apps" and never for accessibility.
- **Biometric unlock specifically.** The veil is lifted by the device credential prompt
  (`KeyguardManager.createConfirmDeviceCredentialIntent`), which on a phone with a fingerprint
  enrolled also accepts the fingerprint. On a phone with no lock set at all there is nothing to
  ask for, and the veil lifts on one tap; that limit is written into the veil's own note.
- **Ads and a paid tier.** There are none, by the project's own rule.

## Honest notes on behaviour

- A window over another app can only add light, so a warm filter is an amber wash laid over the
  picture, not a subtraction of blue. At 6500 K the tint layer has zero alpha and the screen is
  dimmed without being coloured.
- The per-app rules poll `UsageStatsManager` every two seconds. Android has no callback for
  "which app is in front", so a rule can trail a foreground change by up to two seconds.
- The sun schedule uses the phone's last known position. With no fix and no location permission
  there are no sun times, the sun schedule does nothing, and the settings page says so.
- Nothing in this feature has been run on a phone yet.

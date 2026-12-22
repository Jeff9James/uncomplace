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

**On the paid tier (checked 22 December 2026):** the purchase is **ad removal**, at $0.99
(about ₹60). Buyers say so themselves in the reviews ("I paid the $1 to remove the ads", "bought
the pro version for only 99 cents"), and a 2026 review adds "it has all the features already
unlocked (no need to pay)". No feature sits behind it, so there is nothing to mirror: this
repository has no ads and nothing to remove. One 2026 review quotes $2.00, so the price is
regional or being tested; it does not change the answer. An earlier version of this file said
nothing named the purchase's contents, which was wrong.

## ScreenVeil — what the app does

From its Play listing (updated 11 October 2026), `applass.com/apps/screenveil`, and its 1.2.0
changelog (16 December 2026, which added swipe up to unlock):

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
| Paid tier | Exists, contents unconfirmed | The store now carries purchases ($2.99 US, £2.69 GB, ₹170–340 in India, so at least two items). Nothing published says what they unlock: not the listing in the US or India, not applass.com, not the docs or legal pages, not the 1.2.0 changelog, and not one of the 34 public reviews. The app has no ads, so it is either a support purchase or a paid set added in 1.2.x with no documentation. Settling it needs an install of 1.2.2 and a look at its paywall. |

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
| Any tint colour, by hex | `FilterConfig.customTint` + `TintHex` | Draw over other apps |
| Dim to full black, escape intact | `FilterConfig.MAX_DIM` is 100; shake, the notification and the tile stay above the overlay | Draw over other apps |
| Swipe up to lift the veil | `VeilController` (the root intercepts the swipe) | Draw over other apps |
| Floating button snaps to the edge and remembers where it was left | `BubbleSnap` + `BubbleStore` | Draw over other apps |
| Clock on the veil on tap for five seconds | `VeilConfig.clock` (`ALWAYS`, `TAP`, `OFF`) | Draw over other apps |
| Dim in 1 % steps from the notification | `FilterConfig.DIM_STEP`, plus a progress bar on the notification | Notifications |
| Home-screen widget | `FilterWidgetProvider` + `res/layout/filter_widget.xml` | none (it asks the service to do the work) |
| App shortcuts, which the Edge panel lists | `res/xml/shortcuts.xml` + `FilterShortcutActivity` | none |
| Dim the shade, status bar, keyboard and nav bar | `ShadeDim` + `ShadeDimOverlay`, painted by `FlowAccessibilityService` | Accessibility service (Flow's, already granted for the edge handle) |

## What is not replicated, and why

- **Nothing is left out of Screen Dimmer's list any more.** Dimming the shade used to be here:
  an ordinary overlay is drawn under the shade, so the shade stayed bright. It is now built, on
  the accessibility service this app already runs for Flow, because an accessibility overlay is
  the one window drawn above the shade. The switch is off by default: with it on, the filter
  depends on that accessibility grant, and the settings row says so and stays disabled until the
  grant exists.
- **Play policy.** The accessibility service is declared `isAccessibilityTool="true"` and reads no
  screen content; it draws, it does not inspect. A sideloaded build can enable it on Android 13+.
  Nothing here needs Shizuku.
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
- Nothing in this feature has been run on a phone yet. This file's parity rows were written on
  22 December 2026 for 0.9.28 and have not been through the emulator smoke.

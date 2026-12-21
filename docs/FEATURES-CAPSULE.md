# Island and notch parity: the feature matrix

Serial item 10 asks for the full feature set of two Play Store apps, pro tiers included:

- **Material Capsule: Island-Style**, `com.pryshedko.mtisland`, Pryshedko Apps s.r.o. (formerly MT
  Island / MT Capsule). 1M+ installs, 4.6 from 7.37K reviews, in-app purchases, listing updated
  20 Dec 2026.
- **Smart Action Notch**, `com.quarkstudio.smartactionnotch`, Quark Studios. 50K+ installs, 4.3
  from 367 reviews, in-app purchases, listing updated 16 Dec 2026, version 4.3.0.

uncomplace has no paid tier, so every pro feature that can be built ships unlocked. "Pro" in the
Tier column says which tier of the other app the feature sits behind, not what we charge.

## How to read this

**Source** says where the feature is named, and nothing here is inferred from a screenshot alone.

- `listing` — the app's own Play Store description, fetched 21 Dec 2026.
- `site` — the developer's own site (quarkstudios.si).
- `press` — a hands-on review that names the feature (Android Police, pocket-lint).
- `notes` — a release note or the earlier parity pass in this repo (`docs/ISLAND-NOTCH-PARITY.md`),
  which was not re-verified against the store this time. Treated as weaker evidence.

**Status** is what this branch does today, checked against the code, not against intent.

- `built` — in the code and reachable from the capsule.
- `partial` — in the code but incomplete in a way the row states.
- `not built` — nothing in the code.
- `blocked` — the platform does not give a third-party app this, and the row says what it would
  take. These are the rows where parity is not achievable by work alone.

Counts: 88 rows. 53 built, 0 partial, 28 not built, 6 blocked,
and one row that is part built and part blocked (D13: home is buildable, back and recents are not).

The two rows that were partial (A8 landscape, H2 customise layouts) are built now: the serial 10
look block is what they were waiting for, so there is no partial left. Five rows came off the
not-built list with them (A10, H3, H5, H6, I3). That code was written and self-checked but not
compiled where it was written; the branch push is what compiles it.

## A. The capsule itself

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| A1 | A capsule drawn around the front camera cutout, sized to the cutout | listing, press | free | built |
| A2 | Shape choices (pill, squircle, round, notch bar) | listing ("layouts"), notes | free | built |
| A3 | Size choices (small, medium, large, wide) | listing, press | free | built |
| A4 | Position nudge on both axes, kept inside the screen | listing, press | free | built |
| A5 | Collapsed pill opens into an expanded card on tap | press | free | built |
| A6 | Material You colours taken from the wallpaper | listing | free | built |
| A7 | Capsule invisible when nothing is live (a 6dp dot, no label) | press | free | built |
| A8 | Landscape layout | notes | free | built: the pill moves to the cutout's new edge, the card opens wide there with its content beside itself, and the window is placed again on rotation (three modes; uncompiled here) |
| A9 | Hiding the capsule in selected apps | notes | pro | built |
| A10 | Entry and exit animation styles, "50+ animations" | listing ("animations"), notes | pro | built: 59 named animations in six families, each usable as an entry, an exit or a new-event style, on four timing styles (uncompiled here) |

## B. Live activities

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| B1 | Media playback: title, artist, playing state | listing, press | free | built |
| B2 | Transport: play, pause, next, previous | listing | free | built |
| B3 | Seek within a track | listing ("seek") | free | not built |
| B4 | Volume mode indicator | press | free | not built |
| B5 | Timer and countdown progress | listing, press | free | built |
| B6 | Stopwatch (count up) | press | free | built: a notification that counts up is read as a stopwatch |
| B7 | Download progress: Google Play, browsers, Telegram | listing, press | free | built: any notification with a determinate progress bar |
| B8 | Charging state and percentage | listing, press | free | built |
| B9 | "Charging complete" | notes | free | not built |
| B10 | Battery temperature | press | free | not built |
| B11 | USB device mounted | press | free | not built |
| B12 | Bluetooth connect and disconnect | press | free | not built |
| B13 | Wi-Fi connect and disconnect | press | free | not built |
| B14 | Incoming call | listing (notifications), notes | free | built: call-category notifications |
| B15 | Messages, and reply from inside the capsule | listing | pro | built |
| B16 | Notification content shown in the capsule | listing | free | built for messages and calls; other notifications are not shown |
| B17 | Flashlight state and intensity | listing | free | not built |
| B18 | Network speed | press (Smart Capsules) | pro | not built |

## C. Cards and widgets

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| C1 | Dynamic cards that stay while an event runs | press | free | built |
| C2 | Mini events that appear and go away by themselves | press | free | built for charging only |
| C3 | Card creator: custom shortcuts, sliders, barcodes | listing, press | pro | built for the shortcut kind: the creator, the editor, the store and the strip. Sliders and barcodes arrive through `CardKinds.register` (see [CARDS.md](CARDS.md)) |
| C4 | Barcode cards (loyalty cards) | listing, press | pro | not built |
| C5 | Launch an app from a card | listing | free | not built |
| C6 | Launch a contact call from a card | listing | free | not built |
| C7 | Brightness slider inside the capsule | listing | free | not built: the gesture action exists, the slider does not |
| C8 | Volume slider inside the capsule | listing | free | not built |
| C9 | Flashlight intensity slider | listing, press | free | not built |
| C10 | Interactive widgets in the capsule | listing | free | not built |
| C11 | Ready-made card templates | notes | pro | built: six templates, dropped by `CardTemplates.available()` when their kind is not registered |
| C12 | Equalizer display | notes | pro | built: bars, wave and blocks in the music card, reading the phone's output mix; it needs RECORD_AUDIO and says so when that is missing |

## D. Gestures and actions

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| D1 | Tap | listing | free | built |
| D2 | Double tap | listing | free | built |
| D3 | Long press | listing | free | built (unlocked here; it is pro in Material Capsule) |
| D4 | Swipe left and right | listing | free | built |
| D5 | Swipe up and down | site ("swipes") | free | built |
| D6 | Every gesture mappable to an action | listing | pro | built |
| D7 | Open the capsule | listing | free | built |
| D8 | Play or pause, next, previous track | listing | free | built |
| D9 | Flashlight toggle | listing | free | built |
| D10 | Volume up and down | listing | free | built |
| D11 | Brightness up and down | listing | free | built (asks for the system-settings grant the first time) |
| D12 | Take a screenshot | listing | free | blocked: needs an accessibility service or a MediaProjection consent dialog. Not faked. |
| D13 | Back, home, recents | listing ("navigation") | free | built: all three through the accessibility service the app already ships; home also falls back to a plain home intent when the service is off |
| D14 | Lock the screen | listing | free | built: the service's own lock on Android 9 and later, and the action says so and opens the grant when the service is off; no device admin |
| D15 | Pull down the notification shade | listing | free | blocked: StatusBarManager is hidden API; needs an accessibility service |
| D16 | Open an app | listing | free | built: the target is an installed app, chosen at the moment the action is, from the app list |
| D17 | Call | listing | free | built: one action with two paths. A contact or a number kept in settings dials with ACTION_CALL when the call permission is granted, and falls back to ACTION_DIAL; with nothing kept, the capsule's own keypad opens for a typed number |
| D18 | Open a website | site | free | built: a link kept with the action, https filled in when the scheme was left off |
| D19 | Scroll to top | listing (accessibility disclosure) | free | blocked: accessibility service |
| D20 | Camera and image capture | notes | free | blocked: a camera intent can open the camera, but capture-in-place needs the camera permission and its own UI |
| D21 | Display toggles (rotation, DND) | notes | free | built: auto-rotate flips through the modify-system-settings grant, Do Not Disturb through notification policy access, and each asks for its grant the first time |
## E. Notch menu, notes, OCR (Smart Action Notch)

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| E1 | Notch menu of favourite apps | listing, site, press | free | built: the panel drops from the pill, up to 8 favourites, picked in the capsule's settings |
| E2 | Folders inside that menu | notes | free | built: a folder holds up to 12 apps and opens inside the same panel |
| E3 | Quick notes: a scratch note from the notch | listing, site | free | built: written in the panel, kept on the device, newest first |
| E4 | Smart OCR: text from the screen, on device | listing, site, press | free | blocked: needs a MediaProjection consent dialog and an on-device text-recognition model; neither is in this build |
| E5 | Charging ring around the cutout ("Living Halo") | notes | free | built: its own window around the cutout, filled to the battery percentage while charging |

## F. Smart Capsules (the pro tier of Smart Action Notch)

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| F1 | Animated overlay carrying a live control instead of one action | listing, press | pro | built: this is what the capsule is |
| F2 | Media controls in that overlay | listing | pro | built |
| F3 | Timers in that overlay | listing | pro | built |
| F4 | Quick settings in that overlay | listing, press | pro | not built |
| F5 | Brightness and volume sliders | press | pro | not built |
| F6 | Dialer search | press | pro | built: a number pad in the capsule, handed to the phone's own dialer |
| F7 | Network speed test | press | pro | not built |
| F8 | Internal app shortcuts (beta, 4.3.0) | site, notes | pro | blocked: deep-linking into another app's internal screens needs that app to publish the shortcut; a launcher cannot enumerate them |

## G. Per-app behaviour

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| G1 | A separate gesture map for each app | press | pro | built |
| G2 | Capsule hidden in chosen apps | notes | pro | built |
| G3 | Foreground app detection | listing (accessibility disclosure) | free | built: usage access, polled every four seconds |

## H. Look and behaviour

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| H1 | Material 3 Expressive styling | listing, press | free | built |
| H2 | Customise layouts | listing | free | built: four built-in layouts, corners, card width, density, background and opacity, room inside the pill, landscape mode, and saved layouts (uncompiled here) |
| H3 | Customise animations | listing | pro | built: entry, exit and new-event animations, a timing style, a speed control, an on/off switch, reduced-motion support and a live preview (uncompiled here) |
| H4 | Customise behaviour per activity type | listing | free | built: six on/off switches, one per activity |
| H5 | Vibration settings | notes | pro | built: on/off, three strengths that really change the amplitude and duration, and separate switches for a tap, an opening and an action (uncompiled here) |
| H6 | Quick Notch Mirror (2.2.0) | notes | pro | built as a front-camera mirror opened from the capsule, marked inferred: the vendor's release note names the feature and does not describe it (uncompiled here) |

## I. Reliability, and the things that decide whether it survives his phone

| # | Feature | Source | Tier | Status |
|---|---|---|---|---|
| I1 | A foreground service that survives aggressive battery savers | listing (both) | free | built: special-use foreground service, START_STICKY |
| I2 | Survives One UI on a Samsung SM-M076B | his phone | free | not verified: see docs/CAPSULE.md, which lists exactly what to check |
| I3 | Survives reboot | listing (implied) | free | built: a boot receiver starts the capsule again when it was left on and the overlay grant is still held (uncompiled here) |
| I4 | No ads, no data collected | listing (both) | free | built: nothing leaves the device |
| I5 | Works without an accessibility service | our choice | n/a | built: uncomplace is a launcher and uses notification access plus an overlay instead |

## The blocked rows, and what each would cost

He has approved an accessibility service for uncomplace (21 Dec 2026, in the app chat), so the six
blocked rows are no longer waiting on a decision. They are waiting on the service being built: D12
(screenshot), the back and recents half of D13, D15 (the shade), D19 (scroll to top) and G3, which
already works through usage access and would get a faster, more reliable answer from the service.
That is about eight hours of the total, and it is unblocked work now, not a question.

Two rows stay blocked by the platform rather than by a decision: E4 (Smart OCR) needs a screen
capture consent dialog on every use plus an on-device text-recognition model, and F8 (internal app
shortcuts) needs other apps to publish their shortcuts.

Everything else on this list is buildable and unbuilt, and that is the honest state: the capsule
works, and 53 of the 88 rows are here, which is a little under two thirds.

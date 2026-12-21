# Island and notch parity: what the two apps ship

Two apps own this space on Android. Both are paid at the top tier, both are closed source, so the
lists below come from what they publish: the Play Store listings, the developer's own site, their
release notes, and hands-on write-ups that name the features. Where a source is a review rather
than the developer, it is marked. Nothing here is inferred from the screenshots alone.

- **Material Capsule: Island-Style** (formerly MT Island / MT Capsule / Material Capsule: Dyn.
  Island), `com.pryshedko.mtisland`, Pryshedko Apps s.r.o. 1M+ installs, 4.6 from 7.37K reviews,
  in-app purchases. Last updated 20 Dec 2026.
- **Smart Action Notch**, `com.quarkstudio.smartactionnotch`, Quark Studios. 50K+ installs, 4.3
  from 367 reviews, in-app purchases. Version 2.2.0, 16 Dec 2026 listing update.

## Material Capsule

### Free

- A capsule drawn around the front camera cutout, Material 3 Expressive, sized and positioned by
  the user so it is invisible when idle (pocket-lint, androidpolice).
- **Mini Capsule events**: short-lived status that appears in the cutout and goes away by itself.
  Charging, Bluetooth connect/disconnect, Wi-Fi connect/disconnect, USB mount, battery temperature
  (pocket-lint).
- **Dynamic Cards**: cards that stay while an event is running. Music playback, volume mode, timer
  progress, Google Play download progress (pocket-lint, androidpolice).
- Media controls: play, pause, skip, seek, without opening the player.
- Charging animation, standard notifications in the capsule.
- Capsule size and position controls (androidpolice: "the free version doesn't have any ads, but
  it does limit you to only a couple of dynamic software elements at any given time"; "only lets
  you activate two options per feature").
- Tap and double tap gestures.
- Material You colours from the wallpaper.
- No ads.

### Pro (one-time purchase, about $3.30 lifetime; a $0.99/month subscription also exists)

- Every live activity unlocked, not two per feature.
- Long press, and the full gesture set: tap, double tap, long press, swipe left, swipe right, each
  mappable to an action.
- **Cards**: a card creator that maps custom shortcuts, sliders and barcodes to the capsule
  (pocket-lint).
- Notification replies from inside the capsule, without opening the app.
- Over 50 capsule animations and animation styles, entry animations, and "new event" styles.
- Mini capsule customisation (shape, size, opening direction, background colour).
- Readiness features in the recent release notes: ready-made templates for dynamic cards,
  equalizer display options, vibration settings, hiding the capsule in selected apps, landscape
  optimisation.

### Events the app names

Charging (start, and "charging complete"), music, timer, volume, flashlight brightness, Google Play
and Telegram and browser downloads, USB mount, Bluetooth, Wi-Fi, battery temperature, calls and
messages (through the notification card), and system notifications generally.

## Smart Action Notch

### Free

- 40+ actions mapped to four gestures on the camera notch: tap, double tap, long press, swipe
  (left and right).
- System actions: screenshot, flashlight, back, home, recents, lock screen, pull down the
  notification shade, brightness, volume, media controls, open an app, call a contact, open a
  website.
- **Notch Menu**: a menu of favourite apps, with folders (developer post).
- **Quick Notes**: a scratch note from the notch.
- **Smart OCR Scanner**: offline text extraction from the screen (the developer says all of it
  runs on the device).
- Charging ring around the camera ("Living Halo", with a toggle for the charging process ring).
- Scrolling actions, camera and image capture, display toggles, sound and media (reviewer list).
- OEM survival work: a foreground service that survives Xiaomi/HyperOS, Samsung, Vivo battery
  managers (developer).
- No data collected, no ads. Accessibility service used to detect the foreground app and to run
  system actions.

### Pro (one-time purchase, covers every device on the same Google account)

- **Smart Capsules**: the animated overlay that replaces a single gesture action with a live
  control: media playback, timers, stopwatch, quick settings, brightness and volume sliders,
  dialer search, network speed test.
- **App-specific gestures**: a separate gesture map for each app, so the notch behaves differently
  depending on what is in front (reviewer: "the entire list of shortcuts and gestures specific to
  any app").
- Internal app shortcuts (in beta at the current listing).
- Quick Notch Mirror (2.2.0 release note).

### Actions both apps share

Screenshot, flashlight, media transport, brightness, volume, notifications, lock screen,
navigation, app launch, contact call, website.

## What uncomplace ships, and where it differs

uncomplace has no paid tier (README: "Free, no ads, no paid tier"), so every feature on the two
pro lists that can be built ships unlocked here. `docs/CAPSULE.md` records what is built, what is
stubbed and what the platform will not let a third-party app do at all.

The one structural difference: both of these apps need the Accessibility Service to see what is in
front and to run actions like back, home and screenshot. uncomplace is itself a launcher, so the
capsule lives in a foreground service with an overlay window and notification access, and the
actions it runs are the ones an app can run without accessibility. The parity document lists each
accessibility-only action and says so.

## Sources

- Play Store, Material Capsule: <https://play.google.com/store/apps/details?id=com.pryshedko.mtisland>
- Play Store, Smart Action Notch: <https://play.google.com/store/apps/details?id=com.quarkstudio.smartactionnotch>
- Quark Studios, Smart Action Notch: <https://quarkstudios.si/apps/smart-action-notch/>
- Android Police, Material Capsule hands-on: <https://www.androidpolice.com/utility-app-on-phone-outshines-googles-built-in-tools/>
- Android Police, Smart Action Notch hands-on: <https://www.androidpolice.com/phone-camera-cutout-into-a-shortcut-hub-now-i-use-it-constantly/>
- Pocket-lint, Material Capsule: <https://www.pocket-lint.com/i-gave-my-google-pixel-a-dynamic-island/>
- BGR, five Dynamic Island apps: <https://www.bgr.com/2316305/apps-replicate-apple-dynamic-island-on-android/>
- Developer post, Smart Capsules: <https://www.reddit.com/r/SmartActionNotchApp/comments/1uyfdjw/introducing_smart_capsules/>

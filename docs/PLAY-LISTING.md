# Play submission kit

Everything Play asks for, written from what the app actually does. Keep this current as versions
ship: the version line at the bottom is the one the AAB in the release is built from.

Package: `app.uncomplace`. Licence: Apache 2.0. Price: free, no ads, no paid tier, no account.

## Store listing

**App name (30 characters max)**
`uncomplace`

**Short description (80 characters max)**
`A free, open launcher: themes in JSON, a lock panel, a capsule, one-handed ring.`

**Full description (4000 characters max)**

```
uncomplace is a launcher, free and open source, with no ads, no paid tier and no account.

THEMES ARE JSON
A theme is one JSON object: the icon pack, the grid, the colours, the type, the texture. Copy the
schema out of the app, hand it to any model, paste the object back. The app shows you what it
found, draws it as a home screen, and applies it when you say so. Undo puts the last one back.
Twelve themes ship with it.

A LOCK PANEL
A slim tab at the edge of the lock screen opens a panel without unlocking: your notifications,
controls, notes, a calendar and your phone's status. Read and reply to a notification, pin one to
the top, keep it so "clear all" leaves it, hide the sender, the text, the avatar or the picture
for any app. A notification the phone marks private or secret shows nothing until you unlock.

A CAPSULE
The camera cutout becomes a capsule: what is playing, what is downloading, timers, charging, and
your notifications with a reply field. Tap, double tap, hold and swipe do different things, and
what each one does is yours to set.

ONE-HANDED MODE
A ring at the edge of the screen, opened with your thumb: 83 actions, rings inside rings, sliders
that bend round the arc, apps with their own icons, and a hold on any slice for a second action.
It stays out of the way on the lock screen, in landscape, and in the apps you choose.

A SCREEN FILTER
Dim the screen and the notification shade, tint it to any colour or temperature, schedule it at set
times or with the sun, and lift it with your fingerprint. A separate veil blacks the screen out
completely while the sound carries on.

ONE HANDED, ONE PLACE
Widgets on the home screen and on the lock screen, stacked like a deck. A hidden widget comes back
when you hold an empty space.

WHAT IT ASKS FOR, AND WHY
- Accessibility service: to draw the ring, the capsule and the filter's shade dimming, and to run
  back, home, recents and the other system actions. It does not read your screen's contents.
- Notification access: for the lock panel, the capsule and the notification rules.
- Usage access: so the capsule knows which app is in front and can hide itself in the ones you
  choose.
- Draw over other apps: for the filter and the ring.
- Modify system settings: for brightness, rotation and screen timeout from the ring.
Nothing leaves your phone. There is no analytics, no crash reporting service and no server.

NO PAID TIER
Every feature is in the free build. The source is public: github.com/Jeff9James/uncomplace
```

**Category:** Personalisation. **Tags:** launcher, customisation, themes.

**Contact email:** (his developer account email)
**Privacy policy URL:** https://raw.githubusercontent.com/Jeff9James/uncomplace/main/docs/PRIVACY.md
(published from docs/PRIVACY.md on the public repo's main branch; fetched and checked on 25 Dec 2026,
HTTP 200, returns the policy text).

## Data safety answers

- Does your app collect or share any of the required user data types? **No.**
- Is all of the user data collected by your app encrypted in transit? **Not applicable: no data is
  collected or transmitted.**
- Do you provide a way for users to request that their data is deleted? **Not applicable: no data
  leaves the device.** Notification history, notes, calendar entries and settings live in the app's
  own storage and are deleted by clearing the app's data or uninstalling it. The lock panel's
  history has a Forget action in the app.
- Data types: none collected, none shared. No location, no personal info, no financial info, no
  messages, no photos, no files, no contacts, no app activity, no device identifiers.
- The one permission that reads other apps' content is notification access, and it is used on the
  device only.
- Location, motion and photos, from 0.9.68: a JSON app the person pasted can ask for the last known
  position, the accelerometer, the step count, or a photo through the system picker. Every one of
  them is granted per app, inside the launcher, and every reading stays on the phone; nothing is
  collected and nothing is transmitted by the app itself. A JSON document that fetches a URL does
  so directly from the phone with a plain GET, and no value it reads is sent anywhere by us.

## Privacy policy text

```
uncomplace privacy policy

uncomplace is a launcher for Android. It has no server, no account and no analytics.

What the app reads, and where it stays
- Your installed apps, so it can draw them.
- Your notifications, if you grant notification access: the panel, the capsule and the rules read
  them to show them and to run the rules you wrote.
- Which app is in front, if you grant usage access: so the capsule can hide itself in the apps you
  choose.
- Your wallpaper, if you ask for a wallpaper colour.
- Any picture you pick, for the theme artwork or for an accent colour. It is read into memory and
  never uploaded.

All of it stays on your phone, in the app's own storage. Nothing is sent anywhere, because the app
has no server to send it to. There is no advertising, no tracking and no crash reporting service.

What you can delete
- Notification history: Forget, in the app, or clearing the app's data.
- Notes, calendar entries and settings: clearing the app's data, or uninstalling.
- The theme artwork: Clear on the Appearance page.

Permissions, and why each is asked for
- Accessibility service: drawing the one-handed ring, the capsule and the filter over the shade,
  and running system actions such as back, home and recents. The service is declared without the
  ability to read window contents.
- Notification access: the lock panel, the capsule and the notification rules.
- Usage access: the app in front, for the capsule's per-app hiding and for ring actions that act on
  the app in front.
- Display over other apps: the filter, the veil and the ring.
- Modify system settings: brightness, rotation and screen timeout from the ring.
- Post notifications: the app's own status notifications.
- Precise and approximate location, and activity recognition: only if a JSON app the person pasted
  asks for them, granted per app. Without that grant the app's location and step bindings draw
  empty rather than a value.
- Microphone: the capsule's music visualiser reads the phone's own audio output so the bars move.
  Nothing is recorded, saved or sent; without the grant the card draws flat bars.
- Camera: the torch, and nothing else. No picture is taken by the app; the only images it sees are
  the ones the person picks in the system photo picker.
- Contacts: only the contact the person picks in the system picker, for the capsule's call action.
- Bluetooth connection state, Wi-Fi state: so a rule can say which network or device the phone is
  on, by name. The names are read and shown, never sent.

Contact: (his developer email)
```

## Assets

In `docs/play/`, taken from the renders of the build named at the bottom of this file, not from
mockups:

**The eight screenshots to upload, in this order** — `docs/play/screenshots-1080x1920/`, each
1080x1920 (9:16, ratio 1.78) so it is inside Play's limit of 2:1 between the long and short side.
The raw renders in `docs/screenshots/` are 720x1600 and 720x1800, which is 2.22:1 and 2.5:1: Play
refuses those, so they are presented on a 9:16 canvas with the frame drawn around them. The app's own
pixels are untouched inside the frame; the canvas, the bezel and the shadow are presentation only.

1. `01-home-default.png` - the home screen in the default theme.
2. `02-home-tui-retro.png` - the same screen in the TUI retro theme: one app, whole looks.
3. `03-home-instrument.png` - the instrument theme, which is the panel look.
4. `04-one-handed-ring.png` - the one-handed ring open.
5. `05-notification-rules.png` - the notification rules.
6. `06-screen-filter.png` - the screen filter on.
7. `07-themes-as-json.png` - a themeset pasted as JSON, before it is applied.
8. `08-widgets.png` - widgets on the home screen.

- `feature-graphic.png`: 1024x500, the mark, the name and one line, no transparency.
- `icon-512.png`: 512x512, the launcher's own mark.

- `lock-panel-list.png`: the lock panel's notification list, drawn by the panel's own card with
  synthetic notifications, five cards plus the withheld "Unlock to see it" row.
- `capsule-music.png`: the capsule over the home screen, the timer card with its tabs, slider and
  Close.

All fourteen frames come from the app's own components through the screenshot tests, so a frame
cannot drift from what the app draws. The release AAB is the `uncomplace-release.aab` asset of the
release page.

## The accessibility service: declaration, disclosure and the video

This is the part of the submission that can end a developer account if it is got wrong, so it is
written down here rather than remembered.

**What the app declares.** `app/src/main/res/xml/flow_accessibility.xml` sets
`android:isAccessibilityTool="false"`. It was `true`, which was wrong: Google's policy names
launchers among the categories that are explicitly **not** accessibility tools, alongside antivirus,
automation tools, assistants, monitoring apps, cleaners and password managers. Declaring `true` puts
an app outside the prominent-disclosure and consent requirement, and a wrong declaration of that flag
is treated as a policy violation that can terminate the account, not merely fail the review. It stays
`false` in every variant.

**The prominent disclosure, in the app.** `ui/AccessibilityDisclosureScreen.kt` is a screen, not a
dialog, and it is the first thing a fresh install shows: it appears in normal use of the launcher,
before the service is used, and it is not bundled with any other data disclosure. It states why the
API is needed, exactly what the service can see, what it does with it, and that nothing leaves the
phone. It has an affirmative action ("I agree - turn Flow on") and a real decline path ("Not now"):
a refusal is remembered, leaves the service off, and leaves the launcher working, because the grid,
search, settings and themes do not use the service. The disclosure is reachable again on request from
Settings, Flow, so a person can read it whenever they want. Proof renders:
`docs/screenshots/proof-disclosure-dark.png` and `proof-disclosure-paper.png`.

**The Permission Declaration Form must be filed and approved before submission.** It is not a step
that can be skipped or done after review starts: the submission is blocked until the form is
approved.

In the form, Flow is to be described as **deterministic rule-based automation following a static
human-defined script**: a person writes the steps, the app runs those steps, and nothing is inferred
or decided at runtime. No autonomous planning and no agent-like behaviour may be described anywhere,
and none may be implemented, because the policy prohibits this API powering autonomous
decision-making.

**Google asks for a short video of the disclosure flow.** Record, in this order: the app opened; the
route to the disclosure; the full disclosure scrolled slowly enough to read; consenting and then
granting the service; declining, and the disclosure being triggered again; and one feature using the
service. Keep it one continuous take with no cuts around the disclosure text.

## The app record, and what must match

- **Package name:** `app.uncomplace`. It is final: Play locks the package name once an app record
  exists, so this is the one that ships. It is not Twent's and cannot collide with it.
- **App name:** uncomplace.
- **Build:** the AAB on the release page, versionCode 277 at 0.9.251. Every release raises it by one,
  so the console's "version code already used" check is satisfied by using the newest AAB.
- **Target API level:** `targetSdk = 36`, `minSdk = 26`. Play requires new apps and updates to target
  Android 16 (API level 36) from 31 August 2026, so 36 meets the current cycle with no change.
  (Source: Play Console Help, "Target API level requirements for Google Play apps".)
- **Content rating answers** (IARC questionnaire): no violence, no sexuality, no language, no
  controlled substances, no gambling, no user-generated content or social features, no ads, no
  in-app purchases, no data sharing. Expect "Everyone" / PEGI 3. Nothing in the app needs a higher
  band.
- **Data safety:** the app's only outbound traffic is two things, and both need declaring.
  (a) The capsule's network-speed readout downloads a test payload from `speed.cloudflare.com`; it
  sends nothing about the user. (b) The JSON `post` verb sends whatever the user's own JSON app
  tells it to, to the URL the user typed, after a first-use confirm that shows that URL. Declare
  "app activity, user-provided content" as transmitted, not stored by us and not shared with third
  parties by us, encrypted in transit when the destination is https. Nothing else leaves the phone:
  contacts, calendar, messages, location, camera and audio are read and acted on locally only.
- **Declarations the console will ask for, because of what the app does:** accessibility service use
  (the capsule, the ring and the filter draw through it), display over other apps, usage access,
  notification access, and the recording permission. Each needs the disclosure text the console
  asks for; the policy at the URL above covers all of them in plain words.

### The two restricted permissions are gone, and both capabilities stayed

- **SEND_SMS.** Removed from the manifest in 0.9.76. The `sms` verb now opens the user's own
  messaging app with the number and the text already in it, behind the same confirm, which says it
  opens their messaging app. Nothing is sent by uncomplace.
- **CALL_PHONE.** Removed in 0.9.76. The capsule's call action opens the dialler with the number in
  it. The green button is the person's tap.

Neither permission is declared by the 0.9.76 manifest, which is read back out of the shipped APK
before every release is reported.

## What the console checks against this build (0.9.252)

Read from the manifest and the build file of the tagged commit, not from memory:

- **Permissions the review team treats as restricted, and their state here:** no `SEND_SMS`, no
  `CALL_PHONE`, no `MANAGE_EXTERNAL_STORAGE`, no `QUERY_ALL_PACKAGES`, no `READ_SMS`. The launcher
  sees other apps through a `<queries>` block limited to `MAIN`/`LAUNCHER` activities, which is the
  narrow form Play allows for launchers.
- **Accessibility service:** declared with `android:isAccessibilityTool="false"`, so the prominent
  disclosure and the declaration form are both required, and both are prepared (see below).
- **Foreground service:** `FOREGROUND_SERVICE_SPECIAL_USE` is declared. The console asks for the
  special-use declaration text; it is the filter, the capsule and the one-handed ring staying alive
  while the phone is in another app, with the type declared per service in the manifest.
- **Notification access** (`BIND_NOTIFICATION_LISTENER_SERVICE`): allowed, and the console asks what
  it is for - the lock panel, the capsule and the notification rules.
- **Microphone** (`RECORD_AUDIO`): the capsule's music visualiser reads the phone's own output mix.
  It is requested on the capsule's settings page, never at install, and the card draws flat bars
  without it. This is the permission most likely to draw a reviewer question; the answer is that it
  reads the device's own audio output for a visualiser and nothing is recorded, stored or sent.
- **Camera** (`CAMERA`): the torch. `CameraManager.setTorchMode` does not need this permission on
  Android 6 and later, so declaring it invites a question the app does not have to answer. It is
  listed here as a candidate to drop in the next release rather than changed at submission time.
- **Contacts** (`READ_CONTACTS`): only the contact the person picks in the system picker, for the
  capsule's call action.
- **Location and activity recognition:** only if a JSON app the person pasted asks for them, granted
  per app, read on the phone and never sent.
- **Target API level:** `targetSdk = 36`, `minSdk = 26`, which meets the current requirement.
- **Data safety:** no data collected, no data shared. The two outbound paths are the capsule's speed
  test (a payload from `speed.cloudflare.com`, nothing about the user in it) and a JSON app's own
  `post`, which sends what the person wrote to the URL the person typed.

## The one-time steps only he can do

1. Create the Play Console developer account (one-time fee, ID check, his name and address).
2. Create the app in the console: name `uncomplace`, default language, "App", free.
3. Upload the first AAB to Internal testing, not Production, and add himself as a tester.
4. Fill the listing from this file, paste the privacy policy, and publish the policy at a URL he
   controls (a GitHub Pages page in the repo works).
5. Complete the Data safety form with the answers above, and the content rating questionnaire.
6. After the internal test installs and works on his phone, promote to Production.

Everything else - the copy, the answers, the screenshots, the graphic, the AAB - comes from here.

## What the release page carries

- `app-release.apk` and `uncomplace-release.aab` from the same gradle run, so the same code.

### The Play bundle is not the AAB on the release page

The AAB on the release page is built and signed by CI with the committed test key, like the APK,
so a sideloaded install keeps updating over itself. That key is public, so that bundle must never be
uploaded to Play.

The artifact Play takes is made at upload time, from the same CI build:

```
UPLOAD_KEYSTORE=/path/to/upload-keystore.jks \
UPLOAD_STORE_PASSWORD=... UPLOAD_KEY_ALIAS=uncomplace-upload \
  scripts/play-aab.sh app-release.aab play/uncomplace-0.9.251.aab
```

It strips the CI signature, signs the bundle with the private upload key, verifies it, and prints
the certificate. The upload key is not in this repository; its password is in the vault under
"uncomplace upload keystore", and the keystore itself is kept with the agent's private files.

**The upload key's certificate**, to check the first Play upload against:
subject `CN=uncomplace upload, O=uncomplace, C=IN`, SHA-256
`E2:D4:7D:C4:D3:8E:ED:23:72:F9:F8:81:44:48:E8:BF:B1:69:7D:B5:71:F1:11:4F:4C:DE:15:C2:D7:6B:B2:6F`,
RSA 4096, valid to 18 May 2054.

### Two keys, and which one signs what

- **The test key** is committed at `keystore/uncomplace-test.jks` with its password in
  `app/build.gradle.kts`, subject `CN = uncomplace test key`, SHA-256
  `27:9B:94:27:E8:0A:CB:05:57:DE:EE:88:C8:EA:B7:C8:36:0C:83:22:C1:DE:6C:9C:16:D1:E2:B2:D9:8C:B4:C6`.
  It is public on purpose: it is what a local debug build and a sideloaded APK carry, so an upgrade
  installs over the last one without an uninstall. Anything it signs can be re-signed by anyone, so
  it must never reach the Play upload.
- **The upload key** is private. It is not in this repository, it is not in CI, and there is no
  repository secret for it: `scripts/play-aab.sh` uses it, locally, to sign the Play bundle.
- With Play App Signing, which is the default for a new app, the console expects the upload key for
  the first upload and re-signs what users install with Google's own app signing key. The upload key
  can be reset from the console if it is ever lost.
- The AAB's own manifest carries versionName `0.9.251`; `app/build.gradle.kts` at tag `v0.9.251` sets
  versionCode 276. The integer is not readable out of the protobuf manifest by hand, so the console's
  own upload check is the final word on it.

## Version in this kit

Built from 0.9.252, versionCode 278. Update this line with every release.

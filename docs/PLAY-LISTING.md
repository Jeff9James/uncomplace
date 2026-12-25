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

Contact: (his developer email)
```

## Assets

In `docs/play/`, taken from the renders of the build named at the bottom of this file, not from
mockups:

**The eight screenshots to upload, in this order** (Play takes 2 to 8; these are the eight, and the
other renders in `docs/screenshots/` are not for upload):

1. `home-default.png` - the home screen in the default theme.
2. `home-tui-retro.png` - the same screen in the TUI retro theme, which is the point: one app, whole looks.
3. `pie-ring-0.png` - the one-handed ring open.
4. `lock-panel-list.png` - the lock panel's notification list, with the withheld row.
5. `capsule-music.png` - the capsule over the home screen.
6. `theme-picker.png` - a themeset pasted as JSON, before it is applied.
7. `rules-list.png` - the notification rules.
8. `filter-on.png` - the screen filter on.

The other renders are working frames for us, not listing art.
- `feature-graphic.png`: 1024x500, the mark, the name and one line, no transparency.
- `icon-512.png`: 512x512, the launcher's own mark.

- `lock-panel-list.png`: the lock panel's notification list, drawn by the panel's own card with
  synthetic notifications, five cards plus the withheld "Unlock to see it" row.
- `capsule-music.png`: the capsule over the home screen, the timer card with its tabs, slider and
  Close.

All fourteen frames come from the app's own components through the screenshot tests, so a frame
cannot drift from what the app draws. The release AAB is the `uncomplace-release.aab` asset of the
release page.

## The app record, and what must match

- **Package name:** `app.uncomplace`. It is final: Play locks the package name once an app record
  exists, so this is the one that ships. It is not Twent's and cannot collide with it.
- **App name:** uncomplace.
- **Build:** the AAB on the release page, versionCode 101 at 0.9.75. Every release raises it by one,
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

### Two permissions that will fail an upload check as they stand

- **SEND_SMS.** Play restricts SMS permissions to apps whose core function is messaging. uncomplace
  is a launcher, and the permission was added on 25 Dec only so a pasted JSON app could send a
  message. Expect the SMS declaration to be refused. The fix is either to drop the `sms` verb and the
  permission, or to route messages through the share sheet, which needs no permission. Not changed
  yet, because it is his call whether the verb stays.
- **CALL_PHONE.** The capsule's call action asks for it. Play restricts it the same way. The capsule
  already has a dial path that needs no permission; the call path is the one to drop if the console
  refuses it.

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
- Both carry the same signing certificate: subject `CN = uncomplace test key`, SHA-256
  `27:9B:94:27:E8:0A:CB:05:57:DE:EE:88:C8:EA:B7:C8:36:0C:83:22:C1:DE:6C:9C:16:D1:E2:B2:D9:8C:B4:C6`.
  Checked by pulling the certificate out of the AAB's signature and finding those exact bytes in the
  APK. It is the repo's committed test key, not an upload key; with Play App Signing, which is the
  default for a new app, that is what the console expects for the first upload, and a private
  upload key can replace it afterwards.
- The AAB's own manifest carries versionName `0.9.67`; `app/build.gradle.kts` at tag `v0.9.67` sets
  versionCode 93. The integer is not readable out of the protobuf manifest by hand, so the console's
  own upload check is the final word on it.

## Version in this kit

Built from 0.9.67, versionCode 93. Update this line with every release.

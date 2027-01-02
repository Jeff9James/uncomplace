# uncomplace privacy policy

uncomplace is a launcher for Android. It has no server, no account and no analytics.

## What the app reads, and where it stays

- Your installed apps, so it can draw them.
- Your notifications, if you grant notification access: the lock panel, the capsule and the rules
  read them to show them and to run the rules you wrote.
- Which app is in front, if you grant usage access: so the capsule can hide itself in the apps you
  choose.
- Your wallpaper, if you ask for a wallpaper colour.
- Any picture you pick, for the theme artwork or for an accent colour. It is read into memory and
  never uploaded.

All of it stays on your phone, in the app's own storage. Nothing is sent anywhere, because the app
has no server to send it to. There is no advertising, no tracking and no crash reporting service.

## What you can delete

- Notification history: Forget, in the app, or clearing the app's data.
- Notes, calendar entries and settings: clearing the app's data, or uninstalling.
- The theme artwork: Clear on the Appearance page.

## JSON apps you paste in

uncomplace can run a small app written as JSON. A pasted app can ask for a set of capabilities, and
each one is granted per app, in the launcher, by you:

- Open apps, open links, change the launcher's own settings and theme, keep its own data, post a
  notification, vibrate, switch the flashlight, set the brightness, copy text.
- From 0.9.68: show the phone's last known position (location permission), show the accelerometer
  and the step count (activity recognition permission), and open the system photo picker to show a
  picture you choose.
- From 0.9.75: show a live camera preview that exists only while a strip on the app's page says it
  does, follow the phone's location only while the same strip is showing, read the text of a file you
  pick, ask for the phone's own unlock, control what is playing, and clear every notification the
  launcher can see. Nothing any of them started outlives the page it was started from.
- From 0.9.74: record from the microphone, listen once for what you say, and schedule a reminder
  that fires after the app is closed. Recording and listening show a strip at the top of the app's
  page while they are live, with a Stop beside it, and each needs the app's grant and a confirmation.
- From 0.9.73: send a body to one https address, read the clipboard, clear the notifications the
  launcher can see, and send a message to a number. Each one needs the app's own grant and a
  confirmation that names the address or the number before it runs for the first time.
- From 0.9.70: take a photo. The launcher hands off to the phone's own camera app and shows what
  came back; it never holds the camera open itself.
- A JSON document can read a web address with a plain GET over https and show a value from the
  answer. It cannot post, send headers, or use cookies, and nothing it reads is sent anywhere by us.

A pasted app never gets a capability you did not grant, and the launcher says which permission is
missing instead of silently doing nothing.

## Permissions, and why each is asked for

- Accessibility service: drawing the one-handed ring, the capsule and the filter over the shade,
  and running system actions such as back, home and recents. The service is declared without the
  ability to read window contents.
- Notification access: the lock panel, the capsule and the notification rules.
- Usage access: the app in front, for the capsule's per-app hiding and for ring actions that act on
  the app in front.
- Display over other apps: the filter, the veil and the ring.
- Modify system settings: brightness, rotation and screen timeout from the ring.
- Post notifications: the app's own status notifications.
- Microphone: the capsule's music visualiser reads the phone's own audio output so its bars move.
  Nothing is recorded, kept or sent, and without the grant the card draws flat bars.
- Camera: the torch. The app never holds the camera open by itself; a picture is only taken by the
  phone's own camera app, which the launcher hands off to and shows the result of.
- Contacts: only the contact you pick in the system picker, for the capsule's call action.
- Bluetooth and Wi-Fi state: so a rule can name the network or the device the phone is on. The names
  are read and shown on the phone, never sent.

## Contact

Open an issue at https://github.com/Jeff9James/uncomplace/issues.

Last updated: 2 January 2027.

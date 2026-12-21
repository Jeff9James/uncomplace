# Mini events

Short-lived status that appears in the capsule and goes away by itself. Six of them: the volume
mode, "charging complete", the battery's temperature, a USB device, Bluetooth, and Wi-Fi.

The rules live in `app/src/main/java/app/uncomplace/mini/`. The matrix rows this fills are B4 and
B9 to B13 in `docs/FEATURES-CAPSULE.md`.

## What fires each one

Every row below is driven by a broadcast or a callback the phone actually sends. Nothing here
polls, and nothing here runs on a timer: a notice that guessed would be a notice that lied.

| Row | What fires it | Where it comes from | Notice |
|---|---|---|---|
| B4 Volume mode indicator | `RINGER_MODE_CHANGED_ACTION`, and `android.media.VOLUME_CHANGED_ACTION` for the media stream | `VolumeSource` | Silent / Vibrate / Sound, or "Media volume" with a bar |
| B9 "Charging complete" | `ACTION_BATTERY_CHANGED`, status `FULL` or 100% while plugged in | `BatterySource` | "Charging complete", "Battery at 100%" |
| B10 Battery temperature | `ACTION_BATTERY_CHANGED`, `EXTRA_TEMPERATURE` | `BatterySource` | "Battery warm" at 40 °C or above, "Battery cooled" at 38 °C or below |
| B11 USB device mounted | `ACTION_USB_DEVICE_ATTACHED` / `ACTION_USB_DEVICE_DETACHED` | `UsbSource` | "USB connected", with the device's product name |
| B12 Bluetooth connect and disconnect | `ACTION_ACL_CONNECTED` / `ACTION_ACL_DISCONNECTED` | `BluetoothSource` | "Bluetooth connected", with the device's name |
| B13 Wi-Fi connect and disconnect | `ConnectivityManager.NetworkCallback` on the Wi-Fi transport | `WifiSource` | "Wi-Fi connected", with the network's name |

Three of these were written around what Android will not do, and the alternatives are worse:

- **`ACTION_UMS_CONNECTED` is not used for USB.** It has not been sent since Android 4. A modern
  phone attaches a USB stick as a device, and `ACTION_USB_DEVICE_ATTACHED` is the broadcast that
  actually arrives. `ACTION_MEDIA_MOUNTED` is also not used: it cannot tell a USB stick from an SD
  card, and it lands a second after the attach, so it would be either wrong or a duplicate.
- **The Wi-Fi state broadcast is not used.** `NETWORK_STATE_CHANGED_ACTION` reports scanning,
  authenticating and address acquisition separately, which would fire a notice at each step. A
  network callback reports the one thing a person cares about.
- **The volume level broadcast has no public constant.** `android.media.VOLUME_CHANGED_ACTION` is
  sent by the system and its two extras are documented only in the source, so the action and the
  extras are written out in `VolumeSource` with a comment saying where they come from.

## The rules, and why they are shaped that way

- **Charging complete is announced once per charge.** The flag resets when the cable comes out, so
  the next charge ends with its own notice, and a phone held at 100% does not repeat itself. A
  device that stops at 100% without ever reporting `FULL` (many do) still counts, which is why the
  100% fallback exists.
- **The temperature has two thresholds.** 40 °C says warm, 38 °C says cooled. One threshold would
  make a phone sitting at 40.0 announce itself every time the reading moved a tenth of a degree.
  A battery that stays warm says so again, but no more often than every ten minutes.
- **Connections are debounced.** A Bluetooth headset re-pairs by itself, a Wi-Fi network
  re-associates after a roam, and a USB stick is attached a moment before its storage mounts. Two
  state changes inside three seconds are one event, and the last state wins.
- **Every source seeds from the state the phone is in now.** A phone that boots at 100% or that
  starts warm does not announce itself the moment the app starts; only a change is news.

## What is tested, and what is not

**Tested.** `MiniEventRulesTest` is 14 JVM tests over the rules: which fact fires, which one does
not, the debounce, the repeat window, and the clamping. No Robolectric and no context, because a
rule that needs the phone to answer is a rule that cannot be tested.

**Compiled.** The Android half was type-checked against the Android 34 framework and
androidx.core, and the Compose half against Compose 1.14 with the Compose compiler plugin. No
compiler errors.

**Not verified: none of it has run on a phone.** Specifically unverified, and worth checking in
this order:

1. The volume notice on the first press of a volume key, and whether the ringer-mode change and
   the level change arrive as two notices when a person holds the key (they should be one mode
   notice and a level bar; if they fight, the debounce is the dial).
2. "Charging complete" on a device that reports `FULL` late or never. The 100% fallback covers the
   second case; the first shows as a notice that arrives a minute after the battery hits 100.
3. Bluetooth with a headset and with a car kit, and with a watch that only ever opens a BLE link.
   `ACTION_ACL_CONNECTED` is the classic link, so a BLE-only peripheral will not announce itself.
   That is a limit of the broadcast, not a bug to fix with a scan.
4. Wi-Fi on a mesh network that roams between access points: the callback may report a loss and a
   gain, and the three-second debounce is what decides whether that is one notice or two.
5. The battery temperature on a phone that is charging and warm, since `ACTION_BATTERY_CHANGED`
   arrives on its own schedule and the reading can lag the heat.

## Wiring, and why it is not in this branch

The events have no service of their own: the capsule already runs a foreground service, and a
second permanent notification for six short notices would be a worse phone. A host starts them
with one call and stops them with another:

```kotlin
MiniEventRuntime.start(applicationContext)   // idempotent
MiniEventRuntime.stop()
```

Two changes belong to the integrator, because they are shared files:

1. `AndroidManifest.xml`: two permissions, which only make the notices better, never work at all
   differently without them.

   ```xml
   <uses-permission android:name="android.permission.ACCESS_WIFI_STATE" />
   <uses-permission android:name="android.permission.BLUETOOTH_CONNECT" />
   ```

   Without `ACCESS_WIFI_STATE` the Wi-Fi notice still fires and says "Wi-Fi connected" with no
   network name. Without `BLUETOOTH_CONNECT` (Android 12 and later) the Bluetooth notice still
   fires and says "A Bluetooth device". The name needs the grant, which the app does not ask for
   yet; the notices are written to read correctly either way.

2. One line where the host starts: in `UncomplaceApp.onCreate` after `super.onCreate()`, or in
   `CapsuleService.onCreate` once the capsule is on main. The capsule is the right long-term host,
   because it is the component that is already running whenever these notices are worth showing.

## Drawing it

`MiniEventNotice(event)` is the card, drawn on the same surface role, corner, elevation and shadow
as the capsule's own expanded card, so it reads as part of the capsule. `MiniEventHost()` follows
whatever was posted last and takes it away when its time is up, with the fade and slide from
`Motion`.

`docs/screenshots/mini-events.png` is the six of them rendered by the code the phone runs, from
`MiniEventScreenshotTest`.

The capsule draws its own collapsed pill from its ranked activities; a mini event is not one of
those, so the collapsed pill does not show these. When the capsule is wired, the notice goes in
the expanded card, which is where the other app puts it.

## Which switches

`MiniEventSettings` holds one switch per kind, all on by default, in their own store
(`uncomplace.miniEvents`). `MiniEventRuntime` reads them twice: a kind that is off is not listened
for at all, and a kind that is switched off while running stops showing. A settings row for these
belongs with the capsule's other six switches.

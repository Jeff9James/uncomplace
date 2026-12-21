# The capsule's controls

Serial 10, block "controls": the sliders, the seek bar, the flashlight's strength and the network
speed. Eight rows of the matrix in [`FEATURES-CAPSULE.md`](FEATURES-CAPSULE.md) move from not built
to built here: B3, B17, B18, C7, C8, C9, F5, F7. The six mini events (B4, B9 to B13) belong to a
different block and are not touched.

## Where it lives

| File | What it is |
|---|---|
| `capsule/CapsuleControls.kt` | The four controls, the store that remembers the last one and the torch strength, and `CapsuleControlMath`: every conversion between a slider fraction and the number the phone wants |
| `capsule/CapsuleTorch.kt` | The flashlight as a state and a strength, read from the flash itself rather than remembered |
| `capsule/CapsuleNetwork.kt` | The live throughput counter and the download test |
| `capsule/CapsuleControlUi.kt` | The card: the seek row, the picker, and one surface per control |
| `test/.../CapsuleControlsTest.kt` | The arithmetic, without a device |

The only line in someone else's file is in `CapsuleUi.kt`, where the expanded card draws the
controls above its Close button. The card is otherwise unchanged.

## The rows

**B3, seek within a track.** A slider under the track's title, shown only while a media session is
live and reports a duration. The position is read from the session twice a second and frozen while
a finger is on the thumb, so the thumb never jumps out from under the drag; the seek is sent on
release. The session is the same one the music card already reads, which needs notification access
the capsule already holds.

**B17, flashlight state and intensity.** A switch and, on hardware that has more than one strength
level, a slider. The switch follows `CameraManager.TorchCallback`, which reports the current state
on registration and every change after it, so a torch turned on by the gesture action reads as on
here and the two cannot drift apart. Strength uses `turnOnTorchWithStrengthLevel` on Android 13 and
above, and only when the flash reports `FLASH_INFO_STRENGTH_MAXIMUM_LEVEL` above 1. Most phones
report 1, and the control says so in words rather than showing a slider that does nothing.

**B18, network speed.** What the phone is moving right now, from `TrafficStats` totals sampled once
a second. No permission, nothing read from the connection itself.

**C7, C8, C9 and F5.** The brightness slider, the media volume slider and the flashlight strength
slider are the three controls inside the capsule; the picker that puts one in front is F5. All
three write while the finger is down, not on release.

**F7, network speed test.** One fixed 4 MB download from Cloudflare's public speed-test route
(`speed.cloudflare.com/__down`, no key, no account), counted as it arrives and timed from the moment
the connection is up, reported in Mbps. It is deliberately small: the test is a reading of the
connection, not a data bill. The result stays on the device.

## What the platform decides, not the code

- **Brightness needs the modify-system-settings grant.** An ungranted control says so and offers the
  system screen. The first drag also puts the panel in manual mode: on a phone in adaptive
  brightness a level written underneath it would not move the screen.
- **The flashlight needs the camera permission.** Without it the control says so and offers the app's
  settings page. The capsule runs in a service, so it cannot show a permission dialog itself.
- **Torch strength is hardware and API level.** Android 13 and above, and a flash that reports more
  than one level. A phone without it is told plainly.
- **Seek needs a session with a duration.** A live stream reports none, so no seek row appears.
- **The speed test needs the network permission.** It is a normal install-time permission, added to
  the manifest with this block.

## What is not verified

Nothing here has run on a phone. The arithmetic is tested and the code type-checks, but four things
need a device: whether the overlay's window takes a slider drag while it is not focusable, whether a
phone's torch reports a strength range at all, what a real download measures on mobile data, and
whether writing brightness from a service repaints the screen the person is looking at.

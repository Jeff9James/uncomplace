# JSON API coverage

Every verb a pasted document can use, what it reaches on the phone, the grant the person gives that document, and the Android permission behind it. Generated from `json/JsonRegistry.kt`, which is the one table apps, widgets, themesets and mods all read.

**48 built, 0 partial, 1 not buildable, out of 49 verbs.**

A document is refused at paste if it uses a verb that is not in this table. The prompt the app hands the person lists only the built ones, so a generated document can only reach what exists.

A verb that sends something out of the phone, or reads something in, also needs a confirmation: the first time it runs, the person is shown a sentence naming the action and its target, and nothing behind that gate runs before they accept it. A verb that stays live draws a strip at the top of the app page with a Stop beside it, and nothing it started outlives that page.

## Camera

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `camera` | Take a photo | MediaStore.ACTION_IMAGE_CAPTURE, handed to the phone's camera app | `CAMERA` | built |
| `preview` | A live preview, alive only while the strip shows | Camera2 preview on a TextureView, opened by a tap and closed by Stop or by leaving the page | `CAMERA` | built |

## Audio out

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `notify` | Post a notification | NotificationManagerCompat | `NOTIFY` | built |
| `toast` | Show a toast | Toast | `-` | built |
| `vibrate` | Vibrate the phone | Vibrator / VibratorManager | `VIBRATE` | built |
| `speak` | Speak text out loud | TextToSpeech | `-` | built |

## Audio in

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `record` | Record from the microphone | MediaRecorder, with a strip and a Stop on the app page | `MICROPHONE` | built |

## Location

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `location.lat` | Latitude of the last known fix | LocationManager.getLastKnownLocation | `LOCATION` | built |
| `location.lon` | Longitude of the last known fix | LocationManager.getLastKnownLocation | `LOCATION` | built |
| `location.accuracy` | Accuracy of that fix | Location.getAccuracy | `LOCATION` | built |
| `watch` | Keep updating while the strip is showing | LocationManager.requestLocationUpdates, stopped by the strip or by leaving the page | `LOCATION` | built |

## Sensors

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `sensor.steps` | Steps since boot | Sensor.TYPE_STEP_COUNTER | `SENSORS` | built |
| `sensor.accel` | Accelerometer magnitude | Sensor.TYPE_ACCELEROMETER | `SENSORS` | built |
| `sensor.light` | Ambient light | Sensor.TYPE_LIGHT | `SENSORS` | built |

## Files and storage

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `photo` | Pick a photo with the system picker | ActivityResultContracts.PickVisualMedia | `PHOTOS` | built |
| `storage.freeGb` | Free storage | StatFs | `-` | built |
| `storage.usedPercent` | Used storage | StatFs | `-` | built |
| `file` | Read the text of a file the person picks | ACTION_OPEN_DOCUMENT with a persisted grant | `FILES` | built |

## Contacts

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `contact` | Pick a contact and show their name and number | ACTION_PICK on ContactsContract | `CONTACTS` | built |

## Calendar

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `calendar.next` | The next event, title and time | CalendarContract.Instances | `CALENDAR` | built |

## Telephony and SMS

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `dial` | Open the dialler with a number | ACTION_DIAL | `LINKS` | built |
| `sms` | Write a message in the phone's own messaging app | ACTION_SENDTO with sms_body, so the send button stays in that app | `SMS` | built |

## Notifications

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `clear` | Clear every notification the phone is showing | NotificationListenerService.cancelAllNotifications, through the launcher's own listener | `NOTIFICATIONS_CLEAR` | built |

## Alarms and jobs

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `alarm` | Set an alarm | AlarmClock.ACTION_SET_ALARM | `-` | built |
| `schedule` | Fire one reminder after the app is closed | AlarmManager plus a broadcast receiver | `BACKGROUND_WORK` | built |

## Connectivity and network

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `network.type` | Network type | ConnectivityManager | `-` | built |
| `web` | Read a URL and show text or one JSON field | HttpURLConnection, GET over https | `-` | built |
| `post` | Send a body to one https address | HttpURLConnection, POST | `NETWORK_POST` | built |

## Bluetooth

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `bluetooth.panel` | Open the Bluetooth panel | Settings.ACTION_BLUETOOTH_SETTINGS | `LAUNCHER_SETTINGS` | built |
| `bluetooth.toggle` | Turn Bluetooth on or off | BluetoothAdapter.enable | `-` | not buildable: android.permission.BLUETOOTH_CONNECT |

## Media playback

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `media` | Play, pause, next, previous, stop | MediaSessionManager over the launcher's notification listener | `MEDIA` | built |

## Display and brightness

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `brightness` | Set screen brightness | Settings.System.SCREEN_BRIGHTNESS | `BRIGHTNESS` | built |
| `flashlight` | Turn the torch on or off | CameraManager.setTorchMode | `FLASHLIGHT` | built |
| `theme` | Apply a themeset | ThemesetStore | `LAUNCHER_THEMES` | built |

## Biometrics

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `biometric` | Ask for the phone's own unlock | KeyguardManager.createConfirmDeviceCredentialIntent | `BIOMETRICS` | built |

## Clipboard and share

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `copy` | Copy text to the clipboard | ClipboardManager.setPrimaryClip | `CLIPBOARD` | built |
| `share` | Share text or a link | ACTION_SEND | `-` | built |
| `paste` | Read the clipboard into a value | ClipboardManager.getPrimaryClip | `CLIPBOARD_READ` | built |

## Intents and app launching

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `launch` | Open an app by package name | PackageManager.getLaunchIntentForPackage | `LAUNCH_APPS` | built |
| `open` | Open a link | ACTION_VIEW | `LINKS` | built |
| `settings` | Open a system settings page | Settings.ACTION_* | `LAUNCHER_SETTINGS` | built |
| `setting` | Change one of the launcher's own settings | SettingsStore | `LAUNCHER_SETTINGS` | built |

## Device state

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `battery.level` | Battery level | ACTION_BATTERY_CHANGED | `-` | built |
| `battery.charging` | Charging state | ACTION_BATTERY_CHANGED | `-` | built |
| `device.model` | Device model | Build.MODEL | `-` | built |
| `device.android` | Android API level | Build.VERSION.SDK_INT | `-` | built |
| `apps.count` | How many apps are installed | PackageManager | `-` | built |
| `state` | The document's own stored values | JsonStore | `APP_STATE` | built |

## Speech

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `listen` | Listen once for what the person says | SpeechRecognizer, with a strip and a Stop while it listens | `SPEECH_IN` | built |


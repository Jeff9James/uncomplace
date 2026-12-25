# JSON API coverage

Every verb a pasted document can use, what it reaches on the phone, the grant the person gives that document, and the Android permission behind it. Generated from `json/JsonRegistry.kt`, which is the one table apps, widgets, themesets and mods all read.

**30 built, 0 partial, 19 not buildable, out of 49 verbs.**

A document is refused at paste if it uses a verb that is not in this table. The prompt the app hands the person lists only the built ones, so a generated document can only reach what exists.

## Camera

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `camera` | Take a photo | MediaStore.ACTION_IMAGE_CAPTURE, handed to the phone's camera app | `CAMERA` | built |
| `camera.preview` | A live camera preview in the document | Camera2 preview surface inside the node | `CAMERA` | not buildable: A preview holds the camera open inside a widget that can sit on the home screen, and  |

## Audio out

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `notify` | Post a notification | NotificationManagerCompat | `NOTIFY` | built |
| `toast` | Show a toast | Toast | `-` | built |
| `vibrate` | Vibrate the phone | Vibrator / VibratorManager | `VIBRATE` | built |
| `speech.speak` | Speak text out loud | TextToSpeech | `-` | not buildable: Not wired yet: it is buildable, and it is the next row in this area. |

## Audio in

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `microphone.record` | Record from the microphone | MediaRecorder | `-` | not buildable: android.permission.RECORD_AUDIO |

## Location

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `location.lat` | Latitude of the last known fix | LocationManager.getLastKnownLocation | `LOCATION` | built |
| `location.lon` | Longitude of the last known fix | LocationManager.getLastKnownLocation | `LOCATION` | built |
| `location.accuracy` | Accuracy of that fix | Location.getAccuracy | `LOCATION` | built |
| `location.watch` | Keep updating as the phone moves | LocationManager.requestLocationUpdates | `LOCATION` | not buildable: A live subscription outlives the screen it was started from; the last known fix is  |

## Sensors

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `sensor.steps` | Steps since boot | Sensor.TYPE_STEP_COUNTER | `SENSORS` | built |
| `sensor.accel` | Accelerometer magnitude | Sensor.TYPE_ACCELEROMETER | `SENSORS` | built |
| `sensor.light` | Ambient light | Sensor.TYPE_LIGHT | `SENSORS` | not buildable: Buildable in the same way as the other two; not wired yet. |

## Files and storage

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `photo` | Pick a photo with the system picker | ActivityResultContracts.PickVisualMedia | `PHOTOS` | built |
| `storage.freeGb` | Free storage | StatFs | `-` | built |
| `storage.usedPercent` | Used storage | StatFs | `-` | built |
| `file.read` | Read a file the person picks | ACTION_OPEN_DOCUMENT | `-` | not buildable: Needs a picker result held across screens; the photo picker covers the common case. |

## Contacts

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `contact.pick` | Pick a contact and show their number | ACTION_PICK on ContactsContract | `-` | not buildable: android.permission.READ_CONTACTS |

## Calendar

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `calendar.next` | The next event | CalendarContract.Instances | `-` | not buildable: android.permission.READ_CALENDAR |

## Telephony and SMS

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `dial` | Open the dialler with a number | ACTION_DIAL | `LINKS` | built |
| `sms.send` | Send a message | SmsManager | `-` | not buildable: android.permission.SEND_SMS |

## Notifications

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `notifications.clear` | Clear the phone's notifications | NotificationListenerService.cancelAllNotifications | `-` | not buildable: Needs the notification listener grant the launcher already asks for, but clearing  |

## Alarms and jobs

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `alarm.set` | Set an alarm | AlarmClock.ACTION_SET_ALARM | `-` | not buildable: Buildable as a hand-off to the clock app; not wired yet. |
| `job.schedule` | Run something later | WorkManager / AlarmManager | `-` | not buildable: A scheduled action outlives the document that asked for it; not allowed yet. |

## Connectivity and network

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `network.type` | Network type | ConnectivityManager | `-` | built |
| `web` | Read a URL and show text or one JSON field | HttpURLConnection, GET over https | `-` | built |
| `web.post` | Send a request body | HttpURLConnection, POST | `-` | not buildable: A pasted document that can post can act as the person on any endpoint. GET only is the  |

## Bluetooth

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `bluetooth.panel` | Open the Bluetooth panel | Settings.ACTION_BLUETOOTH_SETTINGS | `LAUNCHER_SETTINGS` | built |
| `bluetooth.toggle` | Turn Bluetooth on or off | BluetoothAdapter.enable | `-` | not buildable: android.permission.BLUETOOTH_CONNECT |

## Media playback

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `media.transport` | Play, pause, next, previous | MediaSessionManager | `-` | not buildable: android.permission.MEDIA_CONTENT_CONTROL |

## Display and brightness

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `brightness` | Set screen brightness | Settings.System.SCREEN_BRIGHTNESS | `BRIGHTNESS` | built |
| `flashlight` | Turn the torch on or off | CameraManager.setTorchMode | `FLASHLIGHT` | built |
| `theme` | Apply a themeset | ThemesetStore | `LAUNCHER_THEMES` | built |

## Biometrics

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `biometric.prompt` | Ask for the phone's own unlock | BiometricPrompt | `-` | not buildable: Buildable, and the right way to gate a sensitive verb; not wired yet. |

## Clipboard and share

| verb | what it does | Android API | grant | status |
| --- | --- | --- | --- | --- |
| `copy` | Copy text to the clipboard | ClipboardManager.setPrimaryClip | `CLIPBOARD` | built |
| `share` | Share text or a link | ACTION_SEND | `-` | not buildable: Buildable as a hand-off to the share sheet; not wired yet. |
| `paste` | Read the clipboard | ClipboardManager.getPrimaryClip | `-` | not buildable: Android 10 and later only give the clipboard to the app in focus, and reading what the  |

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
| `speech.listen` | Listen for speech | SpeechRecognizer | `-` | not buildable: android.permission.RECORD_AUDIO |


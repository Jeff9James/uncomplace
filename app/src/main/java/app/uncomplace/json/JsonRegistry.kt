package app.uncomplace.json

/**
 * Every verb a pasted document can use, in one place.
 *
 * This is the capability layer, not a feature list. A person takes the prompt the app gives them,
 * adjusts it for the app they want, any model answers with pure JSON, and the app runs it. For that
 * to be honest, there has to be one table that says what a verb reaches on the phone, which grant
 * the person gives the document, and which Android permission sits behind it. Apps, widgets,
 * themesets and mods all read this same table, and the prompt the app hands out is generated from
 * it, so a generated document can only use verbs that exist.
 *
 * The coverage document (docs/JSON-API-COVERAGE.md) is written from this object by a test, so it
 * cannot drift from the code.
 */
object JsonRegistry {

    enum class Status(val label: String) {
        Built("built"),
        Partial("partial"),
        NotBuildable("not buildable"),
    }

    /** One verb: what it is called in JSON, what it reaches, and what it costs the person. */
    data class Verb(
        val id: String,
        val area: Area,
        val title: String,
        /** The Android API the verb actually calls, in words. */
        val androidApi: String,
        val capability: Capability? = null,
        val permissions: List<String> = emptyList(),
        val status: Status = Status.Built,
        /** For a partial or unbuildable row: why, in one sentence. */
        val note: String = "",
    )

    enum class Area(val label: String) {
        Camera("Camera"),
        AudioOut("Audio out"),
        AudioIn("Audio in"),
        Location("Location"),
        Sensors("Sensors"),
        Files("Files and storage"),
        Contacts("Contacts"),
        Calendar("Calendar"),
        Telephony("Telephony and SMS"),
        Notifications("Notifications"),
        Alarms("Alarms and jobs"),
        Connectivity("Connectivity and network"),
        Bluetooth("Bluetooth"),
        Media("Media playback"),
        Display("Display and brightness"),
        Biometrics("Biometrics"),
        Clipboard("Clipboard and share"),
        Intents("Intents and app launching"),
        DeviceState("Device state"),
        Speech("Speech"),
    }

    private fun permissionsOf(capability: Capability): List<String> = buildList {
        capability.osPermission?.let(::add)
        addAll(capability.osPermissions)
    }

    val verbs: List<Verb> = listOf(
        // Camera
        Verb(
            "camera", Area.Camera, "Take a photo",
            "MediaStore.ACTION_IMAGE_CAPTURE, handed to the phone's camera app",
            Capability.CAMERA, permissionsOf(Capability.CAMERA),
        ),
        Verb(
            "camera.preview", Area.Camera, "A live camera preview in the document",
            "Camera2 preview surface inside the node",
            Capability.CAMERA, permissionsOf(Capability.CAMERA), Status.NotBuildable,
            "A preview holds the camera open inside a widget that can sit on the home screen, and " +
                "it fails silently when it fails; it cannot be verified without a device in hand.",
        ),

        // Audio out
        Verb("notify", Area.AudioOut, "Post a notification", "NotificationManagerCompat", Capability.NOTIFY, permissionsOf(Capability.NOTIFY)),
        Verb("toast", Area.AudioOut, "Show a toast", "Toast", null),
        Verb("vibrate", Area.AudioOut, "Vibrate the phone", "Vibrator / VibratorManager", Capability.VIBRATE, permissionsOf(Capability.VIBRATE)),
        Verb("speech.speak", Area.AudioOut, "Speak text out loud", "TextToSpeech", null, emptyList(), Status.NotBuildable,
            "Not wired yet: it is buildable, and it is the next row in this area."),

        // Audio in
        Verb("microphone.record", Area.AudioIn, "Record from the microphone", "MediaRecorder", null, listOf("android.permission.RECORD_AUDIO"), Status.NotBuildable,
            "A recording needs a foreground service and a visible stop control; a pasted document " +
                "holding the microphone is the one thing this layer should not allow without that."),

        // Location
        Verb("location.lat", Area.Location, "Latitude of the last known fix", "LocationManager.getLastKnownLocation", Capability.LOCATION, permissionsOf(Capability.LOCATION)),
        Verb("location.lon", Area.Location, "Longitude of the last known fix", "LocationManager.getLastKnownLocation", Capability.LOCATION, permissionsOf(Capability.LOCATION)),
        Verb("location.accuracy", Area.Location, "Accuracy of that fix", "Location.getAccuracy", Capability.LOCATION, permissionsOf(Capability.LOCATION)),
        Verb("location.watch", Area.Location, "Keep updating as the phone moves", "LocationManager.requestLocationUpdates", Capability.LOCATION, permissionsOf(Capability.LOCATION), Status.NotBuildable,
            "A live subscription outlives the screen it was started from; the last known fix is " +
                "the honest reading until there is a visible stop control."),

        // Sensors
        Verb("sensor.steps", Area.Sensors, "Steps since boot", "Sensor.TYPE_STEP_COUNTER", Capability.SENSORS, permissionsOf(Capability.SENSORS)),
        Verb("sensor.accel", Area.Sensors, "Accelerometer magnitude", "Sensor.TYPE_ACCELEROMETER", Capability.SENSORS, permissionsOf(Capability.SENSORS)),
        Verb("sensor.light", Area.Sensors, "Ambient light", "Sensor.TYPE_LIGHT", Capability.SENSORS, permissionsOf(Capability.SENSORS), Status.NotBuildable,
            "Buildable in the same way as the other two; not wired yet."),

        // Files and storage
        Verb("photo", Area.Files, "Pick a photo with the system picker", "ActivityResultContracts.PickVisualMedia", Capability.PHOTOS),
        Verb("storage.freeGb", Area.Files, "Free storage", "StatFs", null),
        Verb("storage.usedPercent", Area.Files, "Used storage", "StatFs", null),
        Verb("file.read", Area.Files, "Read a file the person picks", "ACTION_OPEN_DOCUMENT", null, emptyList(), Status.NotBuildable,
            "Needs a picker result held across screens; the photo picker covers the common case."),

        // Contacts
        Verb("contact.pick", Area.Contacts, "Pick a contact and show their number", "ACTION_PICK on ContactsContract", null, listOf("android.permission.READ_CONTACTS"), Status.NotBuildable,
            "The picker hands back one contact, which is buildable; not wired yet."),

        // Calendar
        Verb("calendar.next", Area.Calendar, "The next event", "CalendarContract.Instances", null, listOf("android.permission.READ_CALENDAR"), Status.NotBuildable,
            "Reads the person's calendar; buildable, not wired yet."),

        // Telephony and SMS
        Verb("dial", Area.Telephony, "Open the dialler with a number", "ACTION_DIAL", Capability.LINKS),
        Verb("sms.send", Area.Telephony, "Send a message", "SmsManager", null, listOf("android.permission.SEND_SMS"), Status.NotBuildable,
            "Sending a message is a money-and-identity action; it needs an explicit confirm step that " +
                "a document cannot fake, and that is not built."),

        // Notifications
        Verb("notifications.clear", Area.Notifications, "Clear the phone's notifications", "NotificationListenerService.cancelAllNotifications", null, emptyList(), Status.NotBuildable,
            "Needs the notification listener grant the launcher already asks for, but clearing " +
                "everything on the phone from a pasted document is too blunt to allow."),

        // Alarms and jobs
        Verb("alarm.set", Area.Alarms, "Set an alarm", "AlarmClock.ACTION_SET_ALARM", null, emptyList(), Status.NotBuildable,
            "Buildable as a hand-off to the clock app; not wired yet."),
        Verb("job.schedule", Area.Alarms, "Run something later", "WorkManager / AlarmManager", null, emptyList(), Status.NotBuildable,
            "A scheduled action outlives the document that asked for it; not allowed yet."),

        // Connectivity
        Verb("network.type", Area.Connectivity, "Network type", "ConnectivityManager", null),
        Verb("web", Area.Connectivity, "Read a URL and show text or one JSON field", "HttpURLConnection, GET over https", null),
        Verb("web.post", Area.Connectivity, "Send a request body", "HttpURLConnection, POST", null, emptyList(), Status.NotBuildable,
            "A pasted document that can post can act as the person on any endpoint. GET only is the " +
                "line this layer draws."),

        // Bluetooth
        Verb("bluetooth.panel", Area.Bluetooth, "Open the Bluetooth panel", "Settings.ACTION_BLUETOOTH_SETTINGS", Capability.LAUNCHER_SETTINGS),
        Verb("bluetooth.toggle", Area.Bluetooth, "Turn Bluetooth on or off", "BluetoothAdapter.enable", null, listOf("android.permission.BLUETOOTH_CONNECT"), Status.NotBuildable,
            "Android 13 and later refuse programmatic Bluetooth toggling to apps; the panel is the " +
                "honest route."),

        // Media playback
        Verb("media.transport", Area.Media, "Play, pause, next, previous", "MediaSessionManager", null, listOf("android.permission.MEDIA_CONTENT_CONTROL"), Status.NotBuildable,
            "Controlling another app's playback needs the notification listener grant; the capsule " +
                "and the ring do it with the grants they already hold, a pasted document does not."),

        // Display and brightness
        Verb("brightness", Area.Display, "Set screen brightness", "Settings.System.SCREEN_BRIGHTNESS", Capability.BRIGHTNESS, permissionsOf(Capability.BRIGHTNESS)),
        Verb("flashlight", Area.Display, "Turn the torch on or off", "CameraManager.setTorchMode", Capability.FLASHLIGHT),
        Verb("theme", Area.Display, "Apply a themeset", "ThemesetStore", Capability.LAUNCHER_THEMES),

        // Biometrics
        Verb("biometric.prompt", Area.Biometrics, "Ask for the phone's own unlock", "BiometricPrompt", null, emptyList(), Status.NotBuildable,
            "Buildable, and the right way to gate a sensitive verb; not wired yet."),

        // Clipboard and share
        Verb("copy", Area.Clipboard, "Copy text to the clipboard", "ClipboardManager.setPrimaryClip", Capability.CLIPBOARD),
        Verb("share", Area.Clipboard, "Share text or a link", "ACTION_SEND", null, emptyList(), Status.NotBuildable,
            "Buildable as a hand-off to the share sheet; not wired yet."),
        Verb("paste", Area.Clipboard, "Read the clipboard", "ClipboardManager.getPrimaryClip", null, emptyList(), Status.NotBuildable,
            "Android 10 and later only give the clipboard to the app in focus, and reading what the " +
                "person copied is not something a pasted document should be able to do."),

        // Intents and app launching
        Verb("launch", Area.Intents, "Open an app by package name", "PackageManager.getLaunchIntentForPackage", Capability.LAUNCH_APPS),
        Verb("open", Area.Intents, "Open a link", "ACTION_VIEW", Capability.LINKS),
        Verb("settings", Area.Intents, "Open a system settings page", "Settings.ACTION_*", Capability.LAUNCHER_SETTINGS),
        Verb("setting", Area.Intents, "Change one of the launcher's own settings", "SettingsStore", Capability.LAUNCHER_SETTINGS),

        // Device state
        Verb("battery.level", Area.DeviceState, "Battery level", "ACTION_BATTERY_CHANGED", null),
        Verb("battery.charging", Area.DeviceState, "Charging state", "ACTION_BATTERY_CHANGED", null),
        Verb("device.model", Area.DeviceState, "Device model", "Build.MODEL", null),
        Verb("device.android", Area.DeviceState, "Android API level", "Build.VERSION.SDK_INT", null),
        Verb("apps.count", Area.DeviceState, "How many apps are installed", "PackageManager", null),
        Verb("state", Area.DeviceState, "The document's own stored values", "JsonStore", Capability.APP_STATE),

        // Speech
        Verb("speech.listen", Area.Speech, "Listen for speech", "SpeechRecognizer", null, listOf("android.permission.RECORD_AUDIO"), Status.NotBuildable,
            "Holding the microphone open from a pasted document is the same problem as recording."),
    )

    /** Only the verbs a generated document may use. */
    val buildable: List<Verb> = verbs.filter { it.status != Status.NotBuildable }

    val buildableIds: List<String> = buildable.map { it.id }

    fun of(id: String): Verb? = verbs.firstOrNull { it.id == id }

    fun byArea(): List<Pair<Area, List<Verb>>> = Area.entries.map { area ->
        area to verbs.filter { it.area == area }
    }.filter { it.second.isNotEmpty() }

    /** The counts the coverage document opens with. */
    fun counts(): Triple<Int, Int, Int> = Triple(
        verbs.count { it.status == Status.Built },
        verbs.count { it.status == Status.Partial },
        verbs.count { it.status == Status.NotBuildable },
    )
}

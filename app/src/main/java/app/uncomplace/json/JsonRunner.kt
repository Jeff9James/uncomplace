package app.uncomplace.json

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.ThemesetStore

/**
 * Everything a JSON document is allowed to do, done.
 *
 * The runner is the only place a document's actions reach the phone, and every action passes two
 * checks first: it is in the vocabulary (already checked when the document was validated), and
 * the capability it needs was granted to this app by the user and is held by uncomplace. A
 * refused action says so on screen instead of failing silently, because a feature that quietly
 * does nothing is worse than one that says why.
 */
class JsonRunner(
    private val context: Context,
    private val settings: SettingsStore,
    private val themes: ThemesetStore?,
    private val capabilities: Set<String>,
    private val onState: (key: String, value: String) -> Unit = { _, _ -> },
    /** What a key reads right now, which is what a toggle needs to know. */
    private val readState: (key: String) -> String? = { null },
    private val onNavigate: (screen: String) -> Unit = {},
    private val onClose: () -> Unit = {},
    private val onPickContact: (String) -> Unit = {},
    private val confirmed: Set<String> = emptySet(),
    private val onNeedConfirm: (verb: String, sentence: String) -> Unit = { _, _ -> },
    private val onPickFile: (String) -> Unit = {},
    private val onBiometric: (String) -> Unit = {},
) {
    fun run(actions: List<JsonAction>) {
        actions.forEach(::run)
    }

    fun run(action: JsonAction) {
        val needed = action.capability
        if (needed != null && needed.id !in capabilities) {
            toast("Not granted: " + needed.title.lowercase())
            return
        }
        // The second gate. A capability can be granted to the app and still be impossible,
        // because Android has not given uncomplace the permission behind it. Say which one,
        // rather than doing nothing and letting the app look broken.
        val permissions = buildList {
            needed?.osPermission?.let(::add)
            needed?.osPermissions?.let { addAll(it) }
        }
        // The third gate: a verb that sends something out of the phone, or takes something in, is
        // named in plain words once, and never runs before the person has agreed to that sentence.
        val verb = verbId(action)
        val sentence = verb?.let { confirmSentence(action) }
        if (verb != null && sentence != null && verb !in confirmed) {
            onNeedConfirm(verb, sentence)
            return
        }
        val missing = permissions.firstOrNull { !held(it) }
        if (missing != null) {
            toast("Android has not allowed " + (needed?.title?.lowercase() ?: "that") + " yet")
            return
        }
        when (action) {
            is JsonAction.Launch -> launch(action.packageName)
            is JsonAction.Open -> open(action.url)
            is JsonAction.OpenSettings -> openSettings(action.screen)
            is JsonAction.ApplyTheme -> {
                val applied = themes?.all()?.firstOrNull { it.id == action.id }
                if (applied == null) {
                    toast("No themeset " + action.id + " on this phone")
                } else {
                    themes.select(applied.id)
                }
            }
            is JsonAction.SetSetting -> applySetting(action.key, action.value)
            is JsonAction.Toast -> toast(action.text)
            is JsonAction.Notify -> notify(action.title, action.body)
            is JsonAction.Vibrate -> vibrate(action.ms)
            is JsonAction.Flashlight -> flashlight(action.on)
            is JsonAction.Copy -> copy(action.text)
            is JsonAction.Brightness -> brightness(action.percent)
            is JsonAction.Speak -> speak(action.text)
            is JsonAction.Share -> share(action.text)
            is JsonAction.Alarm -> alarm(action.hour, action.minute, action.label)
            is JsonAction.PickContact -> onPickContact(action.key)
            is JsonAction.Post -> post(action.url, action.body)
            is JsonAction.Paste -> paste(action.key)
            JsonAction.ClearNotifications -> clearNotifications()
            is JsonAction.Sms -> sms(action.number, action.text)
            is JsonAction.RecordAudio -> recordAudio(action.on)
            is JsonAction.Listen -> listen(action.key)
            is JsonAction.Schedule -> schedule(action.label, action.minutes)
            is JsonAction.Media -> media(action.transport)
            is JsonAction.WatchLocation -> watchLocation(action.on)
            is JsonAction.ReadFile -> onPickFile(action.key)
            is JsonAction.Biometric -> onBiometric(action.key)
            is JsonAction.SetState -> onState(action.key, action.value)
            is JsonAction.ToggleState ->
                onState(action.key, if (readState(action.key) == action.on) action.off else action.on)
            is JsonAction.Navigate -> onNavigate(action.screen)
            JsonAction.Close -> onClose()
        }
    }

    private fun held(permission: String): Boolean = runCatching {
        androidx.core.content.ContextCompat.checkSelfPermission(context, permission) ==
            android.content.pm.PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    private fun vibrate(ms: Int) {
        val vibrator = runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 31) {
                val manager = context.getSystemService(android.os.VibratorManager::class.java)
                manager?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? android.os.Vibrator
            }
        }.getOrNull() ?: return
        runCatching {
            if (android.os.Build.VERSION.SDK_INT >= 26) {
                vibrator.vibrate(
                    android.os.VibrationEffect.createOneShot(
                        ms.toLong(),
                        android.os.VibrationEffect.DEFAULT_AMPLITUDE,
                    ),
                )
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(ms.toLong())
            }
        }
    }

    /**
     * The torch, through the camera service. No state is kept here: the app says on or off, and
     * the camera service is what remembers it, so two widgets cannot disagree about the torch.
     */
    private fun flashlight(on: Boolean) {
        val manager = context.getSystemService(android.hardware.camera2.CameraManager::class.java)
        if (manager == null) {
            toast("This phone has no flashlight")
            return
        }
        val id = runCatching {
            manager.cameraIdList.firstOrNull { candidate ->
                val characteristics = manager.getCameraCharacteristics(candidate)
                characteristics.get(android.hardware.camera2.CameraCharacteristics.FLASH_INFO_AVAILABLE) ==
                    true &&
                    characteristics.get(android.hardware.camera2.CameraCharacteristics.LENS_FACING) ==
                    android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull()
        if (id == null) {
            toast("This phone has no flashlight")
            return
        }
        runCatching { manager.setTorchMode(id, on) }
    }

    private fun copy(text: String) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        if (clipboard == null) {
            toast("No clipboard on this phone")
            return
        }
        clipboard.setPrimaryClip(android.content.ClipData.newPlainText("uncomplace", text))
        toast("Copied")
    }

    /** Screen brightness, in the system setting the phone's own slider writes. */
    private fun brightness(percent: Int) {
        if (!android.provider.Settings.System.canWrite(context)) {
            toast("Android has not allowed changing the brightness yet")
            return
        }
        val value = (percent.coerceIn(0, 100) * 255) / 100
        runCatching {
            android.provider.Settings.System.putInt(
                context.contentResolver,
                android.provider.Settings.System.SCREEN_BRIGHTNESS,
                value,
            )
        }
    }

    /**
     * Speech, through the phone's own engine. The engine is shut down when the sentence ends, so a
     * pasted document cannot leave a synthesiser running behind the home screen.
     */
    private fun speak(text: String) {
        val engine = runCatching { android.speech.tts.TextToSpeech(context) { } }.getOrNull()
        if (engine == null) {
            toast("This phone has no speech engine")
            return
        }
        runCatching {
            engine.setLanguage(java.util.Locale.getDefault())
            engine.setOnUtteranceProgressListener(object :
                android.speech.tts.UtteranceProgressListener() {
                override fun onStart(utteranceId: String?) = Unit
                override fun onDone(utteranceId: String?) {
                    engine.stop()
                    engine.shutdown()
                }
                @Deprecated("the old signature")
                override fun onError(utteranceId: String?) {
                    engine.shutdown()
                }
            })
            engine.speak(text, android.speech.tts.TextToSpeech.QUEUE_FLUSH, null, "json-speak")
        }.onFailure { engine.shutdown() }
    }

    /** The share sheet, with the text the document wrote. */
    private fun share(text: String) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
        start(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** An alarm, through the phone's own clock app: it confirms, it owns the schedule, and it rings. */
    private fun alarm(hour: Int, minute: Int, label: String) {
        val intent = Intent(android.provider.AlarmClock.ACTION_SET_ALARM)
            .putExtra(android.provider.AlarmClock.EXTRA_HOUR, hour)
            .putExtra(android.provider.AlarmClock.EXTRA_MINUTES, minute)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (label.isNotBlank()) intent.putExtra(android.provider.AlarmClock.EXTRA_MESSAGE, label)
        start(intent)
    }

    /** The registry id of an action that needs a confirmation, or null for one that does not. */
    private fun verbId(action: JsonAction): String? = when (action) {
        is JsonAction.Post -> "network.post"
        is JsonAction.Paste -> "clipboard.read"
        JsonAction.ClearNotifications -> "notifications.clear"
        is JsonAction.Sms -> "sms.send"
        is JsonAction.RecordAudio -> "microphone.record"
        is JsonAction.Listen -> "speech.listen"
        is JsonAction.Schedule -> "work.schedule"
        else -> null
    }

    /** What the person is agreeing to, in the words they will read. The target is always in it. */
    private fun confirmSentence(action: JsonAction): String? = when (action) {
        is JsonAction.Post -> "Send data to " + action.url + "."
        is JsonAction.Paste -> "Read what is on the clipboard."
        JsonAction.ClearNotifications -> "Clear the notifications this launcher can see."
        is JsonAction.Sms -> "Open your messaging app with a message to " + action.number +
            " already written, for you to send."
        is JsonAction.RecordAudio -> "Record from the microphone until you press Stop."
        is JsonAction.Listen -> "Listen to what you say, once."
        is JsonAction.Schedule -> "Fire a reminder after the app is closed, in " +
            action.minutes + " minutes."
        else -> null
    }

    /** A POST, https only, with the body the document wrote and nothing else. */
    private fun post(url: String, body: String) {
        if (!url.startsWith("https://")) {
            toast("Only https addresses can be sent to")
            return
        }
        kotlin.concurrent.thread {
            runCatching {
                val connection = java.net.URL(url).openConnection() as java.net.HttpURLConnection
                connection.connectTimeout = 8000
                connection.readTimeout = 8000
                connection.requestMethod = "POST"
                connection.doOutput = true
                connection.setRequestProperty("Content-Type", "application/json")
                connection.outputStream.use { it.write(body.toByteArray()) }
                connection.responseCode
                connection.disconnect()
            }
        }
    }

    private fun paste(key: String) {
        val clipboard = context.getSystemService(android.content.ClipboardManager::class.java)
        val text = clipboard?.primaryClip?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
        if (text.isBlank()) {
            toast("Nothing on the clipboard")
            return
        }
        onState(key, text)
    }

    /**
     * Every notification the phone is showing, through the launcher's one notification listener.
     * Without that grant the launcher can only clear its own, and says so rather than pretending.
     */
    private fun clearNotifications() {
        val done = runCatching { app.uncomplace.notify.RuleService.clearAll() }.getOrDefault(false)
        if (!done) {
            runCatching {
                context.getSystemService(android.app.NotificationManager::class.java)?.cancelAll()
            }
            toast("Only this launcher's notifications can be cleared without notification access")
        }
    }

    /** Another app's playback, through the one notification listener the app holds. */
    private fun media(transport: String) {
        val manager = context.getSystemService(android.media.session.MediaSessionManager::class.java)
        if (manager == null) {
            toast("No media session on this phone")
            return
        }
        val listener = android.content.ComponentName(
            context,
            app.uncomplace.notify.RuleService::class.java,
        )
        val controller = runCatching { manager.getActiveSessions(listener).firstOrNull() }.getOrNull()
        if (controller == null) {
            toast("Nothing is playing, or notification access is off")
            return
        }
        val controls = controller.transportControls
        runCatching {
            when (transport) {
                "play" -> controls.play()
                "pause" -> controls.pause()
                "play-pause" -> if (
                    controller.playbackState?.state ==
                    android.media.session.PlaybackState.STATE_PLAYING
                ) {
                    controls.pause()
                } else {
                    controls.play()
                }
                "next" -> controls.skipToNext()
                "previous" -> controls.skipToPrevious()
                "stop" -> controls.stop()
            }
        }
    }

    /**
     * A live location subscription with the same lifetime rules as recording: it runs only while
     * the strip on the app page says it is running, and Stop ends it.
     */
    private fun watchLocation(on: Boolean) {
        if (!on) {
            LiveOps.stop()
            return
        }
        val started = LiveOps.watchLocation(context) { fix ->
            onState("latitude", String.format(java.util.Locale.US, "%.5f", fix.latitude))
            onState("longitude", String.format(java.util.Locale.US, "%.5f", fix.longitude))
        }
        if (!started) toast("Location is not available here")
    }

    private fun recordAudio(on: Boolean) {
        if (!on) {
            LiveOps.stop()
            return
        }
        val started = LiveOps.record(context) { file ->
            if (file != null) onState("recording", file.absolutePath)
        }
        if (!started) toast("Nothing else can be recorded while something is live")
    }

    private fun listen(key: String) {
        val started = LiveOps.listen(context) { heard -> onState(key, heard) }
        if (!started) toast("Listening is not available here")
    }

    private fun schedule(label: String, minutes: Int) {
        val alarm = context.getSystemService(android.app.AlarmManager::class.java) ?: return
        val intent = android.content.Intent(context, JsonScheduleReceiver::class.java)
            .putExtra(JsonScheduleReceiver.EXTRA_LABEL, label)
        val pending = android.app.PendingIntent.getBroadcast(
            context,
            label.hashCode(),
            intent,
            android.app.PendingIntent.FLAG_UPDATE_CURRENT or android.app.PendingIntent.FLAG_IMMUTABLE,
        )
        val at = System.currentTimeMillis() + minutes * 60_000L
        runCatching { alarm.setAndAllowWhileIdle(android.app.AlarmManager.RTC_WAKEUP, at, pending) }
    }

    /**
     * Hands the message to the phone's own messaging app with the number and the text already in
     * it. Nothing is sent from here: the app cannot send a text without the SMS permission, which
     * a launcher is not allowed to hold, and the send button belongs to the person anyway.
     */
    private fun sms(number: String, text: String) {
        val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number)))
            .putExtra("sms_body", text)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        start(intent)
    }

    private fun launch(packageName: String) {
        val intent = context.packageManager.getLaunchIntentForPackage(packageName)
        if (intent == null) {
            toast(packageName + " is not installed")
            return
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        start(intent)
    }

    private fun open(url: String) {
        start(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun openSettings(screen: String) {
        val action = when (screen) {
            "wifi" -> Settings.ACTION_WIFI_SETTINGS
            "bluetooth" -> Settings.ACTION_BLUETOOTH_SETTINGS
            "display" -> Settings.ACTION_DISPLAY_SETTINGS
            "sound" -> Settings.ACTION_SOUND_SETTINGS
            "apps" -> Settings.ACTION_APPLICATION_SETTINGS
            "home" -> Settings.ACTION_HOME_SETTINGS
            "battery" -> Settings.ACTION_BATTERY_SAVER_SETTINGS
            "storage" -> Settings.ACTION_INTERNAL_STORAGE_SETTINGS
            "location" -> Settings.ACTION_LOCATION_SOURCE_SETTINGS
            "nfc" -> Settings.ACTION_NFC_SETTINGS
            "airplane" -> Settings.ACTION_AIRPLANE_MODE_SETTINGS
            else -> Settings.ACTION_SETTINGS
        }
        start(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    private fun applySetting(key: String, value: String) {
        when (key) {
            "wallpaperBlur" -> settings.updateWallpaperBlur(value.toBoolean())
            "widgetsOnHome" -> settings.updateWidgetsOnHome(value.toBoolean())
            "gridColumns" ->
                settings.updateGridColumns(value.toIntOrNull() ?: SettingsStore.COLUMNS_AUTO)
            "iconSizeDp" ->
                settings.updateIconSizeDp(value.toIntOrNull() ?: SettingsStore.DEFAULT_ICON_SIZE)
            "labelLines" ->
                settings.updateLabelLines(value.toIntOrNull() ?: SettingsStore.DEFAULT_LABEL_LINES)
        }
    }

    private fun notify(title: String, body: String) {
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "JSON apps", NotificationManager.IMPORTANCE_DEFAULT),
            )
            val notification = NotificationCompat.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.ic_dialog_info)
                .setContentTitle(title)
                .setContentText(body)
                .setAutoCancel(true)
                .build()
            NotificationManagerCompat.from(context).notify(title.hashCode(), notification)
        }.onFailure { toast("This phone refused the notification") }
    }

    private fun start(intent: Intent) {
        try {
            context.startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            toast("Nothing on this phone handles that")
        }
    }

    private fun toast(text: String) {
        app.uncomplace.ui.components.Messages.show(text)
    }

    private companion object {
        const val CHANNEL = "json-apps"
    }
}

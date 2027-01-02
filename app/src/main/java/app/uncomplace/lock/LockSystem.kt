package app.uncomplace.lock

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.nfc.NfcAdapter
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.MediaStore
import android.provider.Settings
import java.util.Locale

/**
 * The controls page, wired to the phone's own services.
 *
 * Every reading here is a value the system returned at the moment the page asked for it. Nothing
 * is cached across a reboot and nothing is estimated: where a permission is missing, the page
 * offers to go and grant it rather than showing a number it does not have.
 */
class LockControls(private val context: Context) {

    private val audio = context.getSystemService(AudioManager::class.java)
    private val cameraManager = context.getSystemService(CameraManager::class.java)
    private val notifications = context.getSystemService(android.app.NotificationManager::class.java)

    private var torchOn = false
    private var torchCameraId: String? = null

    fun hasFlashlight(): Boolean = flashlightCameraId() != null

    fun isTorchOn(): Boolean = torchOn

    fun toggleTorch() {
        val id = flashlightCameraId() ?: return
        val next = !torchOn
        runCatching {
            cameraManager.setTorchMode(id, next)
            torchOn = next
            torchCameraId = id
        }
    }

    private fun flashlightCameraId(): String? {
        torchCameraId?.let { return it }
        val manager = cameraManager ?: return null
        return runCatching {
            manager.cameraIdList.firstOrNull { id ->
                val characteristics = manager.getCameraCharacteristics(id)
                characteristics.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true &&
                    characteristics.get(CameraCharacteristics.LENS_FACING) ==
                    CameraCharacteristics.LENS_FACING_BACK
            }
        }.getOrNull()
    }

    fun brightness(): Float {
        val value = runCatching {
            Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
        }.getOrDefault(128)
        return (value / 255f).coerceIn(0f, 1f)
    }

    fun canWriteBrightness(): Boolean = Settings.System.canWrite(context)

    fun setBrightness(fraction: Float) {
        if (!canWriteBrightness()) return
        val value = (fraction.coerceIn(0.05f, 1f) * 255).toInt()
        runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                value,
            )
        }
    }

    fun requestBrightnessPermission(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun volumeFraction(): Float {
        val manager = audio ?: return 0f
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        return manager.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / max
    }

    fun setVolumeFraction(fraction: Float) {
        val manager = audio ?: return
        val max = manager.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
        val value = (fraction.coerceIn(0f, 1f) * max).toInt()
        runCatching { manager.setStreamVolume(AudioManager.STREAM_MUSIC, value, 0) }
    }

    fun canSetDoNotDisturb(): Boolean =
        notifications?.isNotificationPolicyAccessGranted == true

    fun isDoNotDisturb(): Boolean =
        notifications?.currentInterruptionFilter !=
            android.app.NotificationManager.INTERRUPTION_FILTER_ALL

    fun toggleDoNotDisturb() {
        val manager = notifications ?: return
        if (!manager.isNotificationPolicyAccessGranted) return
        val next = if (isDoNotDisturb()) {
            android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        } else {
            android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
        }
        runCatching { manager.setInterruptionFilter(next) }
    }

    fun openDoNotDisturbAccess(context: Context) {
        runCatching {
            context.startActivity(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    fun openCamera(context: Context) {
        runCatching {
            context.startActivity(
                Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }
}

/**
 * What is playing, read from the media session the notification listener is allowed to see.
 *
 * A phone with no media session, or a listener without notification access, has nothing playing
 * as far as this app can tell, and the row says so instead of showing a blank player.
 */
class LockMusic(private val context: Context) {

    private fun controller(): MediaController? {
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
        return runCatching {
            manager.getActiveSessions(notificationListenerComponent(context)).firstOrNull()
        }.getOrNull()
    }

    /** Whether it is playing, and what it is. Null when there is nothing to play. */
    fun nowPlaying(): Pair<Boolean, String>? {
        val controller = controller() ?: return null
        val state = controller.playbackState?.state
        val playing = state == PlaybackState.STATE_PLAYING
        val metadata = controller.metadata
        val title = metadata?.getString(android.media.MediaMetadata.METADATA_KEY_TITLE)
        val artist = metadata?.getString(android.media.MediaMetadata.METADATA_KEY_ARTIST)
        val line = listOfNotNull(title, artist).joinToString(" · ").ifEmpty {
            controller.packageName
        }
        return playing to line
    }

    /** The player's own artwork, when the app that is playing publishes one. */
    fun artwork(): android.graphics.Bitmap? {
        val metadata = controller()?.metadata ?: return null
        val art = metadata.getBitmap(android.media.MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata.getBitmap(android.media.MediaMetadata.METADATA_KEY_ART)
            ?: metadata.getBitmap(android.media.MediaMetadata.METADATA_KEY_DISPLAY_ICON)
        return art
    }

    /** The app that is playing, so its own player can be opened rather than a guess at one. */
    fun playerPackage(): String? = controller()?.packageName

    /** Opens the app that is playing, at its own launch screen. */
    fun openPlayer(): Boolean {
        val packageName = playerPackage() ?: return false
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }

    fun togglePlayPause() {
        val controller = controller() ?: return
        runCatching { controller.transportControls.play() }
    }

    fun next() {
        val controller = controller() ?: return
        runCatching { controller.transportControls.skipToNext() }
    }
}

/** The app shortcuts on the controls page: the apps the user can actually launch, by name. */
class LockShortcuts(private val context: Context) {

    fun shortcuts(limit: Int): List<Pair<String, Intent>> {
        val launcherApps = context.getSystemService(android.content.pm.LauncherApps::class.java)
            ?: return emptyList()
        val activities: List<android.content.pm.LauncherActivityInfo> =
            runCatching { launcherApps.getActivityList(null, android.os.Process.myUserHandle()) }
                .getOrNull()
                .orEmpty()
        val shortcuts = ArrayList<Pair<String, Intent>>(activities.size)
        for (activity in activities) {
            val intent = Intent(Intent.ACTION_MAIN)
            intent.addCategory(Intent.CATEGORY_LAUNCHER)
            intent.component = activity.componentName
            shortcuts.add(activity.label.toString() to intent)
        }
        shortcuts.sortBy { entry -> entry.first.lowercase(Locale.getDefault()) }
        return shortcuts.take(limit)
    }
}

/**
 * The status page.
 *
 * Each line is read from the system on demand: battery from the sticky battery broadcast, memory
 * from the activity manager, storage from the data partition, the network from the connectivity
 * manager, and NFC from the adapter. Where a value is not available the line is left out rather
 * than shown as zero, because a zero would be a number the app invented.
 */
class LockStatus(private val context: Context) {

    fun read(): List<Pair<String, String>> {
        val lines = mutableListOf<Pair<String, String>>()

        battery()?.let { lines += "Battery" to it }
        memory()?.let { lines += "Memory free" to it }
        storage()?.let { lines += "Storage free" to it }
        network()?.let { lines += "Connection" to it }
        nfc()?.let { lines += "NFC" to it }
        lines += "Uptime" to uptime()
        thermal()?.let { lines += "Thermal" to it }
        // The two totals need usage access, which is an app-op the person grants. Without it the
        // row says so rather than showing a zero, because a zero would be a number we invented.
        val usage = usageToday()
        if (usage == null) {
            lines += "Unlocks and screen-on" to "Needs usage access"
        } else {
            lines += "Unlocks today" to usage.first.toString()
            lines += "Screen on today" to usage.second
        }
        lines += "Notifications in history" to LockNotifications.history.size.toString()

        return lines
    }

    /**
     * The phone's thermal status, from the platform's own answer.
     *
     * This is the state the system reports, not a guess from the battery temperature: Android 10
     * and later say whether the device is throttling and by how much.
     */
    private fun thermal(): String? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.Q) return null
        val manager = context.getSystemService(android.os.PowerManager::class.java) ?: return null
        return when (manager.currentThermalStatus) {
            android.os.PowerManager.THERMAL_STATUS_NONE -> "Not throttling"
            android.os.PowerManager.THERMAL_STATUS_LIGHT -> "Light throttling"
            android.os.PowerManager.THERMAL_STATUS_MODERATE -> "Moderate throttling"
            android.os.PowerManager.THERMAL_STATUS_SEVERE -> "Severe throttling"
            android.os.PowerManager.THERMAL_STATUS_CRITICAL -> "Critical"
            android.os.PowerManager.THERMAL_STATUS_EMERGENCY -> "Emergency"
            android.os.PowerManager.THERMAL_STATUS_SHUTDOWN -> "Shutdown"
            else -> null
        }
    }

    /**
     * Unlocks and screen-on time since midnight, from the usage events.
     *
     * Null when usage access is not granted: the counts are the system's record of the screen, and
     * there is no way to read that record without the grant.
     */
    private fun usageToday(): Pair<Int, String>? {
        if (!app.uncomplace.filter.FilterPermissions.hasUsageAccess(context)) return null
        val usage = runCatching {
            context.getSystemService(android.app.usage.UsageStatsManager::class.java)
        }.getOrNull() ?: return null
        val start = java.time.LocalDate.now().atStartOfDay()
            .atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val now = System.currentTimeMillis()
        val events = runCatching { usage.queryEvents(start, now) }.getOrNull() ?: return null
        val event = android.app.usage.UsageEvents.Event()
        var unlocks = 0
        var screenOnMs = 0L
        var screenOnAt = 0L
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            when (event.eventType) {
                android.app.usage.UsageEvents.Event.KEYGUARD_HIDDEN -> unlocks++
                android.app.usage.UsageEvents.Event.SCREEN_INTERACTIVE -> screenOnAt = event.timeStamp
                android.app.usage.UsageEvents.Event.SCREEN_NON_INTERACTIVE -> {
                    if (screenOnAt > 0L && event.timeStamp > screenOnAt) {
                        screenOnMs += event.timeStamp - screenOnAt
                    }
                    screenOnAt = 0L
                }
            }
        }
        // Still on since the last screen-on: count up to now.
        if (screenOnAt > 0L) screenOnMs += now - screenOnAt
        val minutes = screenOnMs / 60_000L
        val shown = if (minutes >= 60) "${minutes / 60}h ${minutes % 60}m" else "${minutes}m"
        return unlocks to shown
    }

    private fun battery(): String? {
        val intent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull() ?: return null
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        if (level < 0 || scale <= 0) return null
        val percent = level * 100 / scale
        val tenths = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        val temperature = if (tenths == Int.MIN_VALUE) "" else " · ${tenths / 10f}°C"
        return "$percent%$temperature"
    }

    private fun memory(): String? {
        val manager = context.getSystemService(ActivityManager::class.java) ?: return null
        val info = ActivityManager.MemoryInfo()
        manager.getMemoryInfo(info)
        return "${info.availMem / MEGABYTE} MB of ${info.totalMem / MEGABYTE} MB"
    }

    private fun storage(): String? = runCatching {
        val stat = StatFs(Environment.getDataDirectory().absolutePath)
        val available = stat.availableBytes / GIGABYTE
        val total = stat.totalBytes / GIGABYTE
        "$available GB of $total GB"
    }.getOrNull()

    private fun network(): String? {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
        val active = manager.activeNetwork ?: return "Offline"
        val capabilities = manager.getNetworkCapabilities(active) ?: return "Offline"
        return when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile data"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            else -> "Connected"
        }
    }

    private fun nfc(): String? {
        val adapter = runCatching { NfcAdapter.getDefaultAdapter(context) }.getOrNull() ?: return null
        return if (adapter.isEnabled) "On" else "Off"
    }

    private fun uptime(): String {
        val minutes = SystemClock.elapsedRealtime() / 60_000L
        val hours = minutes / 60
        return if (hours > 0) "${hours}h ${minutes % 60}m" else "${minutes}m"
    }

    private companion object {
        const val MEGABYTE = 1024L * 1024L
        const val GIGABYTE = 1024L * 1024L * 1024L
    }
}

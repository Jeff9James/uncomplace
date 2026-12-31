package app.uncomplace.notify

import android.app.Notification
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import app.uncomplace.lock.toLockNotification
import app.uncomplace.rules.Clock
import app.uncomplace.rules.DeviceState
import app.uncomplace.rules.Engine
import app.uncomplace.rules.NotificationEvent
import app.uncomplace.rules.Orientation
import app.uncomplace.rules.RingerMode
import app.uncomplace.rules.RuleStore
import app.uncomplace.rules.RuntimeState
import java.util.Calendar

/**
 * The notification listener the rules run on.
 *
 * It is the only door Android gives an app to other apps' notifications, and it is off until the
 * user turns it on in system settings: this service is declared in the manifest, and the rules
 * screen shows the switch and opens that page. Nothing here reads anything it is not handed, and
 * nothing leaves the phone.
 */
class RuleService : NotificationListenerService() {

    private lateinit var store: RuleStore
    private lateinit var executor: RuleExecutor
    private var runtime = RuntimeState()
    private val seen = HashSet<String>()
    private val handler = Handler(Looper.getMainLooper())

    /** Whether the user has turned notification access on for this app. */
    companion object {
        @Volatile
        var connected: Boolean = false
            private set

        /**
         * The bound listener, if the system has bound one. The lock panel's cards are cancelled
         * and opened through this, because only the listener that owns a notification may act on
         * it. It is also the app's only notification listener: a second one would mean a second
         * notification-access grant.
         */
        @Volatile
        var instance: RuleService? = null
            private set

        /**
         * Clears every notification the phone is showing, through the one listener the app holds.
         *
         * It is here rather than in the ring because only the bound listener may cancel another
         * app's notification, and this is the app's only listener. Ongoing notifications are left
         * alone by the platform, which is right: a music player's controls are not clutter.
         * False means the listener is not bound, so the ring says so instead of claiming it did it.
         */
        fun clearAll(): Boolean {
            if (!connected) return false
            val listener = instance ?: return false
            return runCatching {
                listener.cancelAllNotifications()
                true
            }.getOrDefault(false)
        }

        fun isEnabled(context: Context): Boolean {
            val flat = android.provider.Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners",
            ) ?: return false
            return flat.contains(context.packageName)
        }
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        store = RuleStore(this)
        executor = RuleExecutor(this, store)
        runtime = store.loadRuntime()
        Channels.ensure(this)
        handler.post(tick)
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        connected = true
        // One listener, several readers: the capsule gets the same stream the rules and the lock
        // panel get, from here, so there is one answer to "what was posted".
        runCatching {
            app.uncomplace.capsule.CapsuleRuntime.onNotificationAccess(this, connected = true)
            activeNotifications?.forEach(app.uncomplace.capsule.CapsuleRuntime::onNotificationPosted)
        }
        runtime = store.loadRuntime()
        // The lock panel's history is fed from here now: one listener sees every notification and
        // hands it to both the rules and the lock screen.
        val lockSettings = app.uncomplace.lock.LockSettingsStore(this)
        app.uncomplace.lock.LockNotifications.attach(this, lockSettings.retentionDays)
        app.uncomplace.lock.LockNotifications.replaceAll(
            runCatching {
                activeNotifications?.mapNotNull {
                    it.toLockNotification(this)
                }
            }.getOrNull().orEmpty(),
        )
    }

    override fun onListenerDisconnected() {
        connected = false
        runCatching {
            app.uncomplace.capsule.CapsuleRuntime.onNotificationAccess(this, connected = false)
        }
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        runCatching { app.uncomplace.capsule.CapsuleRuntime.onNotificationPosted(sbn) }
        recordForLockPanel(sbn)
        if (sbn.packageName == packageName) return
        if (sbn.notification.flags and Notification.FLAG_GROUP_SUMMARY != 0) return
        val event = toEvent(sbn)
        val clock = now()
        val evaluation = Engine.evaluate(event, store.rules, clock, deviceState(), runtime)
        runtime = evaluation.state
        evaluation.decisions.forEach { decision -> executor.apply(decision, sbn, event) }
        // Rules that were looked at and did not fire, so the activity view can say why. "off" is
        // left out: a rule that is switched off is not news about this notification.
        val skips = evaluation.skipped.filterNot { it.why == "off" }
        if (skips.isNotEmpty()) {
            store.recordSkipped(skips.map { app.uncomplace.rules.SkipEntry(clock.now, it.ruleName, it.why) })
        }
        store.saveRuntime(runtime)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        runCatching { app.uncomplace.capsule.CapsuleRuntime.onNotificationRemoved(sbn) }
        runCatching { app.uncomplace.lock.LockNotifications.remove(sbn.key) }
        executor.onRemoved(sbn)
        seen.remove(keyOf(sbn))
    }

    /** The lock panel's history, recorded from the same notifications the rules see. */
    private fun recordForLockPanel(sbn: StatusBarNotification) {
        runCatching {
            val settings = app.uncomplace.lock.LockSettingsStore(this)
            app.uncomplace.lock.LockNotifications.attach(this, settings.retentionDays)
            val entry = sbn.toLockNotification(this) ?: return
            if (entry.packageName in settings.excludedApps) return
            app.uncomplace.lock.LockNotifications.record(this, entry)
        }
    }

    /** Releases batch holds whose window has ended, once a minute. */
    private val tick = object : Runnable {
        override fun run() {
            val clock = now()
            val (due, remaining) = Engine.due(clock, runtime)
            if (due.isNotEmpty()) {
                executor.release(due)
                runtime = remaining
                store.saveRuntime(runtime)
            }
            handler.postDelayed(this, 60_000L)
        }
    }

    private fun keyOf(sbn: StatusBarNotification): String =
        if (sbn.tag.isNullOrEmpty()) "${sbn.packageName}|${sbn.id}" else "${sbn.packageName}|${sbn.id}|${sbn.tag}"

    private fun toEvent(sbn: StatusBarNotification): NotificationEvent {
        val notification = sbn.notification
        val extras = notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = (
            extras.getCharSequence(Notification.EXTRA_TEXT)
                ?: extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            )?.toString().orEmpty()
        val subtext = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString().orEmpty()

        val people = ArrayList<String>()
        // The sender of a messaging notification, as the app hands it over: a list of Person
        // objects on newer Android, plain strings on older. This is what a per-contact rule
        // matches on, together with the title.
        runCatching {
            extras.getParcelableArrayList<android.app.Person>(Notification.EXTRA_PEOPLE_LIST)
                ?.forEach { person -> person.name?.toString()?.let { people += it } }
        }
        extras.getCharSequenceArray(Notification.EXTRA_PEOPLE)?.forEach { person ->
            if (!person.isNullOrBlank()) people += person.toString()
        }

        val key = keyOf(sbn)
        val isUpdate = !seen.add(key)
        val appLabel = runCatching {
            val info = packageManager.getApplicationInfo(sbn.packageName, 0)
            packageManager.getApplicationLabel(info).toString()
        }.getOrDefault(sbn.packageName)

        val actions = notification.actions.orEmpty()
        // "Is urgent" is the app's own claim: on Android that is a high or max importance
        // notification, so it is read from the notification's priority rather than judged here.
        val urgent = notification.priority >= Notification.PRIORITY_HIGH
        // A countdown, when the notification carries one. Android's chronometer extras say when it
        // ends; a notification without them has no timer, which is different from a timer at zero.
        val timerMs = runCatching {
            // Android's countdown is a boolean flag plus the moment it ends, which lives in
            // EXTRA_SHOW_WHEN. Reading the flag as a number is what a first pass gets wrong.
            val counting = extras.getBoolean("android.chronometerCountDown", false)
            val endsAt = extras.getLong(Notification.EXTRA_SHOW_WHEN, 0L)
            if (!counting || endsAt <= 0L) null
            else (endsAt - System.currentTimeMillis()).coerceAtLeast(0L)
        }.getOrNull()
        return NotificationEvent(
            packageName = sbn.packageName,
            appLabel = appLabel,
            id = sbn.id,
            tag = sbn.tag,
            title = title,
            text = text,
            subtext = subtext,
            people = people.distinct(),
            category = notification.category,
            ongoing = sbn.isOngoing,
            clearable = sbn.isClearable,
            urgent = urgent,
            timerMs = timerMs,
            groupSummary = notification.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            hasReply = actions.any { it.remoteInputs?.isNotEmpty() == true },
            actionCount = actions.size,
            postedAt = sbn.postTime,
            isUpdate = isUpdate,
            groupKey = sbn.groupKey ?: "",
        )
    }

    private fun now(): Clock {
        val calendar = Calendar.getInstance()
        val minute = calendar.get(Calendar.HOUR_OF_DAY) * 60 + calendar.get(Calendar.MINUTE)
        // Calendar's Sunday is 1; ISO's is 7.
        val isoDay = when (calendar.get(Calendar.DAY_OF_WEEK)) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            else -> 7
        }
        return Clock(now = System.currentTimeMillis(), minuteOfDay = minute, dayOfWeek = isoDay)
    }

    private fun deviceState(): DeviceState {
        val power = getSystemService(PowerManager::class.java)
        val audio = getSystemService(AudioManager::class.java)
        val notifications = getSystemService(android.app.NotificationManager::class.java)

        val battery = runCatching {
            val intent = registerReceiver(null, android.content.IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
            val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
            val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
            val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                status == BatteryManager.BATTERY_STATUS_FULL
            (level * 100 / scale) to charging
        }.getOrDefault(100 to false)

        val ringer = when (audio?.ringerMode) {
            AudioManager.RINGER_MODE_SILENT -> RingerMode.Silent
            AudioManager.RINGER_MODE_VIBRATE -> RingerMode.Vibrate
            else -> RingerMode.Sound
        }
        val dnd = notifications?.currentInterruptionFilter?.let {
            it != android.app.NotificationManager.INTERRUPTION_FILTER_ALL
        } ?: false
        val landscape = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

        // Wi-Fi, Bluetooth and the last fix. Each one can be unreadable rather than simply absent,
        // and the two are not the same: "not on the office Wi-Fi" is a fact, "the name could not be
        // read" is not. An unreadable state is reported as unknown and never satisfies a condition.
        val wifi: Pair<String?, Boolean> = runCatching<Pair<String?, Boolean>> {
            val connectivity = getSystemService(android.net.ConnectivityManager::class.java)
            val capabilities = connectivity?.getNetworkCapabilities(connectivity.activeNetwork)
            if (capabilities?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true) {
                val info = capabilities.transportInfo as? android.net.wifi.WifiInfo
                val ssid = info?.ssid
                    ?.takeIf { it.isNotBlank() && it != "<unknown ssid>" }
                ssid to true
            } else {
                null to true
            }
        }.getOrDefault(null to true)

        val bluetooth: Pair<List<String>, Boolean> = runCatching<Pair<List<String>, Boolean>> {
            val manager = getSystemService(android.bluetooth.BluetoothManager::class.java)
            val adapter = manager?.adapter
            when {
                adapter == null || !adapter.isEnabled -> emptyList<String>() to true
                checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) !=
                    android.content.pm.PackageManager.PERMISSION_GRANTED ->
                    emptyList<String>() to false
                // The devices connected right now, not the bonded list: a paired headset in a drawer
                // is not a reason to mute anything. The profile manager needs BLUETOOTH_CONNECT,
                // which is the permission checked just above.
                else -> {
                    val connected = manager.getConnectedDevices(android.bluetooth.BluetoothProfile.GATT) +
                        manager.getConnectedDevices(android.bluetooth.BluetoothProfile.GATT_SERVER)
                    connected.mapNotNull { it.name }.distinct().toList() to true
                }
            }
        }.getOrDefault(emptyList<String>() to false)

        val fix: Pair<Double, Double>? = runCatching<Pair<Double, Double>?> {
            val fine = checkSelfPermission(android.Manifest.permission.ACCESS_FINE_LOCATION) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            val coarse = checkSelfPermission(android.Manifest.permission.ACCESS_COARSE_LOCATION) ==
                android.content.pm.PackageManager.PERMISSION_GRANTED
            if (!fine && !coarse) {
                null
            } else {
                val manager = getSystemService(android.location.LocationManager::class.java)
                val last = manager?.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                    ?: manager?.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
                last?.let { it.latitude to it.longitude }
            }
        }.getOrNull()

        return DeviceState(
            wifiSsid = wifi.first,
            wifiKnown = wifi.second,
            bluetoothNames = bluetooth.first,
            bluetoothKnown = bluetooth.second,
            latitude = fix?.first,
            longitude = fix?.second,
            screenOn = power?.isInteractive ?: true,
            dnd = dnd,
            ringer = ringer,
            charging = battery.second,
            battery = battery.first,
            headphones = audio?.isWiredHeadsetOn == true,
            mediaPlaying = audio?.isMusicActive == true,
            orientation = if (landscape) Orientation.Landscape else Orientation.Portrait,
        )
    }
}

/** Puts back the notifications a rule kept across a restart. */
class BootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED) return
        runCatching { RuleExecutor(context, RuleStore(context)).restoreAfterReboot() }
    }
}

package app.uncomplace.json

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import android.os.StatFs
import android.text.format.DateFormat
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * Reads the phone, once per draw, for the values a JSON document is allowed to show.
 *
 * Every number a document can display is produced here from a system service, which is the whole
 * reason the binding list is closed: there is no path from a document to a number this class did
 * not read.
 */
/**
 * The readings that come from a sensor or a fix rather than from a system service that answers on
 * demand. [None] is what a document without the capability gets: null fields, and bindings that
 * draw empty rather than a zero the phone did not measure.
 */
data class LiveReadings(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracyM: Float? = null,
    val steps: Int? = null,
    val acceleration: Float? = null,
    val lightLux: Float? = null,
    val nextEvent: String? = null,
) {
    companion object {
        val None = LiveReadings()
    }
}

class FactsReader(private val context: Context) {

    fun read(
        appsCount: Int,
        state: Map<String, String> = emptyMap(),
        live: LiveReadings = LiveReadings.None,
    ): Facts {
        val now = LocalDateTime.now()
        val battery = battery()
        val storage = storage()
        return Facts(
            time = now.format(DateTimeFormatter.ofPattern(if (is24Hour()) "HH:mm" else "h:mm")),
            date = now.format(DateTimeFormatter.ofPattern("EEEE d MMMM")),
            dateShort = now.format(DateTimeFormatter.ofPattern("EEE d MMM")),
            day = now.format(DateTimeFormatter.ofPattern("EEEE")),
            batteryLevel = battery.first,
            batteryCharging = battery.second,
            storageFreeGb = storage.first,
            storageUsedPercent = storage.second,
            networkType = networkType(),
            appsCount = appsCount,
            deviceModel = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidApi = Build.VERSION.SDK_INT,
            latitude = live.latitude,
            longitude = live.longitude,
            locationAccuracyM = live.accuracyM,
            steps = live.steps,
            acceleration = live.acceleration,
            lightLux = live.lightLux,
            nextEvent = live.nextEvent,
            state = state,
        )
    }

    private fun is24Hour(): Boolean = DateFormat.is24HourFormat(context)

    private fun battery(): Pair<Int, Boolean> {
        val intent = runCatching {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else 0
        val status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        return percent.coerceIn(0, 100) to charging
    }

    private fun storage(): Pair<Double, Int> = runCatching {
        val stat = StatFs(context.filesDir.absolutePath)
        val free = stat.availableBytes
        val total = stat.totalBytes
        val freeGb = free.toDouble() / (1024.0 * 1024.0 * 1024.0)
        val usedPercent = if (total > 0) (((total - free) * 100) / total).toInt() else 0
        freeGb to usedPercent.coerceIn(0, 100)
    }.getOrDefault(0.0 to 0)

    /**
     * The next thing on the phone's calendar, as one line: the title and when it starts.
     *
     * Read through CalendarContract, which is the same table the calendar app reads. No grant, no
     * line; the binding draws empty rather than inventing an event.
     */
    fun nextEvent(): String? = runCatching {
        if (androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.READ_CALENDAR,
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            return null
        }
        val now = System.currentTimeMillis()
        val projection = arrayOf(
            CalendarContract.Instances.TITLE,
            CalendarContract.Instances.BEGIN,
        )
        val cursor = context.contentResolver.query(
            CalendarContract.Instances.CONTENT_URI.buildUpon()
                .appendPath(now.toString())
                .appendPath((now + 7L * 24 * 60 * 60 * 1000).toString())
                .build(),
            projection,
            null,
            null,
            CalendarContract.Instances.BEGIN + " ASC",
        ) ?: return null
        cursor.use {
            if (!it.moveToFirst()) return null
            val title = it.getString(0) ?: return null
            val begin = it.getLong(1)
            val whenText = java.text.SimpleDateFormat("EEE d MMM, HH:mm", java.util.Locale.getDefault())
                .format(java.util.Date(begin))
            title + " \u00b7 " + whenText
        }
    }.getOrNull()

    private fun networkType(): String = runCatching {
        val manager = context.getSystemService(ConnectivityManager::class.java) ?: return "Offline"
        val active = manager.activeNetwork ?: return "Offline"
        val capabilities = manager.getNetworkCapabilities(active) ?: return "Offline"
        when {
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Mobile"
            capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
            else -> "Offline"
        }
    }.getOrDefault("Offline")
}

package app.uncomplace.ui.panel

import android.app.AlarmManager
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/**
 * What the instrument panel is allowed to print.
 *
 * Every field is read from the system at the moment it is shown: nothing is invented and nothing
 * is a placeholder. That is why there is no notification count (a launcher cannot read another
 * app's notifications) and no signal strength (it needs a phone-state permission this app does
 * not ask for), while the battery, memory, storage, network type, next alarm, uptime and app count
 * all are things the launcher genuinely knows.
 */
data class PanelReadings(
    val batteryPercent: Int? = null,
    val charging: Boolean = false,
    val memoryUsedBytes: Long? = null,
    val memoryTotalBytes: Long? = null,
    val storageUsedBytes: Long? = null,
    val storageTotalBytes: Long? = null,
    val network: String? = null,
    val nextAlarm: String? = null,
    val uptime: String = "00:00:00",
    val appCount: Int = 0,
) {
    val memoryFraction: Float?
        get() {
            val total = memoryTotalBytes ?: return null
            val used = memoryUsedBytes ?: return null
            return if (total <= 0L) null else (used.toFloat() / total).coerceIn(0f, 1f)
        }

    val storageFraction: Float?
        get() {
            val total = storageTotalBytes ?: return null
            val used = storageUsedBytes ?: return null
            return if (total <= 0L) null else (used.toFloat() / total).coerceIn(0f, 1f)
        }
}

/** Reads the panel's instruments once, and again every few seconds while it is on screen. */
@Composable
fun rememberPanelReadings(appCount: Int): State<PanelReadings> {
    val context = LocalContext.current
    return produceState(initialValue = PanelReadings(appCount = appCount), appCount) {
        while (true) {
            value = readPanelReadings(context, appCount)
            delay(REFRESH_MS)
        }
    }
}

private fun readPanelReadings(context: Context, appCount: Int): PanelReadings {
    val battery = runCatching { readBattery(context) }.getOrNull()
    val memory = runCatching { readMemory(context) }.getOrNull()
    val storage = runCatching { readStorage() }.getOrNull()
    return PanelReadings(
        batteryPercent = battery?.first,
        charging = battery?.second ?: false,
        memoryUsedBytes = memory?.first,
        memoryTotalBytes = memory?.second,
        storageUsedBytes = storage?.first,
        storageTotalBytes = storage?.second,
        network = runCatching { readNetwork(context) }.getOrNull(),
        nextAlarm = runCatching { readNextAlarm(context) }.getOrNull(),
        uptime = formatUptime(SystemClock.elapsedRealtime()),
        appCount = appCount,
    )
}

private fun readBattery(context: Context): Pair<Int?, Boolean> {
    val manager = context.getSystemService(BatteryManager::class.java)
    val capacity = manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
        ?.takeIf { it in 0..100 }
    val status = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        ?.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
    val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
        status == BatteryManager.BATTERY_STATUS_FULL
    return capacity to charging
}

private fun readMemory(context: Context): Pair<Long, Long>? {
    val info = ActivityManager.MemoryInfo()
    context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info)
    if (info.totalMem <= 0L) return null
    return (info.totalMem - info.availMem) to info.totalMem
}

private fun readStorage(): Pair<Long, Long>? {
    val stat = StatFs(Environment.getDataDirectory().absolutePath)
    val total = stat.blockCountLong * stat.blockSizeLong
    if (total <= 0L) return null
    val free = stat.availableBlocksLong * stat.blockSizeLong
    return (total - free) to total
}

private fun readNetwork(context: Context): String? {
    val manager = context.getSystemService(ConnectivityManager::class.java) ?: return null
    val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return "OFFLINE"
    return when {
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "WIFI"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "MOBILE"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "LAN"
        capabilities.hasTransport(NetworkCapabilities.TRANSPORT_VPN) -> "VPN"
        else -> "OFFLINE"
    }
}

private fun readNextAlarm(context: Context): String? {
    val manager = context.getSystemService(AlarmManager::class.java) ?: return null
    val alarm = manager.nextAlarmClock ?: return null
    val time = Instant.ofEpochMilli(alarm.triggerTime).atZone(ZoneId.systemDefault())
    return time.format(DateTimeFormatter.ofPattern("HH:mm"))
}

private fun formatUptime(millis: Long): String {
    val seconds = millis / 1000
    return "%02d:%02d:%02d".format(seconds / 3600, (seconds % 3600) / 60, seconds % 60)
}

/** Gigabytes with one decimal, the way a storage figure is read. */
fun bytesToGb(bytes: Long?): String? =
    bytes?.takeIf { it > 0L }?.let { "%.1f".format(it / 1024.0 / 1024.0 / 1024.0) }

/** A percentage from a fraction, for the readout beside a bar. */
fun percent(fraction: Float?): String? = fraction?.let { "${(it * 100).roundToInt()}%" }

private const val REFRESH_MS = 4_000L

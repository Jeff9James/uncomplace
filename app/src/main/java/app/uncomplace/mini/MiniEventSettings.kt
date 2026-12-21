package app.uncomplace.mini

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Which mini events are allowed to appear.
 *
 * One switch per kind, on by default: these are the events the feature exists for, and a person
 * who turns one off is subtracting, not opting in. Kept in its own store, in the shape the
 * capsule's own settings store uses, so a settings page can hold six switches without either
 * store having to know about the other.
 *
 * The switches are read by [MiniEventRuntime] both when it decides whether to listen at all and
 * when it decides whether to show what it heard, because a kind can be switched off while it is
 * running.
 */
class MiniEventSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var showVolume by mutableStateOf(prefs.getBoolean(KEY_VOLUME, true))
        private set

    var showChargingComplete by mutableStateOf(prefs.getBoolean(KEY_CHARGING_COMPLETE, true))
        private set

    var showBatteryTemperature by mutableStateOf(prefs.getBoolean(KEY_BATTERY_TEMPERATURE, true))
        private set

    var showUsb by mutableStateOf(prefs.getBoolean(KEY_USB, true))
        private set

    var showBluetooth by mutableStateOf(prefs.getBoolean(KEY_BLUETOOTH, true))
        private set

    var showWifi by mutableStateOf(prefs.getBoolean(KEY_WIFI, true))
        private set

    /** Whether a kind may appear. Read at the moment the notice would be posted. */
    fun shows(kind: MiniEventKind): Boolean = when (kind) {
        MiniEventKind.Volume -> showVolume
        MiniEventKind.ChargingComplete -> showChargingComplete
        MiniEventKind.BatteryTemperature -> showBatteryTemperature
        MiniEventKind.Usb -> showUsb
        MiniEventKind.Bluetooth -> showBluetooth
        MiniEventKind.Wifi -> showWifi
    }

    fun updateShowVolume(value: Boolean) = persist(KEY_VOLUME, value) { showVolume = value }

    fun updateShowChargingComplete(value: Boolean) =
        persist(KEY_CHARGING_COMPLETE, value) { showChargingComplete = value }

    fun updateShowBatteryTemperature(value: Boolean) =
        persist(KEY_BATTERY_TEMPERATURE, value) { showBatteryTemperature = value }

    fun updateShowUsb(value: Boolean) = persist(KEY_USB, value) { showUsb = value }

    fun updateShowBluetooth(value: Boolean) = persist(KEY_BLUETOOTH, value) { showBluetooth = value }

    fun updateShowWifi(value: Boolean) = persist(KEY_WIFI, value) { showWifi = value }

    private fun persist(key: String, value: Boolean, apply: () -> Unit) {
        apply()
        prefs.edit().putBoolean(key, value).apply()
    }

    private companion object {
        const val PREFS = "uncomplace.miniEvents"
        const val KEY_VOLUME = "showVolume"
        const val KEY_CHARGING_COMPLETE = "showChargingComplete"
        const val KEY_BATTERY_TEMPERATURE = "showBatteryTemperature"
        const val KEY_USB = "showUsb"
        const val KEY_BLUETOOTH = "showBluetooth"
        const val KEY_WIFI = "showWifi"
    }
}

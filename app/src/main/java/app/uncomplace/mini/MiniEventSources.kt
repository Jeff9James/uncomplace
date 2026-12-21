package app.uncomplace.mini

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Build
import android.os.Parcelable
import androidx.core.content.ContextCompat

/**
 * One system signal and the rule that reads it. [start] registers, [stop] unregisters, and both
 * are safe to call twice.
 *
 * Every source here is a broadcast or a callback the phone actually sends. None of them polls:
 * a mini event that arrived on a timer would be a guess about the past.
 */
interface MiniEventSource {
    fun start()
    fun stop()
}

/**
 * Volume: the ringer mode changing, and the media stream's level moving.
 *
 * The mode comes from `RINGER_MODE_CHANGED_ACTION`, which is public API. The level comes from
 * `android.media.VOLUME_CHANGED_ACTION`, which the system sends but does not publish a constant
 * for, so the action and its two extras are spelled out below. Both are read-only: nothing here
 * changes the volume.
 */
class VolumeSource(
    private val context: Context,
    private val onSignal: (MiniEventSignal) -> Unit,
) : MiniEventSource {

    private val audio: AudioManager? = context.getSystemService(AudioManager::class.java)
    private val rule = VolumeRule()
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context?, intent: Intent?) {
            val data = intent ?: return
            when (data.action) {
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = data.getIntExtra(AudioManager.EXTRA_RINGER_MODE, -1)
                    if (mode >= 0) rule.ringerMode(mode)?.let(onSignal)
                }

                ACTION_VOLUME_CHANGED -> {
                    val stream = data.getIntExtra(EXTRA_VOLUME_STREAM_TYPE, -1)
                    val level = data.getIntExtra(EXTRA_VOLUME_STREAM_VALUE, -1)
                    val max = if (stream >= 0) audio?.getStreamMaxVolume(stream) ?: -1 else -1
                    if (stream >= 0 && level >= 0) {
                        rule.streamVolume(stream, level, max)?.let(onSignal)
                    }
                }
            }
        }
    }

    override fun start() {
        if (registered) return
        registered = true
        runCatching { audio?.ringerMode }.getOrNull()?.let(rule::seed)
        val filter = IntentFilter().apply {
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(ACTION_VOLUME_CHANGED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun stop() {
        if (!registered) return
        registered = false
        runCatching { context.unregisterReceiver(receiver) }
    }

    private companion object {
        const val ACTION_VOLUME_CHANGED = "android.media.VOLUME_CHANGED_ACTION"
        const val EXTRA_VOLUME_STREAM_TYPE = "android.media.EXTRA_VOLUME_STREAM_TYPE"
        const val EXTRA_VOLUME_STREAM_VALUE = "android.media.EXTRA_VOLUME_STREAM_VALUE"
    }
}

/**
 * Battery: "charging complete" and the battery's temperature.
 *
 * Both ride on `ACTION_BATTERY_CHANGED`, the one broadcast Android sends whenever the battery
 * state moves. It is sticky, so the state the phone is in at start is read from it directly
 * instead of being assumed, which is what keeps a phone that boots at 100% from announcing itself
 * as charging complete the moment the app starts.
 */
class BatterySource(
    private val context: Context,
    private val onSignal: (MiniEventSignal) -> Unit,
) : MiniEventSource {

    private val charging = ChargingRule()
    private val temperature = TemperatureRule()
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context?, intent: Intent?) {
            read(intent)
        }
    }

    private fun read(intent: Intent?) {
        val data = intent ?: return
        val status = data.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = data.getIntExtra(BatteryManager.EXTRA_PLUGGED, ChargingRule.PLUGGED_NONE)
        val level = data.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = data.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) level * 100 / scale else -1
        if (percent >= 0) charging.battery(status, plugged, percent)?.let(onSignal)

        val tenths = data.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE)
        if (tenths != Int.MIN_VALUE) {
            temperature.temperature(tenths / 10f, System.currentTimeMillis())?.let(onSignal)
        }
    }

    override fun start() {
        if (registered) return
        registered = true
        // Seed from the sticky broadcast: the reading now is the baseline, not news.
        val now = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val tenths = now?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        if (tenths != Int.MIN_VALUE) temperature.seed(tenths / 10f)

        ContextCompat.registerReceiver(
            context,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    override fun stop() {
        if (!registered) return
        registered = false
        runCatching { context.unregisterReceiver(receiver) }
    }
}

/**
 * USB: a device attached, and removed.
 *
 * `ACTION_UMS_CONNECTED` is the broadcast most code reaches for and it has not been sent since
 * Android 4: mass storage is not how a modern phone presents a USB stick. `ACTION_USB_DEVICE_ATTACHED`
 * is the real one, and it arrives before the storage volume mounts, which is the moment worth
 * showing.
 *
 * The media-mounted broadcast is deliberately not used: it cannot tell a USB stick from an SD
 * card, and it arrives a second after the attach, so it would be either wrong or a duplicate.
 */
class UsbSource(
    private val context: Context,
    private val onSignal: (MiniEventSignal) -> Unit,
) : MiniEventSource {

    private val rule = ConnectionRule(MiniEventKind.Usb, debounceMillis = 2_000L)
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context?, intent: Intent?) {
            val data = intent ?: return
            val device: UsbDevice? = data.parcelable(UsbManager.EXTRA_DEVICE)
            val name = runCatching {
                device?.productName ?: device?.manufacturerName.orEmpty()
            }.getOrDefault("")
            when (data.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED ->
                    rule.changed(true, name, System.currentTimeMillis())?.let(onSignal)

                UsbManager.ACTION_USB_DEVICE_DETACHED ->
                    rule.changed(false, name, System.currentTimeMillis())?.let(onSignal)
            }
        }
    }

    override fun start() {
        if (registered) return
        registered = true
        val manager = context.getSystemService(UsbManager::class.java)
        rule.seed(manager?.deviceList?.isNotEmpty() == true)
        val filter = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun stop() {
        if (!registered) return
        registered = false
        runCatching { context.unregisterReceiver(receiver) }
    }
}

/**
 * Bluetooth: a device's ACL link coming up or going down.
 *
 * `ACTION_ACL_CONNECTED` is the link a headset, a speaker or a car kit opens, so this covers the
 * devices a person notices. A Bluetooth LE peripheral that never opens an ACL link (a watch
 * talking to its own app) does not announce itself, and that is stated in the record rather than
 * papered over with a scan.
 *
 * Reading the device's name needs `BLUETOOTH_CONNECT` from Android 12; without it the notice
 * still fires and says "A Bluetooth device", because a nameless notice beats a silent one.
 */
class BluetoothSource(
    private val context: Context,
    private val onSignal: (MiniEventSignal) -> Unit,
) : MiniEventSource {

    private val rule = ConnectionRule(MiniEventKind.Bluetooth)
    private var registered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(receiverContext: Context?, intent: Intent?) {
            val data = intent ?: return
            val device: BluetoothDevice? = data.parcelable(BluetoothDevice.EXTRA_DEVICE)
            val name = nameOf(device)
            val connected = when (data.action) {
                BluetoothDevice.ACTION_ACL_CONNECTED -> true
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> false
                else -> return
            }
            rule.changed(connected, name, System.currentTimeMillis())?.let(onSignal)
        }
    }

    private fun nameOf(device: BluetoothDevice?): String {
        if (device == null) return ""
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
            context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            return ""
        }
        return runCatching { device.name.orEmpty() }.getOrDefault("")
    }

    override fun start() {
        if (registered) return
        registered = true
        val filter = IntentFilter().apply {
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        ContextCompat.registerReceiver(context, receiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun stop() {
        if (!registered) return
        registered = false
        runCatching { context.unregisterReceiver(receiver) }
    }
}

/**
 * Wi-Fi: the network arriving and going.
 *
 * A network callback, not the Wi-Fi state broadcast: `NETWORK_STATE_CHANGED_ACTION` reports what
 * Wi-Fi is doing (scanning, authenticating, obtaining an address) and would fire a notice at each
 * step, while a callback reports the one thing a person cares about, which is whether they are on
 * the network.
 *
 * The network's name needs location access on Android 8.1 and later, and the app asks for
 * coarse location only. Without the finer grant the notice still fires and says "Wi-Fi
 * connected"; it does not ask for a permission it has no other use for.
 */
class WifiSource(
    private val context: Context,
    private val onSignal: (MiniEventSignal) -> Unit,
) : MiniEventSource {

    private val rule = ConnectionRule(MiniEventKind.Wifi)
    private val connectivity: ConnectivityManager? =
        context.getSystemService(ConnectivityManager::class.java)
    private val wifi: WifiManager? = context.getSystemService(WifiManager::class.java)
    private var registered = false

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            if (!registered) return
            rule.changed(true, ssid(), System.currentTimeMillis())?.let(onSignal)
        }

        override fun onLost(network: Network) {
            // Unregistering the callback is itself a "lost": only a real one is news.
            if (!registered) return
            rule.changed(false, "", System.currentTimeMillis())?.let(onSignal)
        }
    }

    private fun ssid(): String {
        val info = runCatching { wifi?.connectionInfo }.getOrNull() ?: return ""
        val raw = info.ssid.orEmpty()
        if (raw.isBlank() || raw == WifiManager.UNKNOWN_SSID) return ""
        return raw.removeSurrounding("\"")
    }

    private fun onWifiNow(): Boolean {
        val manager = connectivity ?: return false
        val active = manager.activeNetwork ?: return false
        val capabilities = manager.getNetworkCapabilities(active) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    override fun start() {
        if (registered) return
        registered = true
        rule.seed(onWifiNow())
        val request = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .build()
        runCatching { connectivity?.registerNetworkCallback(request, callback) }
    }

    override fun stop() {
        if (!registered) return
        registered = false
        runCatching { connectivity?.unregisterNetworkCallback(callback) }
    }
}

/** A parcelable extra, on both sides of the Android 13 signature change. */
private inline fun <reified T : Parcelable> Intent.parcelable(key: String): T? =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        getParcelableExtra(key, T::class.java)
    } else {
        @Suppress("DEPRECATION")
        getParcelableExtra(key) as? T
    }

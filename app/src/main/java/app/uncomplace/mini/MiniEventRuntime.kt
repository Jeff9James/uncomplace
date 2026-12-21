package app.uncomplace.mini

import android.content.Context
import android.os.Handler
import android.os.Looper

/**
 * The one thing a host starts.
 *
 * A host is any component that lives long enough to hear a broadcast: the launcher's own process
 * today, the capsule's foreground service once the capsule is on main. [start] is idempotent, so
 * both can call it without knowing about each other, and [stop] is what a host calls when it goes
 * away.
 *
 * What it does not do: run a service of its own. The capsule already runs a foreground service,
 * and a second permanent notification for six short notices would be a worse phone.
 */
object MiniEventRuntime {

    private val lock = Any()
    private val main = Handler(Looper.getMainLooper())

    private var sources: List<MiniEventSource> = emptyList()
    private var appContext: Context? = null
    private var store: MiniEventSettings? = null

    fun start(context: Context) {
        synchronized(lock) {
            if (sources.isNotEmpty()) return
            val app = context.applicationContext
            appContext = app
            val settings = store ?: MiniEventSettings(app).also { store = it }
            // A switched-off kind is not listened for at all, so the phone does no work for a
            // notice nobody asked to see.
            sources = buildList {
                if (settings.showVolume) add(VolumeSource(app, ::publish))
                if (settings.showChargingComplete || settings.showBatteryTemperature) {
                    add(BatterySource(app, ::publish))
                }
                if (settings.showUsb) add(UsbSource(app, ::publish))
                if (settings.showBluetooth) add(BluetoothSource(app, ::publish))
                if (settings.showWifi) add(WifiSource(app, ::publish))
            }
            sources.forEach { source -> runCatching { source.start() } }
        }
    }

    fun stop() {
        synchronized(lock) {
            sources.forEach { source -> runCatching { source.stop() } }
            sources = emptyList()
            MiniEventCenter.clear()
        }
    }

    fun isRunning(): Boolean = sources.isNotEmpty()

    /** Called after a settings change, so a kind that was just switched on starts listening. */
    fun restart(context: Context) {
        stop()
        start(context)
    }

    private fun publish(signal: MiniEventSignal) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            deliver(signal)
        } else {
            // A network callback arrives on a binder thread; Compose state and the notice's own
            // timer both belong on the main thread.
            main.post { deliver(signal) }
        }
    }

    private fun deliver(signal: MiniEventSignal) {
        val app = appContext ?: return
        val settings = store ?: return
        if (!settings.shows(signal.kind)) return
        val words = MiniEventText.describe(app, signal)
        MiniEventCenter.post(
            kind = signal.kind,
            title = words.title,
            detail = words.detail,
            progress = words.progress,
            shownForMillis = words.shownForMillis,
        )
    }
}

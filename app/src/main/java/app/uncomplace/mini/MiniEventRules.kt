package app.uncomplace.mini

/**
 * What a mini event is, and the rules that decide when one happens.
 *
 * A mini event is short-lived status that appears in the capsule and goes away by itself. Every
 * rule below is fed by something the phone actually reports - a broadcast or a callback - and
 * never by a timer: a notice that guessed would be a notice that lied.
 *
 * Nothing in this file imports Android, so every rule here is exercised by a JVM test
 * (`MiniEventRulesTest`). The Android half, which broadcast or callback carries the fact, is
 * `MiniEventSources.kt`.
 */
enum class MiniEventKind(val id: String) {
    Volume("volume"),
    ChargingComplete("chargingComplete"),
    BatteryTemperature("batteryTemperature"),
    Usb("usb"),
    Bluetooth("bluetooth"),
    Wifi("wifi"),
}

/** What kind of news about [MiniEventKind] this is. */
enum class MiniEventVariant {
    Silent,
    Vibrate,
    Sound,
    Level,
    Complete,
    Hot,
    Cool,
    Connected,
    Disconnected,
}

/**
 * One fact a rule decided is worth showing, before it has words.
 *
 * [number] is a percentage for volume and battery, and tenths of a degree Celsius for the battery
 * temperature, because that is the unit Android reports it in.
 */
data class MiniEventSignal(
    val kind: MiniEventKind,
    val variant: MiniEventVariant,
    val number: Int? = null,
    val label: String = "",
)

/** Ringer modes, numbered as [android.media.AudioManager] numbers them. */
object Ringer {
    const val SILENT = 0
    const val VIBRATE = 1
    const val NORMAL = 2
}

/** The one stream the volume notice reads: the media stream, as AudioManager numbers it. */
const val MEDIA_STREAM = 3

/**
 * The volume mode indicator. Two things report volume, and both are real: the ringer mode
 * changing (silent, vibrate, sound) and the media stream's level changing while the volume keys
 * are held. The mode is the headline; the level is the bar under it.
 */
class VolumeRule {

    private var lastMode: Int? = null
    private var lastPercent: Int? = null

    /** Start from the mode the phone is in now, so the first change is measured from it. */
    fun seed(mode: Int) {
        lastMode = mode
    }

    fun ringerMode(mode: Int): MiniEventSignal? {
        if (lastMode == mode) return null
        lastMode = mode
        val variant = when (mode) {
            Ringer.SILENT -> MiniEventVariant.Silent
            Ringer.VIBRATE -> MiniEventVariant.Vibrate
            else -> MiniEventVariant.Sound
        }
        return MiniEventSignal(MiniEventKind.Volume, variant)
    }

    fun streamVolume(stream: Int, level: Int, max: Int): MiniEventSignal? {
        if (stream != MEDIA_STREAM) return null
        val percent = percentOf(level, max)
        if (percent == lastPercent) return null
        lastPercent = percent
        return MiniEventSignal(MiniEventKind.Volume, MiniEventVariant.Level, number = percent)
    }
}

/**
 * "Charging complete".
 *
 * Two ways a phone reports a full battery, because they are not the same on every device: the
 * status turns [STATUS_FULL], or the level reaches 100 while something is still plugged in and the
 * phone is not discharging. Announced once per plug-in: the flag resets when the cable comes out,
 * so the next charge ends with its own notice.
 */
class ChargingRule {

    private var announced = false

    fun battery(status: Int, plugged: Int, percent: Int): MiniEventSignal? {
        if (plugged == PLUGGED_NONE) {
            announced = false
            return null
        }
        if (announced) return null
        val full = status == STATUS_FULL || (percent >= 100 && status != STATUS_DISCHARGING)
        if (!full) return null
        announced = true
        return MiniEventSignal(
            MiniEventKind.ChargingComplete,
            MiniEventVariant.Complete,
            number = percent,
        )
    }

    companion object {
        /** BatteryManager.BATTERY_PLUGGED_* is 0 when nothing is plugged in. */
        const val PLUGGED_NONE = 0

        /** BatteryManager.BATTERY_STATUS_DISCHARGING and BATTERY_STATUS_FULL. */
        const val STATUS_DISCHARGING = 3
        const val STATUS_FULL = 5
    }
}

/**
 * Battery temperature. One notice when the battery gets warm, one when it comes back down.
 *
 * The gap between [HOT_CELSIUS] and [COOL_CELSIUS] is deliberate: a single threshold makes a phone
 * sitting at 40 degrees announce itself every time the reading moves a tenth of a degree.
 */
class TemperatureRule(
    private val hotCelsius: Float = HOT_CELSIUS,
    private val coolCelsius: Float = COOL_CELSIUS,
    private val repeatMillis: Long = HOT_REPEAT_MILLIS,
) {

    private var hot = false
    private var lastHotAt = 0L

    /** Start from the reading the phone gives now, without announcing it. */
    fun seed(celsius: Float) {
        hot = celsius >= hotCelsius
    }

    fun temperature(celsius: Float, nowMillis: Long): MiniEventSignal? {
        val tenths = Math.round(celsius * 10f)
        if (!hot && celsius >= hotCelsius) {
            hot = true
            lastHotAt = nowMillis
            return MiniEventSignal(MiniEventKind.BatteryTemperature, MiniEventVariant.Hot, number = tenths)
        }
        if (hot && celsius <= coolCelsius) {
            hot = false
            return MiniEventSignal(MiniEventKind.BatteryTemperature, MiniEventVariant.Cool, number = tenths)
        }
        // A phone held at 41 degrees is still warm an hour later; it says so again, and no more
        // often than this.
        if (hot && nowMillis - lastHotAt >= repeatMillis) {
            lastHotAt = nowMillis
            return MiniEventSignal(MiniEventKind.BatteryTemperature, MiniEventVariant.Hot, number = tenths)
        }
        return null
    }

    companion object {
        /** Warm enough to be worth saying. Battery health advice starts around 40 degrees. */
        const val HOT_CELSIUS = 40f
        const val COOL_CELSIUS = 38f
        const val HOT_REPEAT_MILLIS = 10 * 60 * 1000L
    }
}

/**
 * A device connecting or disconnecting: USB, Bluetooth, Wi-Fi. One rule, because the shape of the
 * news is the same and only the words differ.
 *
 * [debounceMillis] exists because these connections flap: a Bluetooth headset re-pairs by itself,
 * a Wi-Fi network re-associates after a roam, and a USB stick is attached a moment before its
 * storage mounts. Two state changes inside the window are one event, and the last state wins.
 */
class ConnectionRule(
    private val kind: MiniEventKind,
    private val debounceMillis: Long = DEBOUNCE_MILLIS,
) {

    private var connected: Boolean? = null
    private var lastAnnouncedAt: Long? = null

    /** Start from the state the phone is in now, so only a change is announced. */
    fun seed(on: Boolean) {
        connected = on
    }

    fun changed(on: Boolean, label: String, nowMillis: Long): MiniEventSignal? {
        if (connected == on) return null
        connected = on
        val previous = lastAnnouncedAt
        if (previous != null && nowMillis - previous < debounceMillis) return null
        lastAnnouncedAt = nowMillis
        return MiniEventSignal(
            kind = kind,
            variant = if (on) MiniEventVariant.Connected else MiniEventVariant.Disconnected,
            label = label,
        )
    }

    companion object {
        const val DEBOUNCE_MILLIS = 3_000L
    }
}

/** A level as a percentage, clamped, with no division by a max that is not there. */
internal fun percentOf(level: Int, max: Int): Int =
    if (max <= 0) 0 else (level.coerceIn(0, max) * 100) / max

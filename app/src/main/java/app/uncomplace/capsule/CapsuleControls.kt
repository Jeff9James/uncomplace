package app.uncomplace.capsule

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.math.roundToLong

/**
 * The four controls the capsule's expanded card can carry. Every one of them writes to the phone
 * while the finger is still on the slider, because a control that only applies on release feels
 * broken in an overlay that is already covering the thing it changes.
 */
enum class CapsuleControl(val id: String, val label: String) {
    Brightness("brightness", "Bright"),
    Volume("volume", "Volume"),
    Torch("torch", "Torch"),
    Speed("speed", "Speed"),
    Toggles("toggles", "Toggles"),
    ;

    companion object {
        fun fromId(id: String?): CapsuleControl = entries.firstOrNull { it.id == id } ?: Brightness
    }
}

/**
 * The arithmetic behind the controls, kept out of the composables so it can be tested without a
 * device. A slider is a fraction; the phone wants an index or a level; the two only round-trip
 * cleanly if the mapping is written once and used in both directions.
 */
object CapsuleControlMath {

    const val BRIGHTNESS_MIN = 1
    const val BRIGHTNESS_MAX = 255

    /** A system brightness level as a slider fraction. The floor is 1: a screen at 0 is off. */
    fun brightnessFraction(level: Int): Float {
        val clamped = level.coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)
        return (clamped - BRIGHTNESS_MIN).toFloat() / (BRIGHTNESS_MAX - BRIGHTNESS_MIN).toFloat()
    }

    /** A slider fraction as a system brightness level, never 0 and never above the panel's max. */
    fun brightnessLevel(fraction: Float): Int =
        (BRIGHTNESS_MIN + fraction.coerceIn(0f, 1f) * (BRIGHTNESS_MAX - BRIGHTNESS_MIN))
            .roundToInt()
            .coerceIn(BRIGHTNESS_MIN, BRIGHTNESS_MAX)

    /** A stream volume index as a slider fraction. */
    fun volumeFraction(index: Int, maxIndex: Int): Float {
        if (maxIndex <= 0) return 0f
        return index.coerceIn(0, maxIndex).toFloat() / maxIndex.toFloat()
    }

    /** A slider fraction as a stream volume index. */
    fun volumeIndex(fraction: Float, maxIndex: Int): Int {
        if (maxIndex <= 0) return 0
        return (fraction.coerceIn(0f, 1f) * maxIndex).roundToInt().coerceIn(0, maxIndex)
    }

    /** Where a track is, as a slider fraction. A track of unknown length sits at the start. */
    fun seekFraction(positionMs: Long, durationMs: Long): Float {
        if (durationMs <= 0L) return 0f
        return (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }

    /** A slider fraction as a track position, never past the end. */
    fun seekPositionMs(fraction: Float, durationMs: Long): Long {
        if (durationMs <= 0L) return 0L
        return (fraction.coerceIn(0f, 1f) * durationMs).roundToLong().coerceIn(0L, durationMs)
    }

    /** A torch strength level inside what the flash actually supports. */
    fun clampTorchLevel(level: Int, maxLevel: Int): Int =
        level.coerceIn(1, maxLevel.coerceAtLeast(1))

    /** Bytes moved over a known time, as bytes per second. */
    fun bytesPerSecond(deltaBytes: Long, deltaMillis: Long): Long {
        if (deltaMillis <= 0L || deltaBytes <= 0L) return 0L
        return deltaBytes * 1000L / deltaMillis
    }

    /** A live throughput as the text the capsule shows: one unit, no more than one decimal. */
    fun formatSpeed(bytesPerSecond: Long): String {
        val value = bytesPerSecond.coerceAtLeast(0L)
        return when {
            value >= 1_000_000L -> String.format(Locale.US, "%.1f MB/s", value / 1_000_000.0)
            value >= 1_000L -> String.format(Locale.US, "%.0f KB/s", value / 1_000.0)
            else -> "$value B/s"
        }
    }

    /**
     * A download as megabits per second. The test measures bytes and nanoseconds, and a phone
     * person thinks in Mbps, so the conversion lives here rather than in three places.
     */
    fun mbps(bytes: Long, nanos: Long): Double {
        if (bytes <= 0L || nanos <= 0L) return 0.0
        val seconds = nanos / 1_000_000_000.0
        return bytes * 8.0 / seconds / 1_000_000.0
    }

    fun formatMbps(value: Double): String = String.format(Locale.US, "%.1f Mbps", value)
}

/**
 * What the controls card remembers between openings: which control was last in front, and the
 * torch strength the person chose. Both are the person's, not the build's, so they survive a
 * restart of the capsule service.
 */
class CapsuleControlsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var control by mutableStateOf(CapsuleControl.fromId(prefs.getString(KEY_CONTROL, null)))
        private set

    var torchLevel by mutableIntStateOf(prefs.getInt(KEY_TORCH_LEVEL, 1))
        private set

    fun updateControl(value: CapsuleControl) {
        control = value
        prefs.edit().putString(KEY_CONTROL, value.id).apply()
    }

    fun updateTorchLevel(value: Int) {
        torchLevel = value
        prefs.edit().putInt(KEY_TORCH_LEVEL, value).apply()
    }

    companion object {
        private const val PREFS = "uncomplace.capsule.controls"
        private const val KEY_CONTROL = "control"
        private const val KEY_TORCH_LEVEL = "torchLevel"
    }
}

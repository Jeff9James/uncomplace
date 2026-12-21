package app.uncomplace.capsule.eq

import kotlin.math.abs
import kotlin.math.sqrt

/** How the equalizer is drawn. [id] is what is stored. */
enum class EqualizerStyle(val id: String, val label: String) {
    Bars("bars", "Bars"),
    Wave("wave", "Wave"),
    Blocks("blocks", "Blocks"),
    ;

    companion object {
        fun fromId(id: String?): EqualizerStyle = entries.firstOrNull { it.id == id } ?: Bars
    }
}

/**
 * Turning a captured waveform into something worth drawing.
 *
 * Pure, so the part that decides what the bars do is tested on the JVM. The capture itself needs
 * Android and a permission; this does not.
 */
object EqualizerLevels {

    /** How many bars the display draws. One per band, so a wide card does not need more. */
    const val BANDS = 24

    /**
     * One level per band, 0 to 1, from a waveform of signed 8-bit samples.
     *
     * The peak of each band is used rather than its average: an average flattens music into a row
     * of identical bars, and a peak is what the eye reads as movement.
     */
    fun bands(waveform: ByteArray, count: Int = BANDS): FloatArray {
        if (count <= 0) return FloatArray(0)
        val levels = FloatArray(count)
        if (waveform.isEmpty()) return levels
        for (band in 0 until count) {
            val start = band * waveform.size / count
            val end = (((band + 1) * waveform.size) / count)
                .coerceAtLeast(start + 1)
                .coerceAtMost(waveform.size)
            var peak = 0
            for (index in start until end) {
                val sample = abs(waveform[index].toInt())
                if (sample > peak) peak = sample
            }
            levels[band] = curve(peak / 127f)
        }
        return levels
    }

    /**
     * A square root, because loudness is not linear: without it quiet music draws as a flat line
     * and everything loud draws at the ceiling.
     */
    fun curve(value: Float): Float = sqrt(value.coerceIn(0f, 1f))

    /**
     * Move each band a fraction of the way to its new level, so a capture 20 times a second reads
     * as music rather than as noise. [factor] 1 is no smoothing at all.
     */
    fun smooth(previous: FloatArray, next: FloatArray, factor: Float = 0.35f): FloatArray {
        if (previous.size != next.size) return next.copyOf()
        val step = factor.coerceIn(0f, 1f)
        return FloatArray(next.size) { index ->
            previous[index] + (next[index] - previous[index]) * step
        }
    }

    /** Whether nothing is playing loud enough to draw; used to tell silence from a dead feed. */
    fun isSilent(levels: FloatArray, threshold: Float = 0.02f): Boolean =
        levels.all { it <= threshold }
}

package app.uncomplace.filter

import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * One layer the overlay draws: an opaque colour and the alpha it is drawn at over the screen.
 */
data class OverlayLayer(val color: Int, val alpha: Int)

/**
 * Turns the config's dim and colour into the two layers the overlay actually draws.
 *
 * A window over another app can only add light, never take it away, so a warm filter is an amber
 * wash laid over the picture and a neutral one is pure black at the configured opacity. That is
 * the whole reason the dim layer and the tint layer are separate: at 6500 K the tint layer has
 * zero alpha, and the screen is dimmed without being coloured.
 */
object ColorTemperature {

    /** The most any tint layer is allowed to reach, as an alpha over the screen. */
    const val MAX_TINT_ALPHA = 110

    /** Blackbody colour for a temperature in kelvin, opaque, from the standard approximation. */
    fun rgbForKelvin(kelvin: Int): Int {
        val temperature = kelvin.coerceIn(1000, 40000) / 100.0
        val red = if (temperature <= 66.0) {
            255.0
        } else {
            (329.698727446 * (temperature - 60).pow(-0.1332047592)).coerceIn(0.0, 255.0)
        }
        val green = if (temperature <= 66.0) {
            (99.4708025861 * ln(temperature) - 161.1195681661).coerceIn(0.0, 255.0)
        } else {
            (288.1221695283 * (temperature - 60).pow(-0.0755148492)).coerceIn(0.0, 255.0)
        }
        val blue = when {
            temperature >= 66.0 -> 255.0
            temperature <= 19.0 -> 0.0
            else -> (138.5177312231 * ln(temperature - 10.0) - 305.0447927307).coerceIn(0.0, 255.0)
        }
        return (0xFF shl 24) or
            (red.roundToInt() shl 16) or
            (green.roundToInt() shl 8) or
            blue.roundToInt()
    }

    /**
     * How much tint the config asks for, 0 at 6500 K and 1 at 1900 K. Red light is always full.
     * A colour picked by hand carries its own strength, because a colour is not a temperature.
     */
    fun tintAmount(config: FilterConfig): Double {
        config.customTint?.let { return config.tintPercent.coerceIn(0, 100) / 100.0 }
        if (config.redLight) return 1.0
        val range = (FilterConfig.MAX_KELVIN - FilterConfig.MIN_KELVIN).toDouble()
        val below = (FilterConfig.MAX_KELVIN - config.temperatureK).coerceIn(0, range.toInt()).toDouble()
        return below / range
    }

    /** The tint colour, opaque. A picked colour wins over both temperature and red light. */
    fun tintColor(config: FilterConfig): Int = when {
        config.customTint != null -> (0xFF shl 24) or (config.customTint and 0xFFFFFF)
        config.redLight -> RED_LIGHT
        else -> rgbForKelvin(config.temperatureK)
    }

    /** The layers the overlay draws, in order, bottom first. */
    fun layers(config: FilterConfig): List<OverlayLayer> {
        val dim = (config.dimPercent.coerceIn(0, 100) / 100.0 * 255.0).roundToInt()
        val layers = mutableListOf<OverlayLayer>()
        if (dim > 0) layers += OverlayLayer(BLACK, dim)
        val tint = (tintAmount(config) * MAX_TINT_ALPHA).roundToInt()
        if (tint > 0) layers += OverlayLayer(tintColor(config) and 0x00FFFFFF, tint)
        return layers
    }

    /** What the dim layer covers the screen with, for the notification and the settings page. */
    fun dimAlphaPercent(config: FilterConfig): Int =
        (config.dimPercent.coerceIn(0, 100))

    const val BLACK = 0x00000000

    /** Pure red, for the red-light mode no colour temperature reaches. */
    const val RED_LIGHT = 0xFFFF0000.toInt()
}

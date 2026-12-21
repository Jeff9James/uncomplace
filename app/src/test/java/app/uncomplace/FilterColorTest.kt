package app.uncomplace

import app.uncomplace.filter.ColorTemperature
import app.uncomplace.filter.FilterConfig
import app.uncomplace.filter.OverlayLayer
import app.uncomplace.filter.SolarTimes
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The colour maths and the sun times, tested as arithmetic rather than as pixels: these are the
 * two things the overlay and the schedule are built on, and both are pure functions.
 */
class FilterColorTest {

    @Test
    fun `neutral temperature draws one black layer and no tint`() {
        val config = FilterConfig(dimPercent = 40, temperatureK = 6500)
        val layers = ColorTemperature.layers(config)
        assertEquals(1, layers.size)
        assertEquals(102, layers[0].alpha) // 40% of 255, rounded
        assertEquals(0x000000, layers[0].color)
    }

    @Test
    fun `warm temperature adds a second layer that is warmer than it is blue`() {
        val layers = ColorTemperature.layers(FilterConfig(dimPercent = 40, temperatureK = 1900))
        assertEquals(2, layers.size)
        val tint = layers[1]
        val red = (tint.color shr 16) and 0xFF
        val green = (tint.color shr 8) and 0xFF
        val blue = tint.color and 0xFF
        assertTrue("red $red over green $green", red > green)
        assertTrue("green $green over blue $blue", green > blue)
        assertTrue(tint.alpha > 0)
        assertTrue(tint.alpha <= ColorTemperature.MAX_TINT_ALPHA)
    }

    @Test
    fun `tint alpha rises as the temperature falls`() {
        val alphas = listOf(6500, 5000, 4000, 3000, 1900).map { kelvin ->
            // The tint is the second layer; at 6500 K there is no tint layer at all.
            ColorTemperature.layers(FilterConfig(temperatureK = kelvin))
                .getOrNull(1)?.alpha ?: 0
        }
        assertEquals(0, alphas.first())
        assertTrue(alphas.zipWithNext().all { (a, b) -> b >= a })
        assertTrue(alphas.last() > 0)
    }

    @Test
    fun `dim alpha follows the percentage`() {
        listOf(0, 10, 35, 90).forEach { percent ->
            val layers = ColorTemperature.layers(FilterConfig(dimPercent = percent))
            val dim = layers.firstOrNull { it.color == 0 }
            if (percent == 0) {
                assertNull(dim)
            } else {
                assertNotNull(dim)
                assertEquals(percent / 100.0 * 255.0, dim!!.alpha.toDouble(), 1.0)
            }
        }
    }

    @Test
    fun `red light is pure red whatever the temperature`() {
        val config = FilterConfig(temperatureK = 6500, redLight = true)
        val tint: OverlayLayer = ColorTemperature.layers(config).last()
        assertEquals(0xFF0000, tint.color)
        assertEquals(ColorTemperature.MAX_TINT_ALPHA, tint.alpha)
    }

    @Test
    fun `the equator sees about twelve hours of day at the equinox`() {
        val sun = SolarTimes.forDate(LocalDate.of(2026, 3, 20), 0.0, 0.0, 0)
        val sunrise = sun.sunriseMinute ?: error("no sunrise at the equator")
        val sunset = sun.sunsetMinute ?: error("no sunset at the equator")
        assertTrue("sunrise $sunrise", Math.abs(sunrise - 360) <= 15)
        assertTrue("sunset $sunset", Math.abs(sunset - 1080) <= 15)
    }

    @Test
    fun `mumbai in june rises near six and sets near twenty past seven`() {
        val sun = SolarTimes.forDate(LocalDate.of(2026, 6, 21), 19.0760, 72.8777, 330)
        val sunrise = sun.sunriseMinute ?: error("no sunrise in Mumbai")
        val sunset = sun.sunsetMinute ?: error("no sunset in Mumbai")
        assertTrue("sunrise $sunrise", Math.abs(sunrise - (6 * 60)) <= 20)
        assertTrue("sunset $sunset", Math.abs(sunset - (19 * 60 + 20)) <= 20)
    }

    @Test
    fun `a northern summer day is longer than a northern winter day`() {
        val summer = SolarTimes.forDate(LocalDate.of(2026, 6, 21), 51.5, -0.12, 60)
        val winter = SolarTimes.forDate(LocalDate.of(2026, 12, 21), 51.5, -0.12, 60)
        val summerLength = (summer.sunsetMinute!! - summer.sunriseMinute!!)
        val winterLength = (winter.sunsetMinute!! - winter.sunriseMinute!!)
        assertTrue("summer $summerLength winter $winterLength", summerLength > winterLength + 60)
    }

    @Test
    fun `the arctic has no sunrise in midwinter`() {
        val sun = SolarTimes.forDate(LocalDate.of(2026, 12, 21), 78.2, 15.6, 60)
        assertNull(sun.sunriseMinute)
        assertNull(sun.sunsetMinute)
    }
}

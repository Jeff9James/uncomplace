package app.uncomplace

import app.uncomplace.filter.BubblePlacement
import app.uncomplace.filter.BubbleSnap
import app.uncomplace.filter.ColorTemperature
import app.uncomplace.filter.FilterConfig
import app.uncomplace.filter.FilterConfigCodec
import app.uncomplace.filter.TintHex
import app.uncomplace.filter.VeilClock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The eight parity rows' arithmetic, where it can be checked without a window: the tint colour and
 * its strength, full black, the hex field, the floating button's snapping, and the config that
 * carries the veil's clock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FilterParityTest {

    @Test
    fun `a picked colour wins over the temperature and red light`() {
        val config = FilterConfig(temperatureK = 2700, redLight = true).withCustomTint(0x3A7BD5)
        assertEquals(0x3A7BD5, config.customTint)
        assertEquals(false, config.redLight)
        assertEquals(0xFF3A7BD5.toInt(), ColorTemperature.tintColor(config))
    }

    @Test
    fun `a picked colour carries its own strength`() {
        val faint = FilterConfig(tintPercent = 10).withCustomTint(0x00FF00)
        val full = FilterConfig(tintPercent = 100).withCustomTint(0x00FF00)
        assertTrue(ColorTemperature.tintAmount(faint) < ColorTemperature.tintAmount(full))
        assertEquals(1.0, ColorTemperature.tintAmount(full), 0.001)
    }

    @Test
    fun `the temperature comes back when the colour is cleared`() {
        val config = FilterConfig().withCustomTint(0x123456).withTemperature(4000)
        assertNull(config.customTint)
        assertEquals(4000, config.temperatureK)
    }

    @Test
    fun `full black is allowed and is still a dim of 100`() {
        val config = FilterConfig().withDim(140)
        assertEquals(100, config.dimPercent)
        assertTrue(config.isFullBlack())
        assertEquals(255, ColorTemperature.layers(config).first().alpha)
    }

    @Test
    fun `hex accepts what people type and refuses what is not a colour`() {
        assertEquals(0x3A7BD5, TintHex.parse("#3A7BD5"))
        assertEquals(0x3A7BD5, TintHex.parse("3a7bd5"))
        assertEquals(0x3399FF, TintHex.parse("#39F"))
        assertEquals(0xFFFFFF, TintHex.parse("  #fff  "))
        assertNull(TintHex.parse(""))
        assertNull(TintHex.parse("#12345"))
        assertNull(TintHex.parse("#GGGGGG"))
        assertEquals("#3A7BD5", TintHex.format(0x3A7BD5))
    }

    @Test
    fun `the floating button snaps to the nearer side and stays on screen`() {
        val size = 100
        assertEquals(12 to 300, BubbleSnap.snap(x = 20, y = 300, size = size, screenWidth = 1080, screenHeight = 2000))
        assertEquals(968 to 300, BubbleSnap.snap(x = 900, y = 300, size = size, screenWidth = 1080, screenHeight = 2000))
        // A drag past the bottom comes back inside the screen rather than off it.
        val (_, y) = BubbleSnap.snap(x = 900, y = 5000, size = size, screenWidth = 1080, screenHeight = 2000)
        assertEquals(2000 - size - BubbleSnap.MARGIN, y)
    }

    @Test
    fun `a remembered spot survives a change of screen size`() {
        val size = 100
        val placement = BubbleSnap.placement(x = 950, y = 800, size = size, screenWidth = 1080, screenHeight = 2000)
        assertEquals(1, placement.edge)
        val restored = BubbleSnap.restore(placement, size, screenWidth = 1440, screenHeight = 2560)
        assertEquals(1440 - size - BubbleSnap.MARGIN, restored.first)
        assertTrue(restored.second in 0..(2560 - size))
    }

    @Test
    fun `the veil clock defaults to on tap and reads an older config as it meant it`() {
        assertEquals(VeilClock.TAP, FilterConfig.Default.veil.clock)

        val old = """{"veil":{"showClock":true,"requireUnlock":true}}"""
        assertEquals(VeilClock.ALWAYS, FilterConfigCodec.decode(old).veil.clock)

        val older = """{"veil":{"showClock":false}}"""
        assertEquals(VeilClock.OFF, FilterConfigCodec.decode(older).veil.clock)

        val round = FilterConfig(veil = FilterConfig.Default.veil.copy(clock = VeilClock.OFF, swipeToUnlock = false))
        val decoded = FilterConfigCodec.decode(FilterConfigCodec.encode(round))
        assertEquals(VeilClock.OFF, decoded.veil.clock)
        assertEquals(false, decoded.veil.swipeToUnlock)
    }

    @Test
    fun `the picked colour and the shade switch survive a round trip`() {
        val config = FilterConfig(dimShade = true, tintPercent = 60).withCustomTint(0xABCDEF).withDim(100)
        val decoded = FilterConfigCodec.decode(FilterConfigCodec.encode(config))
        assertEquals(0xABCDEF, decoded.customTint)
        assertEquals(60, decoded.tintPercent)
        assertEquals(100, decoded.dimPercent)
        assertTrue(decoded.dimShade)
    }
}

package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.filter.AppRule
import app.uncomplace.filter.FilterConfig
import app.uncomplace.filter.FilterConfigCodec
import app.uncomplace.filter.FilterSchedule
import app.uncomplace.filter.FilterStore
import app.uncomplace.filter.RuleMode
import app.uncomplace.filter.ScheduleKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The config as JSON and as a preference, on a real Android runtime: the codec uses the platform's
 * own JSON classes, so it is tested where those classes exist.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FilterConfigCodecTest {

    @Test
    fun `a config survives the trip through json`() {
        val config = FilterConfig(
            enabled = true,
            dimPercent = 55,
            temperatureK = 3400,
            redLight = false,
            applyBrightness = true,
            brightnessLevel = 120,
            shakeToDisable = false,
            pocketMode = true,
            manualOverride = true,
            rules = listOf(AppRule("com.example.camera", RuleMode.IGNORE)),
            schedules = listOf(
                FilterSchedule(
                    id = "s1",
                    kind = ScheduleKind.SUN,
                    startMinute = -45,
                    endMinute = 60,
                    days = 0x1F,
                ),
            ),
        )
        assertEquals(config, FilterConfigCodec.decode(FilterConfigCodec.encode(config)))
    }

    @Test
    fun `missing keys take their defaults and unknown keys are ignored`() {
        val decoded = FilterConfigCodec.decode("""{"dimPercent": 12, "nonsense": true}""")
        assertEquals(12, decoded.dimPercent)
        assertEquals(FilterConfig.MAX_KELVIN, decoded.temperatureK)
        assertFalse(decoded.enabled)
    }

    @Test
    fun `out of range values are clamped rather than trusted`() {
        val decoded = FilterConfigCodec.decode(
            """{"dimPercent": 500, "temperatureK": 100, "brightnessLevel": 9000}""",
        )
        assertEquals(FilterConfig.MAX_DIM, decoded.dimPercent)
        assertEquals(FilterConfig.MIN_KELVIN, decoded.temperatureK)
        assertEquals(FilterConfig.MAX_BRIGHTNESS, decoded.brightnessLevel)
    }

    @Test
    fun `an empty or broken blob falls back to the defaults`() {
        assertEquals(FilterConfig.Default, FilterConfigCodec.decode(null))
        assertEquals(FilterConfig.Default, FilterConfigCodec.decode(""))
        assertEquals(FilterConfig.Default, FilterConfigCodec.decode("{not json"))
    }

    @Test
    fun `a saved config is read back, and a second store hears the change`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = FilterStore(context)
        store.update { it.copy(enabled = true, dimPercent = 60) }

        assertEquals(60, FilterStore.read(context).dimPercent)
        assertTrue(FilterStore.read(context).enabled)

        val second = FilterStore(context)
        store.update { it.copy(dimPercent = 25) }
        assertEquals(25, second.config.dimPercent)
    }
}

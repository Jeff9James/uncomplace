package app.uncomplace

import app.uncomplace.capsule.CapsuleControl
import app.uncomplace.capsule.CapsuleControlMath
import app.uncomplace.capsule.CapsuleSpeedTest
import app.uncomplace.capsule.SpeedSample
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The capsule controls' arithmetic, without a device. */
class CapsuleControlsTest {

    @Test
    fun `brightness round trips through the slider at both ends and the middle`() {
        listOf(1, 128, 255).forEach { level ->
            assertEquals(
                level,
                CapsuleControlMath.brightnessLevel(CapsuleControlMath.brightnessFraction(level)),
            )
        }
    }

    @Test
    fun `a brightness slider at zero is not a screen that is off`() {
        assertEquals(
            CapsuleControlMath.BRIGHTNESS_MIN,
            CapsuleControlMath.brightnessLevel(0f),
        )
        assertEquals(
            CapsuleControlMath.BRIGHTNESS_MAX,
            CapsuleControlMath.brightnessLevel(1f),
        )
    }

    @Test
    fun `a brightness level outside the panel's range is clamped, not written`() {
        assertEquals(CapsuleControlMath.BRIGHTNESS_MIN, CapsuleControlMath.brightnessLevel(-3f))
        assertEquals(CapsuleControlMath.BRIGHTNESS_MAX, CapsuleControlMath.brightnessLevel(9f))
    }

    @Test
    fun `volume round trips through the slider on a fifteen step stream`() {
        val max = 15
        listOf(0, 7, 15).forEach { index ->
            assertEquals(
                index,
                CapsuleControlMath.volumeIndex(CapsuleControlMath.volumeFraction(index, max), max),
            )
        }
    }

    @Test
    fun `a volume slider never asks for an index the stream does not have`() {
        val max = 15
        assertEquals(0, CapsuleControlMath.volumeIndex(-1f, max))
        assertEquals(max, CapsuleControlMath.volumeIndex(2f, max))
        // A phone that reports no stream at all gets index 0 rather than a crash.
        assertEquals(0, CapsuleControlMath.volumeIndex(0.5f, 0))
        assertEquals(0f, CapsuleControlMath.volumeFraction(4, 0), 0.001f)
    }

    @Test
    fun `seeking maps a position to a fraction and back`() {
        val duration = 213_000L
        listOf(0L, 60_000L, duration).forEach { position ->
            assertEquals(
                position,
                CapsuleControlMath.seekPositionMs(
                    CapsuleControlMath.seekFraction(position, duration),
                    duration,
                ),
            )
        }
    }

    @Test
    fun `a seek never lands past the end of the track`() {
        val duration = 213_000L
        assertEquals(duration, CapsuleControlMath.seekPositionMs(1f, duration))
        assertEquals(duration, CapsuleControlMath.seekPositionMs(4f, duration))
        assertEquals(0L, CapsuleControlMath.seekPositionMs(0.5f, 0L))
        // A track of unknown length sits at the start instead of at a made-up position.
        assertEquals(0f, CapsuleControlMath.seekFraction(90_000L, 0L), 0.001f)
    }

    @Test
    fun `a torch strength stays inside what the flash supports`() {
        assertEquals(1, CapsuleControlMath.clampTorchLevel(0, 5))
        assertEquals(5, CapsuleControlMath.clampTorchLevel(9, 5))
        assertEquals(3, CapsuleControlMath.clampTorchLevel(3, 5))
        // A flash with a single strength stays at one.
        assertEquals(1, CapsuleControlMath.clampTorchLevel(4, 1))
        assertEquals(1, CapsuleControlMath.clampTorchLevel(4, 0))
    }

    @Test
    fun `the live speed is bytes over the time between two samples`() {
        assertEquals(1_000L, CapsuleControlMath.bytesPerSecond(1_000L, 1_000L))
        assertEquals(500_000L, CapsuleControlMath.bytesPerSecond(1_000_000L, 2_000L))
        // Nothing to compare to, or a counter that went backwards, is not a speed.
        assertEquals(0L, CapsuleControlMath.bytesPerSecond(1_000L, 0L))
        assertEquals(0L, CapsuleControlMath.bytesPerSecond(-5L, 1_000L))
    }

    @Test
    fun `the speed reads in the unit a person thinks in`() {
        assertEquals("0 B/s", CapsuleControlMath.formatSpeed(0))
        assertEquals("900 B/s", CapsuleControlMath.formatSpeed(900))
        assertEquals("12 KB/s", CapsuleControlMath.formatSpeed(12_400))
        assertEquals("1.5 MB/s", CapsuleControlMath.formatSpeed(1_500_000))
    }

    @Test
    fun `a megabyte in a second is eight megabits`() {
        assertEquals(8.0, CapsuleControlMath.mbps(1_000_000L, 1_000_000_000L), 0.001)
        assertEquals(0.0, CapsuleControlMath.mbps(0L, 1_000_000_000L), 0.001)
        assertEquals(0.0, CapsuleControlMath.mbps(1_000_000L, 0L), 0.001)
        assertEquals("42.0 Mbps", CapsuleControlMath.formatMbps(42.0))
    }

    @Test
    fun `a measured sample reports its own rate`() {
        val sample = SpeedSample(bytes = 4_000_000L, nanos = 2_000_000_000L)
        assertEquals(16.0, sample.mbps, 0.001)
    }

    @Test
    fun `the speed test asks for the size it measures`() {
        assertTrue(CapsuleSpeedTest.url(1_000).endsWith("?bytes=1000"))
        assertTrue(CapsuleSpeedTest.BYTES >= 1_000_000)
    }

    @Test
    fun `every control has a stable id, and an unknown one falls back to brightness`() {
        assertEquals(
            CapsuleControl.entries.size,
            CapsuleControl.entries.map { it.id }.toSet().size,
        )
        assertEquals(CapsuleControl.Brightness, CapsuleControl.fromId(null))
        assertEquals(CapsuleControl.Brightness, CapsuleControl.fromId("nonsense"))
        assertEquals(CapsuleControl.Speed, CapsuleControl.fromId("speed"))
    }
}

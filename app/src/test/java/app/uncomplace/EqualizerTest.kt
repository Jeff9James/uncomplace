package app.uncomplace

import app.uncomplace.capsule.eq.EqualizerLevels
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The equalizer's maths, without a device: what a captured waveform turns into, and how it moves.
 *
 * The capture itself needs Android and a permission, so it is not here. This is the part that
 * decides whether the bars read as music or as noise.
 */
class EqualizerTest {

    @Test
    fun `bands peak each slice of the waveform and clamp to one`() {
        val waveform = ByteArray(8) { index -> if (index < 4) 0 else 127 }
        val bands = EqualizerLevels.bands(waveform, count = 2)
        assertEquals(2, bands.size)
        assertEquals(0f, bands[0], 0.001f)
        assertEquals(1f, bands[1], 0.001f)
    }

    @Test
    fun `a waveform shorter than the band count still fills every band`() {
        val bands = EqualizerLevels.bands(ByteArray(3) { 64 }, count = 12)
        assertEquals(12, bands.size)
        assertTrue(bands.all { it > 0f })
    }

    @Test
    fun `the loudness curve lifts a quiet passage off the floor`() {
        assertEquals(0f, EqualizerLevels.curve(0f), 0.001f)
        assertEquals(1f, EqualizerLevels.curve(1f), 0.001f)
        // A tenth of full scale is nearly a third of the height, which is what makes quiet music
        // visible at all.
        assertEquals(0.316f, EqualizerLevels.curve(0.1f), 0.001f)
    }

    @Test
    fun `smoothing moves a band part of the way to its new level`() {
        val smoothed = EqualizerLevels.smooth(
            previous = floatArrayOf(0f, 1f),
            next = floatArrayOf(1f, 0f),
            factor = 0.5f,
        )
        assertEquals(0.5f, smoothed[0], 0.001f)
        assertEquals(0.5f, smoothed[1], 0.001f)
    }

    @Test
    fun `a band count change starts from the new frame instead of mismatching`() {
        val smoothed = EqualizerLevels.smooth(floatArrayOf(1f, 1f, 1f), floatArrayOf(0f, 0f))
        assertEquals(2, smoothed.size)
        assertEquals(0f, smoothed[0], 0.001f)
    }

    @Test
    fun `silence is told apart from a quiet passage`() {
        assertTrue(EqualizerLevels.isSilent(floatArrayOf(0f, 0.001f)))
        assertFalse(EqualizerLevels.isSilent(floatArrayOf(0f, 0.4f)))
    }
}

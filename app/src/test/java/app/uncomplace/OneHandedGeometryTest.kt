package app.uncomplace

import app.uncomplace.onehanded.OneHandedGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ring's arithmetic, checked without a screen.
 *
 * The bug this guards against is the quiet one: a ring that launches the app next to the one the
 * finger was on looks fine in a screenshot and wrong in the hand.
 */
class OneHandedGeometryTest {

    @Test
    fun straightUpIsZeroAndTheRingReadsClockwise() {
        assertEquals(0f, OneHandedGeometry.angleDeg(0f, -1f), 0.01f)
        assertEquals(90f, OneHandedGeometry.angleDeg(1f, 0f), 0.01f)
        assertEquals(180f, OneHandedGeometry.angleDeg(0f, 1f), 0.01f)
        assertEquals(270f, OneHandedGeometry.angleDeg(-1f, 0f), 0.01f)
    }

    @Test
    fun fourSlicesWithNoGapPickTheQuarterTheFingerIsIn() {
        val count = 4
        assertEquals(0, OneHandedGeometry.sliceIndex(0f, count, 0f))
        assertEquals(0, OneHandedGeometry.sliceIndex(20f, count, 0f))
        assertEquals(1, OneHandedGeometry.sliceIndex(90f, count, 0f))
        assertEquals(2, OneHandedGeometry.sliceIndex(180f, count, 0f))
        assertEquals(3, OneHandedGeometry.sliceIndex(270f, count, 0f))
        assertEquals(0, OneHandedGeometry.sliceIndex(359f, count, 0f))
    }

    @Test
    fun aGapBelongsToNoSlice() {
        // Eight slices, eight degrees apart: the boundary between two of them is a gap.
        // Slice centres sit at 0, 45, 90 and so on, so the gaps are halfway between them.
        assertEquals(-1, OneHandedGeometry.sliceIndex(22.5f, 8, 8f))
        assertEquals(-1, OneHandedGeometry.sliceIndex(337.5f, 8, 8f))
        assertEquals(0, OneHandedGeometry.sliceIndex(0f, 8, 8f))
        assertEquals(1, OneHandedGeometry.sliceIndex(45f, 8, 0f))
    }

    @Test
    fun everyAnglePicksASliceThatExists() {
        val count = 8
        var angle = 0f
        while (angle < 360f) {
            val index = OneHandedGeometry.sliceIndex(angle, count, 2f)
            assertTrue("angle $angle gave $index", index in -1 until count)
            angle += 0.5f
        }
    }

    @Test
    fun aSliceOwnsTheArcBetweenItsBounds() {
        val (start, end) = OneHandedGeometry.sliceBoundsDeg(2, 8, 0f)
        assertEquals(67.5f, start, 0.01f)
        assertEquals(112.5f, end, 0.01f)
        assertEquals(2, OneHandedGeometry.sliceIndex(112f, 8, 0f))
    }

    @Test
    fun aSliderReadsItsArcFromStartToEndAndWrapsPastTwelve() {
        assertEquals(0f, OneHandedGeometry.valueForAngle(300f, 300f, 60f), 0.01f)
        assertEquals(0.5f, OneHandedGeometry.valueForAngle(330f, 300f, 60f), 0.01f)
        assertEquals(1f, OneHandedGeometry.valueForAngle(360f, 300f, 60f), 0.01f)
        assertEquals(0.25f, OneHandedGeometry.valueForAngle(10f, 350f, 80f), 0.01f)
        assertEquals(1f, OneHandedGeometry.valueForAngle(200f, 300f, 60f), 0.01f)
    }

    @Test
    fun angleForValueIsTheInverse() {
        val start = 40f
        val sweep = 120f
        listOf(0f, 0.25f, 0.5f, 1f).forEach { value ->
            val angle = OneHandedGeometry.angleForValue(value, start, sweep)
            assertEquals(value, OneHandedGeometry.valueForAngle(angle, start, sweep), 0.01f)
        }
    }

    @Test
    fun anEmptyRingPicksNothingInsteadOfCrashing() {
        assertEquals(-1, OneHandedGeometry.sliceIndex(120f, 0, 4f))
        assertEquals(0f, OneHandedGeometry.sliceSweepDeg(0), 0.01f)
    }
}

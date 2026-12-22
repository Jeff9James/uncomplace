package app.uncomplace

import app.uncomplace.onehanded.OneHandedGeometry
import app.uncomplace.onehanded.OneHandedGeometry.OneHandedLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

/**
 * The ring filled to the edge, and the second band around the first.
 *
 * These are the parts of the layout batch that can be held still without a phone: where the bow's
 * circle is, that its chord really is the edge of the screen, that a finger's angle lands on the
 * slice it is over, and that the circle's own arithmetic did not move when the arc arrived. What
 * cannot be held still here — whether a thumb likes a twelve-slice arc, whether an overlay window
 * that shape takes the touches it should — is named in the batch's report instead.
 */
class OneHandedEdgeTest {

    private val width = 1080f
    private val height = 2400f
    private val top = 100f
    private val bottom = 120f
    private val depth = 200f

    @Test
    fun theBowsChordIsTheEdgeOfTheScreen() {
        val arc = OneHandedGeometry.edgeArc(width, height, top, bottom, rightSide = true, depthPx = depth)
        val half = (height - top - bottom) / 2f
        val centreY = top + half

        // Both ends of the chord sit on the edge, a radius from the centre.
        listOf(centreY - half, centreY + half).forEach { y ->
            val distance = hypot(width - arc.centreX, y - arc.centreY)
            assertEquals(arc.radiusPx, distance, 0.5f)
        }
        // And the apex, the point nearest the screen's middle, is the band's own depth in.
        val apex = hypot(width - depth - arc.centreX, centreY - arc.centreY)
        assertEquals(arc.radiusPx, apex, 0.5f)
    }

    @Test
    fun theBowFacesInwardsFromWhicheverEdgeItIsOn() {
        val right = OneHandedGeometry.edgeArc(width, height, top, bottom, rightSide = true, depthPx = depth)
        val left = OneHandedGeometry.edgeArc(width, height, top, bottom, rightSide = false, depthPx = depth)

        // The right edge's bow points left, the left edge's points right, and both are symmetric
        // about their own middle.
        assertEquals(270f, right.startDeg + right.sweepDeg / 2f, 0.01f)
        assertEquals(90f, left.startDeg + left.sweepDeg / 2f, 0.01f)
        assertEquals(right.sweepDeg, left.sweepDeg, 0.01f)
        assertTrue(right.centreX > width)
        assertTrue(left.centreX < 0f)
    }

    @Test
    fun aFingerOnASliceGetsThatSlice() {
        val arc = OneHandedGeometry.edgeArc(width, height, top, bottom, rightSide = true, depthPx = depth)
        val layout = OneHandedLayout(
            centreX = arc.centreX,
            centreY = arc.centreY,
            pathRadiusPx = arc.radiusPx,
            bandPx = depth,
            startDeg = arc.startDeg,
            sweepDeg = arc.sweepDeg,
            gapDeg = 3f,
            count = 6,
        )

        (0 until 6).forEach { index ->
            val angle = OneHandedGeometry.sliceCenterDeg(index, 6, layout.startDeg, layout.sweepDeg)
            val radians = Math.toRadians(angle.toDouble())
            val x = arc.centreX + (kotlin.math.sin(radians) * arc.radiusPx).toFloat()
            val y = arc.centreY - (kotlin.math.cos(radians) * arc.radiusPx).toFloat()

            val pick = OneHandedGeometry.pick(layout, x, y)

            assertTrue("slice $index missed", pick.any)
            assertEquals(index, pick.index)
            assertFalse(pick.outer)
        }
    }

    @Test
    fun aFingerBetweenTheBandsGetsNothing() {
        val arc = OneHandedGeometry.edgeArc(width, height, top, bottom, rightSide = true, depthPx = depth)
        val layout = OneHandedLayout(
            centreX = arc.centreX,
            centreY = arc.centreY,
            pathRadiusPx = arc.radiusPx,
            bandPx = depth,
            startDeg = arc.startDeg,
            sweepDeg = arc.sweepDeg,
            gapDeg = 3f,
            count = 6,
            outerPathRadiusPx = arc.radiusPx + depth,
            outerBandPx = depth * 0.6f,
            outerCount = 6,
        )
        val angle = OneHandedGeometry.sliceCenterDeg(2, 6, layout.startDeg, layout.sweepDeg)
        val radians = Math.toRadians(angle.toDouble())
        fun pointAt(radius: Float) = Pair(
            arc.centreX + (kotlin.math.sin(radians) * radius).toFloat(),
            arc.centreY - (kotlin.math.cos(radians) * radius).toFloat(),
        )

        val onOuter = pointAt(layout.outerPathRadiusPx)
        val outer = OneHandedGeometry.pick(layout, onOuter.first, onOuter.second)
        assertTrue(outer.outer)
        assertEquals(2, outer.index)

        // The space between the inner band's outer rim (R + 100) and the outer band's inner rim
        // (R + 128) is nobody's.
        val between = pointAt(arc.radiusPx + depth / 2f + depth * 0.07f)
        assertFalse(OneHandedGeometry.pick(layout, between.first, between.second).any)
    }

    @Test
    fun aPointOutsideTheArcIsNoSlice() {
        val arc = OneHandedGeometry.edgeArc(width, height, top, bottom, rightSide = true, depthPx = depth)
        val layout = OneHandedLayout(
            centreX = arc.centreX,
            centreY = arc.centreY,
            pathRadiusPx = arc.radiusPx,
            bandPx = depth,
            startDeg = arc.startDeg,
            sweepDeg = arc.sweepDeg,
            gapDeg = 3f,
            count = 6,
        )
        // Straight right from the centre is the far side of the circle the bow is cut from, which
        // is off the screen and belongs to no slice.
        assertFalse(OneHandedGeometry.pick(layout, arc.centreX + arc.radiusPx, arc.centreY).any)
    }

    @Test
    fun theCirclesArithmeticDidNotMove() {
        listOf(3, 8, 12).forEach { count ->
            val start = -180f / count
            (0 until count).forEach { index ->
                val old = OneHandedGeometry.sliceBoundsDeg(index, count, 3f)
                val now = OneHandedGeometry.sliceBoundsDeg(index, count, 3f, start, 360f)
                assertEquals(old.first, now.first, 0.001f)
                assertEquals(old.second, now.second, 0.001f)
                assertEquals(
                    OneHandedGeometry.sliceCenterDeg(index, count),
                    OneHandedGeometry.sliceCenterDeg(index, count, start, 360f),
                    0.001f,
                )
            }
        }
    }

    @Test
    fun aCircleStillPicksTheSliceStraightUp() {
        val layout = OneHandedLayout(
            centreX = 500f,
            centreY = 500f,
            pathRadiusPx = 120f,
            bandPx = 40f,
            startDeg = -180f / 8f,
            sweepDeg = 360f,
            gapDeg = 3f,
            count = 8,
            holePx = 80f,
        )

        // Straight up is slice 0, straight down is slice 4, and the hole belongs to no slice.
        val up = OneHandedGeometry.pick(layout, 500f, 500f - 120f)
        assertEquals(0, up.index)
        val down = OneHandedGeometry.pick(layout, 500f, 500f + 120f)
        assertEquals(4, down.index)
        assertFalse(OneHandedGeometry.pick(layout, 500f, 500f).any)
    }

    @Test
    fun theRecountKeepsACirclesFirstSliceStraightUp() {
        val layout = OneHandedLayout(
            centreX = 0f,
            centreY = 0f,
            pathRadiusPx = 100f,
            bandPx = 30f,
            startDeg = -180f / 4f,
            sweepDeg = 360f,
            gapDeg = 3f,
            count = 4,
        )

        val twelve = layout.copy(count = 12, startDeg = -180f / 12f)

        assertEquals(-15f, twelve.startDeg, 0.001f)
        assertTrue(abs(OneHandedGeometry.sliceCenterDeg(0, twelve.count, twelve.startDeg, twelve.sweepDeg)) < 0.001f)
    }
}

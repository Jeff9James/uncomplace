package app.uncomplace

import app.uncomplace.onehanded.OneHandedGeometry
import app.uncomplace.onehanded.OneHandedGeometry.OneHandedLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos
import kotlin.math.sin

/**
 * The ring is a drag target, not a row of buttons: the whole slice answers for the whole gesture.
 *
 * These pin the slide model. A point anywhere between the hole and the ring's outer edge belongs to
 * a slice, so a thumb sliding out from the middle never crosses a dead ring, and a point beyond the
 * edge belongs to nothing, so releasing there cancels.
 */
class OneHandedSlideTest {

    private val layout = OneHandedLayout(
        centreX = 540f,
        centreY = 960f,
        pathRadiusPx = 300f,
        bandPx = 140f,
        startDeg = 0f,
        sweepDeg = 360f,
        gapDeg = 2f,
        count = 6,
        holePx = 120f,
    )

    /** A point at [radius] px from the centre, [angleDeg] round from straight up. */
    private fun at(radius: Float, angleDeg: Float): Pair<Float, Float> {
        val radians = Math.toRadians(angleDeg.toDouble())
        return (layout.centreX + radius * sin(radians)).toFloat() to
            (layout.centreY - radius * cos(radians)).toFloat()
    }

    @Test
    fun aPointInsideTheBandPicksASlice() {
        // Thirty degrees round, which is the middle of the first slice.
        val (x, y) = at(300f, 30f)
        val pick = OneHandedGeometry.pickSlide(layout, x, y)
        assertTrue(pick.any)
        assertFalse(pick.outer)
    }

    @Test
    fun aPointJustOutsideTheHoleStillPicksASlice() {
        // Ten px clear of the hole: the old band test called this nothing, which is the dead ring.
        val (x, y) = at(130f, 30f)
        assertTrue(OneHandedGeometry.pickSlide(layout, x, y).any)
    }

    @Test
    fun aPointJustInsideTheOuterEdgeStillPicksASlice() {
        val (x, y) = at(365f, 30f)
        assertTrue(OneHandedGeometry.pickSlide(layout, x, y).any)
    }

    @Test
    fun theHoleIsItsOwnTarget() {
        assertFalse(OneHandedGeometry.pickSlide(layout, layout.centreX, layout.centreY).any)
    }

    @Test
    fun beyondTheOuterEdgeIsNothingSoAReleaseCancels() {
        val (x, y) = at(400f, 30f)
        assertFalse(OneHandedGeometry.pickSlide(layout, x, y).any)
    }

    @Test
    fun theSliceFollowsTheAngle() {
        val (ux, uy) = at(300f, 30f)
        val (rx, ry) = at(300f, 90f)
        val up = OneHandedGeometry.pickSlide(layout, ux, uy)
        val right = OneHandedGeometry.pickSlide(layout, rx, ry)
        assertTrue(up.any && right.any)
        assertTrue(up.index != right.index)
    }
}

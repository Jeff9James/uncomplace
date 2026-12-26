package app.uncomplace

import app.uncomplace.onehanded.OneHandedGeometry
import app.uncomplace.onehanded.OneHandedGeometry.OneHandedLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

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

    @Test
    fun aPointInsideTheBandPicksASlice() {
        // Straight up, on the band's own centre line.
        val pick = OneHandedGeometry.pickSlide(layout, 540f, 960f - 300f)
        assertTrue(pick.any)
        assertFalse(pick.outer)
    }

    @Test
    fun aPointJustOutsideTheHoleStillPicksASlice() {
        // Ten px clear of the hole: the old band test called this nothing, which is the dead ring.
        val pick = OneHandedGeometry.pickSlide(layout, 540f, 960f - 130f)
        assertTrue(pick.any)
    }

    @Test
    fun aPointJustInsideTheOuterEdgeStillPicksASlice() {
        val pick = OneHandedGeometry.pickSlide(layout, 540f, 960f - 365f)
        assertTrue(pick.any)
    }

    @Test
    fun theHoleIsItsOwnTarget() {
        assertFalse(OneHandedGeometry.pickSlide(layout, 540f, 960f).any)
    }

    @Test
    fun beyondTheOuterEdgeIsNothingSoAReleaseCancels() {
        assertFalse(OneHandedGeometry.pickSlide(layout, 540f, 960f - 400f).any)
    }

    @Test
    fun theSliceFollowsTheAngle() {
        val right = OneHandedGeometry.pickSlide(layout, 540f + 300f, 960f)
        val up = OneHandedGeometry.pickSlide(layout, 540f, 960f - 300f)
        assertTrue(right.any && up.any)
        assertTrue(right.index != up.index)
    }
}

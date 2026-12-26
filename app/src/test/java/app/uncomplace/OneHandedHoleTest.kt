package app.uncomplace

import app.uncomplace.onehanded.OneHandedGeometry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ring's centre is a target, and the target is the disc a person can see.
 *
 * The tap area used to be half the radius of the drawn centre, so a thumb that landed on the
 * visible middle but not on its inner half closed the ring and did nothing else. These pin the
 * hole to the radius the ring draws its centre with.
 */
class OneHandedHoleTest {

    private val centreX = 540f
    private val centreY = 960f
    private val holePx = 220f

    @Test
    fun theMiddleOfTheRingIsInTheHole() {
        assertTrue(OneHandedGeometry.inHole(centreX, centreY, holePx, centreX, centreY))
    }

    @Test
    fun aTapNearTheRimOfTheVisibleCentreIsStillInTheHole() {
        // Nine tenths of the way out is on the drawn disc, and it has to count.
        assertTrue(OneHandedGeometry.inHole(centreX, centreY, holePx, centreX + holePx * 0.9f, centreY))
        assertTrue(OneHandedGeometry.inHole(centreX, centreY, holePx, centreX, centreY - holePx * 0.9f))
    }

    @Test
    fun aTapPastTheCentreIsNotInTheHole() {
        assertFalse(OneHandedGeometry.inHole(centreX, centreY, holePx, centreX + holePx * 1.05f, centreY))
    }
}

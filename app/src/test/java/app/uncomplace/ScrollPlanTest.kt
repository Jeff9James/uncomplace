package app.uncomplace

import app.uncomplace.flow.ScrollPlan
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/**
 * The scroll plans are the part of a swipe that can be wrong without a phone: a stroke that runs
 * off the screen, a run of flicks the platform refuses to build, a direction nothing answers to.
 *
 * `dispatchGesture` takes at most ten strokes in one gesture and at most a minute of duration, and
 * it throws rather than scrolling when a gesture breaks either limit. A ring press that throws is
 * a slice that does nothing, which is why the numbers are checked here instead of on a device.
 */
class ScrollPlanTest {

    @Test
    fun everyDirectionTheRingOffersHasAPlanAndNothingElseDoes() {
        for (direction in ScrollPlan.directions) {
            assertNotNull("no plan for $direction", ScrollPlan.of(direction))
        }
        assertNull(ScrollPlan.of("sideways"))
        assertNull(ScrollPlan.of(""))
    }

    @Test
    fun everySwipeStaysOnTheScreen() {
        for (direction in ScrollPlan.directions) {
            for (stroke in ScrollPlan.of(direction).orEmpty()) {
                assertTrue("$direction starts off the screen", stroke.from in 0.1f..0.9f)
                assertTrue("$direction ends off the screen", stroke.to in 0.1f..0.9f)
                assertTrue("$direction goes nowhere", stroke.from != stroke.to)
                assertTrue("$direction has no duration", stroke.durationMs > 0L)
            }
        }
    }

    @Test
    fun aRunToTheEndFitsInOneGesture() {
        for (direction in listOf("top", "bottom")) {
            val strokes = ScrollPlan.of(direction).orEmpty()
            assertEquals(ScrollPlan.FLICKS, strokes.size)
            assertTrue("$direction has more strokes than a gesture takes", strokes.size <= 10)
            assertTrue("$direction runs longer than a gesture may", strokes.last().endMs <= 60_000L)
            // One after another, never at once: strokes that overlap in time are a two-finger
            // gesture, not a run of flicks.
            strokes.zipWithNext { earlier, later ->
                assertTrue("$direction overlaps itself", later.startMs >= earlier.endMs)
            }
        }
    }

    @Test
    fun aPageMovesFurtherAndSlowerThanAFlick() {
        val flick = ScrollPlan.of("forward").orEmpty().first()
        val page = ScrollPlan.of("pageForward").orEmpty().first()
        assertTrue(
            "a page should move further than a flick",
            abs(page.to - page.from) > abs(flick.to - flick.from),
        )
        assertTrue("a page should take longer than a flick", page.durationMs > flick.durationMs)
    }

    @Test
    fun theOppositeDirectionsAreOpposite() {
        val forward = ScrollPlan.of("forward").orEmpty().first()
        val backward = ScrollPlan.of("backward").orEmpty().first()
        assertEquals(forward.from, backward.to, 0.001f)
        assertEquals(forward.to, backward.from, 0.001f)
    }
}

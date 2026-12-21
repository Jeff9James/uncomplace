package app.uncomplace.flow

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A drawn gesture is compared by shape: the same stroke twice, at different speeds, sizes and
 * places, has to match; a different stroke has to not. These are the cases that decide whether a
 * gesture rule fires by accident.
 */
class StrokeMatcherTest {

    private val matcher = StrokeMatcher()

    private fun line(y: Float, from: Float = 0.1f, to: Float = 0.9f, steps: Int = 8): List<FlowPoint> =
        (0..steps).map { index ->
            val t = index.toFloat() / steps
            FlowPoint(from + (to - from) * t, y)
        }

    @Test
    fun theSameStrokeTwiceMatches() {
        assertTrue(matcher.matches(line(0.5f), line(0.5f)))
    }

    @Test
    fun theSameShapeSmallerAndElsewhereStillMatches() {
        assertTrue(matcher.matches(line(0.5f), line(0.35f, from = 0.3f, to = 0.6f)))
    }

    @Test
    fun aFasterStrokeWithFewerSamplesStillMatches() {
        assertTrue(matcher.matches(line(0.5f, steps = 24), line(0.5f, steps = 3)))
    }

    @Test
    fun aDifferentShapeDoesNotMatch() {
        val down = listOf(
            FlowPoint(0.5f, 0.1f),
            FlowPoint(0.5f, 0.5f),
            FlowPoint(0.5f, 0.9f),
        )
        assertFalse(matcher.matches(line(0.5f), down))
    }

    @Test
    fun aCornerDoesNotMatchALine() {
        val corner = listOf(
            FlowPoint(0.1f, 0.1f),
            FlowPoint(0.9f, 0.1f),
            FlowPoint(0.9f, 0.9f),
        )
        assertFalse(matcher.matches(line(0.1f), corner))
    }

    @Test
    fun aSingleTapIsNotAGesture() {
        assertFalse(matcher.matches(listOf(FlowPoint(0.5f, 0.5f)), line(0.5f)))
    }

    @Test
    fun identicalShapesAreDistanceZero() {
        val points = line(0.5f)
        assertTrue(matcher.distance(points, points) < 0.001f)
    }
}

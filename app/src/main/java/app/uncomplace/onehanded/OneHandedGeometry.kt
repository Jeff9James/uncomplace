package app.uncomplace.onehanded

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot

/**
 * The ring's arithmetic, with no Compose and no Android in it.
 *
 * Angles are degrees clockwise from straight up, so slice 0 is the slice above the centre and
 * the ring reads clockwise from there. Every function here is pure so the selection can be
 * tested without a screen: a ring that picks the neighbour of the slice the finger is on is a
 * bug that is invisible in a screenshot.
 */
object OneHandedGeometry {

    /** Degrees clockwise from up. Straight up is 0, right is 90, down is 180, left is 270. */
    fun angleDeg(dx: Float, dy: Float): Float {
        val degrees = Math.toDegrees(atan2(dx.toDouble(), -dy.toDouble())).toFloat()
        return (degrees + 360f) % 360f
    }

    fun distance(dx: Float, dy: Float): Float = hypot(dx, dy)

    /** How much of the circle one slice owns, gaps included. */
    fun sliceSweepDeg(count: Int): Float = if (count <= 0) 0f else 360f / count

    /** Where the middle of a slice points. */
    fun sliceCenterDeg(index: Int, count: Int): Float =
        if (count <= 0) 0f else index * sliceSweepDeg(count)

    /**
     * The slice a direction falls on, or -1 in a gap.
     *
     * A gap belongs to no slice on purpose: a finger that stops between two apps has not chosen
     * one, and launching the nearest would be a guess with a stranger's app.
     */
    fun sliceIndex(angleDeg: Float, count: Int, gapDeg: Float): Int {
        if (count <= 0) return -1
        val sweep = sliceSweepDeg(count)
        val normalised = ((angleDeg % 360f) + 360f) % 360f
        val index = (((normalised + sweep / 2f) / sweep).toInt()) % count
        val offset = abs(shortestSignedAngle(normalised - sliceCenterDeg(index, count)))
        val usableHalf = (sweep - gapDeg.coerceIn(0f, sweep)) / 2f
        return if (offset <= usableHalf) index else -1
    }

    /** The arc a slice covers, from its start edge to its end edge, clockwise. */
    fun sliceBoundsDeg(index: Int, count: Int, gapDeg: Float): Pair<Float, Float> {
        val sweep = sliceSweepDeg(count)
        val half = (sweep - gapDeg.coerceIn(0f, sweep)) / 2f
        val centre = sliceCenterDeg(index, count)
        return (centre - half) to (centre + half)
    }

    /**
     * Where a point on a slider's arc sits, 0 at the start of the arc and 1 at its end.
     *
     * A slider is the one slice that reads the finger's position inside its arc rather than
     * whether the finger is on it: that is what makes it bend round the ring instead of being a
     * straight bar that would have to be somewhere else on the screen.
     */
    fun valueForAngle(angleDeg: Float, startDeg: Float, sweepDeg: Float): Float {
        if (sweepDeg <= 0f) return 0f
        val travelled = ((angleDeg - startDeg) % 360f + 360f) % 360f
        return (travelled / sweepDeg).coerceIn(0f, 1f)
    }

    fun angleForValue(value: Float, startDeg: Float, sweepDeg: Float): Float =
        (startDeg + value.coerceIn(0f, 1f) * sweepDeg) % 360f

    /** The signed difference between two angles, in -180..180, so "just past 0" stays near 0. */
    fun shortestSignedAngle(degrees: Float): Float {
        var value = ((degrees % 360f) + 360f) % 360f
        if (value > 180f) value -= 360f
        return value
    }
}

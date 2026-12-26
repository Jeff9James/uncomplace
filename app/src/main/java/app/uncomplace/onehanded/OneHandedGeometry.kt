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

    /**
     * Whether a point is inside the ring's hole.
     *
     * [holePx] is the hole's radius, which is the same number the ring draws its centre disc with.
     * It used to be halved here, so the tappable centre was a quarter of the disc a person could
     * see: a thumb that landed on the visible middle but not on its inner half closed the ring and
     * did nothing else, which read as a dead centre.
     */
    fun inHole(centreX: Float, centreY: Float, holePx: Float, x: Float, y: Float): Boolean =
        distance(x - centreX, y - centreY) < holePx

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

/**
 * The ring as an arc rather than a circle, and the two bands a ring can have.
 *
 * Everything here is the same kind of arithmetic as the file above: pure, in pixels and degrees,
 * with no Compose and no Android. The reason it is separate is that two different callers have to
 * agree on it exactly — the home screen's layer, which draws the ring, and the accessibility
 * overlay, which draws it in windows of its own — and a ring whose hit test disagrees with its
 * drawing is a bug nobody can see in a screenshot.
 */

/**
 * Where a ring is: a centre, a radius, and the stretch of the circle it occupies.
 *
 * A full circle is [startDeg] -180/count and [sweepDeg] 360, which is what keeps slice 0 centred
 * straight up and every slice where it has always been. An edge-filling ring is a bow: its chord
 * is the edge of the screen and it bulges inward, so [sweepDeg] is a slice of a much larger circle.
 */
data class OneHandedArc(
    val centreX: Float,
    val centreY: Float,
    val radiusPx: Float,
    val startDeg: Float,
    val sweepDeg: Float,
)

/** One ring's bands, as both the drawing and the hit test need them. */
data class OneHandedLayout(
    val centreX: Float,
    val centreY: Float,
    /** The midline of the inner band, which is where its glyphs sit. */
    val pathRadiusPx: Float,
    val bandPx: Float,
    val startDeg: Float,
    val sweepDeg: Float,
    val gapDeg: Float,
    val count: Int,
    /** The cut-out in the middle, or 0 when the ring is an arc and has none. */
    val holePx: Float = 0f,
    /** The outer band: 0 and 0 when this ring has no second ring around it. */
    val outerPathRadiusPx: Float = 0f,
    val outerBandPx: Float = 0f,
    val outerCount: Int = 0,
)

/** What a point landed on: the outer band or the inner one, and which slice, or -1 for neither. */
data class OneHandedPick(val outer: Boolean, val index: Int) {
    val any: Boolean get() = index >= 0
}

/**
 * The bow whose chord is the edge of the usable screen, for a ring that fills the edge.
 *
 * [depthPx] is how far the band's outer rim reaches in from the edge: the sagitta of the bow. The
 * chord runs the full usable height, so the arc starts and ends level with the top and bottom of
 * the band the handle travels in, and the slices are spread along it.
 */
fun edgeArc(
    widthPx: Float,
    heightPx: Float,
    topPx: Float,
    bottomPx: Float,
    rightSide: Boolean,
    depthPx: Float,
): OneHandedArc {
    val usableHeight = (heightPx - topPx - bottomPx).coerceAtLeast(1f)
    val half = usableHeight / 2f
    val sagitta = depthPx.coerceAtLeast(1f)
    // The circle through both ends of the chord and the apex: r = (half^2 + s^2) / 2s.
    val radius = (half * half + sagitta * sagitta) / (2f * sagitta)
    val halfSweepDeg = Math.toDegrees(
        kotlin.math.asin((half / radius).coerceIn(0f, 1f).toDouble()),
    ).toFloat()
    val centreX = if (rightSide) widthPx - sagitta + radius else sagitta - radius
    val centreY = topPx + half
    // Straight out from the centre towards the screen's middle: left is 270, right is 90.
    val outward = if (rightSide) 270f else 90f
    return OneHandedArc(
        centreX = centreX,
        centreY = centreY,
        radiusPx = radius,
        startDeg = outward - halfSweepDeg,
        sweepDeg = halfSweepDeg * 2f,
    )
}

/** Where slice [index] of [count] starts and ends, in the ring's own degrees. */
fun sliceBoundsDeg(index: Int, count: Int, gapDeg: Float, startDeg: Float, sweepDeg: Float): Pair<Float, Float> {
    if (count <= 0 || sweepDeg <= 0f) return 0f to 0f
    val sliceSweep = sweepDeg / count
    val half = (sliceSweep - gapDeg.coerceIn(0f, sliceSweep)) / 2f
    val centre = startDeg + index * sliceSweep + sliceSweep / 2f
    return (centre - half) to (centre + half)
}

/** Where the middle of slice [index] points. */
fun sliceCenterDeg(index: Int, count: Int, startDeg: Float, sweepDeg: Float): Float =
    if (count <= 0) 0f else startDeg + index * (sweepDeg / count) + sweepDeg / count / 2f

/** The slice of [count] a direction falls on inside a band, or -1 in a gap or outside the arc. */
fun bandIndex(
    angleDeg: Float,
    startDeg: Float,
    sweepDeg: Float,
    count: Int,
    gapDeg: Float,
): Int {
    if (count <= 0 || sweepDeg <= 0f) return -1
    val relative = ((angleDeg - startDeg) % 360f + 360f) % 360f
    if (relative > sweepDeg) return -1
    val sliceSweep = sweepDeg / count
    val index = (relative / sliceSweep).toInt().coerceIn(0, count - 1)
    val centre = startDeg + index * sliceSweep + sliceSweep / 2f
    val offset = abs(shortestSignedAngle(angleDeg - centre))
    val usableHalf = (sliceSweep - gapDeg.coerceIn(0f, sliceSweep)) / 2f
    return if (offset <= usableHalf) index else -1
}

/**
 * What a screen point lands on.
 *
 * The outer band is tested first because it is the smaller target and the one a thumb reaches for
 * last; the hole in the middle belongs to no slice, and neither does the space between the bands.
 * [slackPx] widens each band by a few pixels, because a finger is not a point and a slice that
 * needs a pixel-perfect hit is a slice that does not work.
 */
/**
 * What a thumb is over while it slides, in the model the ring is built on: a drag, not a tap.
 *
 * The whole slice is the target for the whole gesture. A point inside the ring's outer edge and
 * outside its hole belongs to a slice, whatever its distance from the band's centre line, so
 * there is no dead ring between the hole and the band and no slack to miss by. The hole itself is
 * the centre, which is its own target, and anything beyond the outer edge is nothing: releasing
 * there cancels.
 *
 * [pick] stays as the strict band test for the edge arc, where the band really is a line.
 */
fun pickSlide(layout: OneHandedLayout, x: Float, y: Float): OneHandedPick {
    val dx = x - layout.centreX
    val dy = y - layout.centreY
    val distance = distance(dx, dy)
    val angle = angleDeg(dx, dy)

    if (layout.outerCount > 0 && layout.outerBandPx > 0f) {
        val outerInner = layout.outerPathRadiusPx - layout.outerBandPx / 2f
        if (distance >= outerInner) {
            val index = bandIndex(angle, layout.startDeg, layout.sweepDeg, layout.outerCount, layout.gapDeg)
            return OneHandedPick(outer = true, index = index)
        }
    }

    if (layout.holePx > 0f && distance < layout.holePx) return OneHandedPick(false, -1)

    val outerEdge = layout.pathRadiusPx + layout.bandPx / 2f
    if (distance > outerEdge) return OneHandedPick(false, -1)

    val index = bandIndex(angle, layout.startDeg, layout.sweepDeg, layout.count, layout.gapDeg)
    return OneHandedPick(outer = false, index = index)
}

fun pick(layout: OneHandedLayout, x: Float, y: Float, slackPx: Float = 0f): OneHandedPick {
    val dx = x - layout.centreX
    val dy = y - layout.centreY
    val distance = distance(dx, dy)
    val angle = angleDeg(dx, dy)

    if (layout.outerCount > 0 && layout.outerBandPx > 0f) {
        val half = layout.outerBandPx / 2f + slackPx
        if (abs(distance - layout.outerPathRadiusPx) <= half) {
            val index = bandIndex(angle, layout.startDeg, layout.sweepDeg, layout.outerCount, layout.gapDeg)
            if (index >= 0) return OneHandedPick(outer = true, index = index)
        }
    }

    if (layout.holePx > 0f && distance < layout.holePx / 2f) return OneHandedPick(false, -1)

    val half = layout.bandPx / 2f + slackPx
    if (abs(distance - layout.pathRadiusPx) > half) return OneHandedPick(false, -1)
    val index = bandIndex(angle, layout.startDeg, layout.sweepDeg, layout.count, layout.gapDeg)
    return OneHandedPick(outer = false, index = index)
}
}

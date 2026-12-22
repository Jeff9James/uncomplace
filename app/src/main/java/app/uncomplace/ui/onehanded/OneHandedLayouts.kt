package app.uncomplace.ui.onehanded

import androidx.compose.ui.geometry.Offset
import app.uncomplace.data.OneHandedRingForm
import app.uncomplace.onehanded.OneHandedGeometry.OneHandedArc
import app.uncomplace.onehanded.OneHandedGeometry.OneHandedLayout
import kotlin.math.abs

/** A degree in radians, as a Float, so an angle never turns into a Double on the way to a point. */
private const val DEGREES_TO_RADIANS = 0.017453292f

/**
 * Where a ring's bands are, in pixels, from the setup and its theme's form.
 *
 * This is the one place that turns "a ring of this size with this hole and this theme" into the
 * numbers both the drawing and the hit test use. It is written once because the home screen's
 * layer and the accessibility overlay both draw the same ring, and a ring whose hit test
 * disagrees with its picture is a bug nobody can see in a screenshot.
 *
 * A circle is the ring as it has always been drawn: slice 0 straight up, slices clockwise from
 * there, the band between the middle and the outer edge. An edge-filling ring is a bow whose
 * chord is the edge of the screen, with its slices spread along that stretch of a much larger
 * circle.
 */
object OneHandedLayouts {

    /** The edge-filling band's thickness, as a fraction of the ring's own size. */
    const val EDGE_BAND_FRACTION = 0.30f

    /** The space between the two bands, as a fraction of the inner band's thickness. */
    const val BAND_GAP_FRACTION = 0.14f

    /** The outer band is a rim, not a second ring of the same weight. */
    const val OUTER_BAND_FRACTION = 0.62f

    fun of(
        center: Offset,
        radiusPx: Float,
        holePx: Float,
        gapDeg: Float,
        count: Int,
        form: OneHandedRingForm,
        outerCount: Int,
        arc: OneHandedArc? = null,
        edgeBandPx: Float = 0f,
    ): OneHandedLayout {
        if (arc != null) {
            val band = edgeBandPx.coerceAtLeast(1f)
            val outerBand = band * OUTER_BAND_FRACTION
            return OneHandedLayout(
                centreX = arc.centreX,
                centreY = arc.centreY,
                pathRadiusPx = arc.radiusPx,
                bandPx = band,
                startDeg = arc.startDeg,
                sweepDeg = arc.sweepDeg,
                gapDeg = gapDeg,
                count = count,
                holePx = 0f,
                outerPathRadiusPx = arc.radiusPx + band / 2f + band * BAND_GAP_FRACTION + outerBand / 2f,
                outerBandPx = if (outerCount > 0) outerBand else 0f,
                outerCount = outerCount,
            )
        }

        val smallestMiddle = holePx * 0.25f
        val middle = (holePx * form.holeScale)
            .coerceIn(smallestMiddle, maxOf(smallestMiddle, radiusPx * 0.9f))
        val band = (radiusPx - middle).coerceAtLeast(1f)
        val pathRadius = middle + band / 2f
        val outerBand = band * OUTER_BAND_FRACTION
        return OneHandedLayout(
            centreX = center.x,
            centreY = center.y,
            pathRadiusPx = pathRadius,
            bandPx = band,
            // Slice 0 starts half a slice before straight up, which puts its middle at 0 and every
            // other slice where it has always been.
            startDeg = if (count <= 0) 0f else -180f / count,
            sweepDeg = 360f,
            gapDeg = gapDeg,
            count = count,
            holePx = holePx,
            outerPathRadiusPx = pathRadius + band / 2f + band * BAND_GAP_FRACTION + outerBand / 2f,
            outerBandPx = if (outerCount > 0) outerBand else 0f,
            outerCount = outerCount,
        )
    }

    /**
     * The same bands with a different number of slices, which is what descending into a ring
     * changes. A circle's slice 0 starts half a slice before straight up, so its start moves with
     * the count; a bow's does not.
     */
    fun recount(
        layout: OneHandedLayout,
        count: Int,
        outerCount: Int,
        gapDeg: Float = layout.gapDeg,
    ): OneHandedLayout = layout.copy(
        count = count,
        outerCount = outerCount,
        outerBandPx = if (outerCount > 0) layout.outerBandPx else 0f,
        startDeg = if (layout.sweepDeg >= 359f) {
            if (count <= 0) 0f else -180f / count
        } else {
            layout.startDeg
        },
        gapDeg = gapDeg,
    )

    /**
     * The point the ring's own label sits on when the ring fills the edge: the apex of the bow,
     * which is the one place on an arc that is not one of its slices.
     */
    fun edgeApex(arc: OneHandedArc, bandPx: Float): Offset {
        val radians = (arc.startDeg + arc.sweepDeg / 2f) * DEGREES_TO_RADIANS
        val radius = arc.radiusPx - bandPx / 2f
        return Offset(
            x = arc.centreX + kotlin.math.sin(radians) * radius,
            y = arc.centreY - kotlin.math.cos(radians) * radius,
        )
    }

    /** How much room a band's tile needs, so a tile never draws outside its band. */
    fun tilePx(bandPx: Float, form: OneHandedRingForm): Float = bandPx * form.tileScale

    /** Whether a point is anywhere on either band, for the ring's own "did the finger miss". */
    fun onBand(layout: OneHandedLayout, x: Float, y: Float, slackPx: Float = 0f): Boolean {
        val dx = x - layout.centreX
        val dy = y - layout.centreY
        val distance = kotlin.math.hypot(dx, dy)
        if (abs(distance - layout.pathRadiusPx) <= layout.bandPx / 2f + slackPx) return true
        if (layout.outerCount > 0 && layout.outerBandPx > 0f) {
            return abs(distance - layout.outerPathRadiusPx) <= layout.outerBandPx / 2f + slackPx
        }
        return false
    }
}

package app.uncomplace.capsule

import kotlin.math.roundToInt

/**
 * The capsule's shape. The names are the ones a person picks from in settings, and they are what
 * gets persisted, so an id never changes once it has shipped.
 */
enum class CapsuleShape(val id: String, val label: String) {
    Pill("pill", "Pill"),
    Squircle("squircle", "Squircle"),
    Round("round", "Round"),
    Notch("notch", "Notch bar"),
    ;

    companion object {
        fun fromId(id: String?): CapsuleShape = entries.firstOrNull { it.id == id } ?: Pill
    }
}

/** How big the capsule is drawn. [scale] multiplies both the width and the height. */
enum class CapsuleSize(val id: String, val label: String, val scale: Float) {
    Small("small", "Small", 0.85f),
    Medium("medium", "Medium", 1f),
    Large("large", "Large", 1.15f),
    Wide("wide", "Wide", 1.3f),
    ;

    companion object {
        fun fromId(id: String?): CapsuleSize = entries.firstOrNull { it.id == id } ?: Medium
    }
}

/**
 * Where the capsule is and how big it is, in pixels. Everything the window needs comes from here,
 * so the maths can be tested without a device.
 */
data class CapsuleMetrics(
    val widthPx: Int,
    val heightPx: Int,
    val cornerPx: Int,
    val centerXPx: Int,
    val topPx: Int,
)

object CapsuleGeometry {

    const val EXPANDED_WIDTH_DP = 344f
    const val EXPANDED_HEIGHT_DP = 176f
    const val EXPANDED_CORNER_DP = 28f
    const val SCREEN_MARGIN_DP = 16f
    const val NOTCH_CORNER_DP = 12f

    /** Collapsed width and height in dp, before the size scale. Round is square on purpose. */
    fun collapsedBase(shape: CapsuleShape): Pair<Float, Float> = when (shape) {
        CapsuleShape.Pill -> 116f to 30f
        CapsuleShape.Squircle -> 104f to 34f
        CapsuleShape.Round -> 34f to 34f
        CapsuleShape.Notch -> 168f to 26f
    }

    fun collapsedCornerDp(shape: CapsuleShape, heightDp: Float): Float = when (shape) {
        CapsuleShape.Pill, CapsuleShape.Round -> heightDp / 2f
        CapsuleShape.Squircle -> heightDp * 0.38f
        CapsuleShape.Notch -> NOTCH_CORNER_DP
    }

    /**
     * The collapsed pill, measured from the cutout. Its top edge is the cutout's top edge, its
     * centre is the cutout's centre, and it is never smaller than the cutout, so at Position 0dp
     * there is no gap between the two and the camera is covered. The offsets are the person's own
     * nudge, in dp, applied from there. A display that reports no cutout keeps the shape's own
     * size and the screen's centre, and sits at [CapsuleCutout.top], which the service sets to the
     * status bar's height.
     */
    fun collapsed(
        density: Float,
        shape: CapsuleShape,
        size: CapsuleSize,
        screenWidthPx: Int,
        cutout: CapsuleCutout,
        offsetXDp: Int,
        offsetYDp: Int,
    ): CapsuleMetrics {
        val (baseWidthDp, baseHeightDp) = collapsedBase(shape)
        val widthDp = baseWidthDp * size.scale
        val heightDp = baseHeightDp * size.scale
        val baseWidthPx = (widthDp * density).roundToInt()
        val baseHeightPx = (heightDp * density).roundToInt()

        // The cutout is the floor. A pill is wider than a punch-hole and keeps its own width; the
        // notch bar is drawn to the cutout's width so it sits on it like a notch; every shape is
        // at least as tall as the cutout, so the camera is never left uncovered beside the pill.
        val widthPx = when {
            cutout.isEmpty -> baseWidthPx
            shape == CapsuleShape.Notch -> cutout.widthPx
            else -> baseWidthPx.coerceAtLeast(cutout.widthPx)
        }
        val heightPx = baseHeightPx.coerceAtLeast(if (cutout.isEmpty) 0 else cutout.heightPx)
        // A pill and a round shape are semicircular at the ends: their corner is half the height
        // that was actually drawn, in pixels, so it stays a true semicircle when the cutout
        // raises the height. The other shapes keep their own dp corner.
        val cornerPx = when (shape) {
            CapsuleShape.Pill, CapsuleShape.Round -> heightPx / 2
            else -> (collapsedCornerDp(shape, heightPx / density) * density).roundToInt()
        }
        return CapsuleMetrics(
            widthPx = widthPx,
            heightPx = heightPx,
            cornerPx = cornerPx,
            centerXPx = (if (cutout.isEmpty) screenWidthPx / 2 else cutout.centerXPx) +
                (offsetXDp * density).roundToInt(),
            // Top edge on the cutout's top edge. Position only nudges it from there.
            topPx = (cutout.top + offsetYDp * density).roundToInt().coerceAtLeast(0),
        )
    }

    /** The expanded card. It never reaches the screen edges, however wide the screen is. */
    fun expanded(
        density: Float,
        screenWidthPx: Int,
        cutout: CapsuleCutout,
        offsetXDp: Int,
        offsetYDp: Int,
    ): CapsuleMetrics {
        val margin = (SCREEN_MARGIN_DP * density).roundToInt()
        val wanted = (EXPANDED_WIDTH_DP * density).roundToInt()
        return CapsuleMetrics(
            widthPx = wanted.coerceAtMost((screenWidthPx - 2 * margin).coerceAtLeast(margin)),
            heightPx = (EXPANDED_HEIGHT_DP * density).roundToInt(),
            cornerPx = (EXPANDED_CORNER_DP * density).roundToInt(),
            centerXPx = (if (cutout.isEmpty) screenWidthPx / 2 else cutout.centerXPx) +
                (offsetXDp * density).roundToInt(),
            topPx = (cutout.top + offsetYDp * density).roundToInt().coerceAtLeast(0),
        )
    }
}

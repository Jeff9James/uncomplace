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

    /** The closed capsule is the cutout plus this much on each side, and this far beneath it. */
    const val CLOSED_MARGIN_X_DP = 6f
    const val CLOSED_MARGIN_Y_DP = 3f
    const val CLOSED_GAP_DP = 4f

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

        // The closed capsule is the camera cutout plus a hair, sitting directly under it. The
        // cutout decides both its size and its place; the shape and size settings only widen or
        // narrow the margin around it. Nothing here is an offset from the top of the screen.
        val marginX = (CLOSED_MARGIN_X_DP * size.scale * density).roundToInt()
        val marginY = (CLOSED_MARGIN_Y_DP * size.scale * density).roundToInt()
        val widthPx = if (cutout.isEmpty) baseWidthPx else cutout.widthPx + 2 * marginX
        val heightPx = if (cutout.isEmpty) baseHeightPx else cutout.heightPx + 2 * marginY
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
            // The window starts at the cutout's own top edge, which is where the island draws from:
            // the pill sits on the punch hole, centred on it, rather than hanging below it. The
            // drawing inside this window places itself from the same line, so the two cannot
            // disagree about where the camera is. Position still nudges it, and never above zero.
            topPx = ((if (cutout.isEmpty) 0 else cutout.top) + offsetYDp * density)
                .roundToInt().coerceAtLeast(0),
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

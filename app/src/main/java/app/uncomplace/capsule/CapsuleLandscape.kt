package app.uncomplace.capsule

import kotlin.math.roundToInt

/**
 * The camera cutout in screen pixels, as the display reports it. It is a plain data class rather
 * than an `android.graphics.Rect` so the geometry below can be tested on the JVM.
 */
data class CapsuleCutout(
    val left: Int = 0,
    val top: Int = 0,
    val right: Int = 0,
    val bottom: Int = 0,
) {
    val widthPx: Int get() = (right - left).coerceAtLeast(0)
    val heightPx: Int get() = (bottom - top).coerceAtLeast(0)
    val centerXPx: Int get() = (left + right) / 2
    val centerYPx: Int get() = (top + bottom) / 2

    /** The display reported no rect: nothing is known about where the camera is. */
    val isEmpty: Boolean get() = widthPx <= 0 || heightPx <= 0
}

/** Which screen edge the cutout sits on. A portrait phone answers [Top]; a landscape one, Left. */
enum class CapsuleEdge { Left, Right, Top, None }

/**
 * Where the overlay window goes, in the terms a `WindowManager.LayoutParams` understands.
 *
 * [fromStart] says what [xPx] means: with true it is a distance from the left edge and the window
 * is laid out with `TOP or START`; with false it is a nudge from the horizontal centre and the
 * window uses `TOP or CENTER_HORIZONTAL`, which is the portrait arrangement that already ships.
 */
data class CapsuleFrame(
    val fromStart: Boolean,
    val xPx: Int,
    val yPx: Int,
    val maxCardWidthPx: Int,
    val maxCardHeightPx: Int,
)

/**
 * Row A8: the landscape layout.
 *
 * In portrait the capsule hangs under the cutout at the top centre. Turn the phone and the same
 * cutout is now on the left edge, halfway down, so the old build drew the pill in a place the
 * camera was not, and the card was a 344 dp column clamped into a 2400 px wide screen: a phone
 * laid on its side got a portrait card in the middle of nowhere.
 *
 * The designed answer ([CapsuleLandscapeMode.Edge]) moves the pill to the cutout's new edge,
 * centres it on the camera it is drawn around, and gives the card the room the screen has
 * horizontally: up to 480 dp wide, capped at 72% of the screen's height so it never covers the
 * content behind it. [CapsuleLandscapeMode.Top] keeps the portrait arrangement for anyone who
 * wants it, and [CapsuleLandscapeMode.Off] is the old behaviour, kept so the setting can be
 * compared rather than argued about.
 */
object CapsuleLandscape {

    /** Gap between the cutout and the pill, and between the pill and the screen edges. */
    const val EDGE_GAP_DP = 8f

    /** The widest the card is allowed to be in landscape, whatever the screen offers. */
    const val CARD_MAX_WIDTH_DP = 480f

    /** The tallest the card is allowed to be, as a fraction of the screen's height. */
    const val CARD_MAX_HEIGHT_FRACTION = 0.72f

    fun isLandscape(rotationDegrees: Int): Boolean =
        rotationDegrees == 90 || rotationDegrees == 270

    /**
     * Which edge the cutout belongs to. A cutout that touches the left or right edge is a side
     * cutout (a phone on its side); one that touches the top is a notch; anything else, or none
     * at all, is [CapsuleEdge.None] and the capsule stays where portrait puts it.
     */
    fun edgeOf(cutout: CapsuleCutout?, screenWidthPx: Int, screenHeightPx: Int): CapsuleEdge {
        val rect = cutout ?: return CapsuleEdge.None
        if (rect.widthPx <= 0 || rect.heightPx <= 0) return CapsuleEdge.None
        val tolerance = (screenWidthPx.coerceAtLeast(screenHeightPx) * 0.02f).roundToInt()
        return when {
            rect.left <= tolerance && rect.heightPx > rect.widthPx -> CapsuleEdge.Left
            rect.right >= screenWidthPx - tolerance && rect.heightPx > rect.widthPx ->
                CapsuleEdge.Right
            rect.top <= tolerance -> CapsuleEdge.Top
            else -> CapsuleEdge.None
        }
    }

    /**
     * The window's place and the card's limits for this screen.
     *
     * [pillWidthPx] and [pillHeightPx] are the collapsed capsule at the size the person chose, so
     * the pill can be centred on the cutout without the geometry guessing its size.
     */
    fun frame(
        mode: CapsuleLandscapeMode,
        rotationDegrees: Int,
        screenWidthPx: Int,
        screenHeightPx: Int,
        cutout: CapsuleCutout?,
        density: Float,
        offsetXDp: Int,
        offsetYDp: Int,
        pillWidthPx: Int,
        pillHeightPx: Int,
    ): CapsuleFrame {
        val margin = (EDGE_GAP_DP * density).roundToInt().coerceAtLeast(0)
        val nudgeX = (offsetXDp * density).roundToInt()
        val nudgeY = (offsetYDp * density).roundToInt()
        // The capsule's top edge is the cutout's top edge, so at Position 0 the two share a line
        // and the pill covers the camera it is drawn around. Reading the cutout's bottom here is
        // what left a whole cutout-height gap under the camera.
        val topY = ((cutout?.top ?: 0) + nudgeY).coerceAtLeast(0)
        val edge = edgeOf(cutout, screenWidthPx, screenHeightPx)
        // Follow the camera sideways only when it is on the top edge. A cutout on a side edge is
        // the landscape case below, and pulling the portrait arrangement towards it would put the
        // pill off the screen.
        val toCutoutX = if (cutout != null && edge == CapsuleEdge.Top) {
            cutout.centerXPx - screenWidthPx / 2
        } else {
            0
        }
        val centredWidth = (screenWidthPx - 2 * margin).coerceAtLeast(margin)
        val portraitish = CapsuleFrame(
            fromStart = false,
            xPx = toCutoutX + nudgeX,
            yPx = topY,
            maxCardWidthPx = minOf(centredWidth, (CARD_MAX_WIDTH_DP * density).roundToInt()),
            maxCardHeightPx = (screenHeightPx - topY - margin).coerceAtLeast(margin),
        )

        if (!isLandscape(rotationDegrees)) return portraitish
        if (mode == CapsuleLandscapeMode.Off) return portraitish

        if (mode == CapsuleLandscapeMode.Top || cutout == null ||
            edge == CapsuleEdge.Top || edge == CapsuleEdge.None
        ) {
            return portraitish
        }

        val gap = (EDGE_GAP_DP * density).roundToInt()
        val x = when (edge) {
            CapsuleEdge.Left -> (cutout.right + gap).coerceAtLeast(margin)
            // A right-edge cutout puts the pill to its left, so the card still opens towards the
            // middle of the screen rather than off it.
            CapsuleEdge.Right -> (cutout.left - pillWidthPx - gap).coerceAtLeast(margin)
            else -> margin
        }
        val y = (cutout.centerYPx - pillHeightPx / 2 + nudgeY).coerceIn(margin, screenHeightPx - margin)
        val roomRight = (screenWidthPx - x - margin).coerceAtLeast(margin)
        val cardCap = (CARD_MAX_WIDTH_DP * density).roundToInt()
        return CapsuleFrame(
            fromStart = true,
            xPx = x + nudgeX,
            yPx = y,
            maxCardWidthPx = minOf(roomRight, cardCap),
            maxCardHeightPx = (screenHeightPx * CARD_MAX_HEIGHT_FRACTION).roundToInt()
                .coerceAtMost(screenHeightPx - y - margin)
                .coerceAtLeast(margin),
        )
    }

    /** The card's width: what it asks for, inside what the frame allows. */
    fun cardWidthPx(desiredDp: Float, density: Float, frame: CapsuleFrame): Int {
        val wanted = (desiredDp * density).roundToInt()
        return wanted.coerceAtMost(frame.maxCardWidthPx).coerceAtLeast(1)
    }
}

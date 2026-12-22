package app.uncomplace.filter

import android.content.Context
import android.content.SharedPreferences
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the floating veil button was left: which side of the screen it snapped to, and how far
 * down that side it sat, as a fraction of the screen's height.
 *
 * A fraction rather than a pixel so the button lands in the same place after a rotation or a
 * change of display size, and an edge rather than an x so it never comes back half off screen.
 */
data class BubblePlacement(
    /** 0 is the left edge, 1 the right edge. */
    val edge: Int = 0,
    /** 0 is the top of the screen, 1 the bottom. */
    val yFraction: Float = 0.3f,
)

/**
 * The arithmetic behind the floating button: where a drag ends up, and where a remembered spot
 * is on this screen. Pure functions, so the snapping is tested without a window.
 */
object BubbleSnap {

    /** The gap kept between the button and the screen's edge. */
    const val MARGIN = 12

    /** The spot a release at ([x], [y]) snaps to: the nearest side, at the same height. */
    fun snap(x: Int, y: Int, size: Int, screenWidth: Int, screenHeight: Int): Pair<Int, Int> {
        val left = MARGIN
        val right = (screenWidth - size - MARGIN).coerceAtLeast(left)
        val center = x + size / 2
        val snappedX = if (center <= screenWidth / 2) left else right
        val top = MARGIN
        val bottom = (screenHeight - size - MARGIN).coerceAtLeast(top)
        return snappedX to y.coerceIn(top, bottom)
    }

    /** The placement a release at ([x], [y]) should be remembered as. */
    fun placement(x: Int, y: Int, size: Int, screenWidth: Int, screenHeight: Int): BubblePlacement {
        val (snappedX, snappedY) = snap(x, y, size, screenWidth, screenHeight)
        val edge = if (snappedX <= MARGIN) 0 else 1
        val usable = (screenHeight - size).coerceAtLeast(1)
        return BubblePlacement(edge = edge, yFraction = (snappedY.toFloat() / usable).coerceIn(0f, 1f))
    }

    /** The pixels a remembered placement means on a screen of this size. */
    fun restore(
        placement: BubblePlacement,
        size: Int,
        screenWidth: Int,
        screenHeight: Int,
    ): Pair<Int, Int> {
        val usable = (screenHeight - size).coerceAtLeast(1)
        val y = (placement.yFraction * usable).roundToInt()
        val x = if (placement.edge == 0) {
            MARGIN
        } else {
            (screenWidth - size - MARGIN).coerceAtLeast(MARGIN)
        }
        return snap(x, y, size, screenWidth, screenHeight)
    }

    /** The side a drag is closest to, for the live follow while the finger is down. */
    fun nearestEdge(x: Int, size: Int, screenWidth: Int): Int =
        if (abs(x) < abs(screenWidth - size - x)) 0 else 1
}

/** The remembered spot, kept beside the filter's own settings rather than inside them. */
object BubbleStore {

    private const val PREFS = "uncomplace.filter.bubble"
    private const val KEY_EDGE = "edge"
    private const val KEY_Y = "yFraction"

    private fun prefs(context: Context): SharedPreferences =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun read(context: Context): BubblePlacement {
        val store = prefs(context)
        return BubblePlacement(
            edge = store.getInt(KEY_EDGE, 0),
            yFraction = store.getFloat(KEY_Y, 0.3f),
        )
    }

    fun write(context: Context, placement: BubblePlacement) {
        prefs(context).edit()
            .putInt(KEY_EDGE, placement.edge)
            .putFloat(KEY_Y, placement.yFraction)
            .apply()
    }
}

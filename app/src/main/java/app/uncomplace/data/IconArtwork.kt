package app.uncomplace.data

import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.roundToInt

/**
 * How much of its own bitmap an icon's artwork actually covers.
 *
 * Apps ship two kinds of icon. An adaptive icon fills its bitmap and is shaped by the platform. A
 * legacy icon is a flat picture, and some of those are full bleed while others are a small glyph
 * floating in transparent padding. The launcher has to know which it is holding: full-bleed art
 * must be scaled to cover the mask so its own square corners are cut away by our shape, while a
 * glyph with padding must stay inset so it is not blown up out of proportion.
 */
object IconArtwork {

    /** Below this, the artwork is treated as a glyph with padding rather than a full-bleed image. */
    const val FILLS_EDGES_THRESHOLD = 0.92f

    /**
     * The smaller of the artwork's width and height, as a fraction of the bitmap. One means the
     * opaque pixels reach every edge.
     */
    fun coverage(bitmap: ImageBitmap): Float {
        if (bitmap.width == 0 || bitmap.height == 0) return 0f
        val pixels = runCatching { bitmap.toPixelMap() }.getOrNull() ?: return 1f
        var left = bitmap.width
        var top = bitmap.height
        var right = -1
        var bottom = -1
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                if (pixels[x, y].alpha > ALPHA_OPAQUE) {
                    if (x < left) left = x
                    if (x > right) right = x
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        if (right < left || bottom < top) return 0f
        val widthFraction = (right - left + 1).toFloat() / bitmap.width
        val heightFraction = (bottom - top + 1).toFloat() / bitmap.height
        return minOf(widthFraction, heightFraction)
    }

    /** True when the artwork reaches its own edges and must be covered by the mask, not inset. */
    fun fillsEdges(bitmap: ImageBitmap): Boolean = coverage(bitmap) >= FILLS_EDGES_THRESHOLD

    /**
     * The adaptive icon's foreground layer on its own, rendered on transparent.
     *
     * An adaptive icon is a 108dp canvas whose mark lives in the middle 72dp, so the foreground is
     * drawn at [ADAPTIVE_FOREGROUND_SCALE] times the icon and the mask clips it, which is where
     * the platform puts it. The badged icon wraps the real icon in a layer list, so the search
     * walks the layers rather than assuming the first one. Null for anything that is not an
     * adaptive icon.
     */
    fun foreground(drawable: Drawable?, iconPixels: Int): ImageBitmap? = runCatching {
        val adaptive = adaptiveIn(drawable) ?: return null
        val foreground = adaptive.foreground ?: return null
        val side = (iconPixels * ADAPTIVE_FOREGROUND_SCALE).roundToInt()
        foreground.toBitmap(side, side).asImageBitmap()
    }.getOrNull()

    private fun adaptiveIn(drawable: Drawable?): AdaptiveIconDrawable? {
        when (drawable) {
            null -> return null
            is AdaptiveIconDrawable -> return drawable
            is LayerDrawable -> {
                for (index in 0 until drawable.numberOfLayers) {
                    adaptiveIn(drawable.getDrawable(index))?.let { return it }
                }
            }
        }
        return null
    }

    /**
     * The foreground is rendered at the icon's own size: whatever transform the platform applies
     * to the layers, it applies the same one to the flattened icon, so the mark lands in the same
     * place in both and an outline sits exactly over the mark it outlines.
     */
    const val ADAPTIVE_FOREGROUND_SCALE = 1f

    private const val ALPHA_OPAQUE = 0.08f
}

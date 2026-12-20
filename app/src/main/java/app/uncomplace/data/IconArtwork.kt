package app.uncomplace.data

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap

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

    private const val ALPHA_OPAQUE = 0.08f
}

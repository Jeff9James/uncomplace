package app.uncomplace.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import androidx.collection.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import app.uncomplace.data.IconStyle
import app.uncomplace.data.Palette

/**
 * The icon pack: what a themeset turns an app's own artwork into before it is drawn.
 *
 * A mask only changes the outline of an icon, and nine themes that share one outline still look
 * like one launcher. This is the other half: the theme decides what the artwork inside the mask
 * is made of, and every style here is a real redraw rather than a tint.
 *
 * The work is done once per icon per style and kept in a small cache, because a redraw per frame
 * for a hundred tiles is not affordable. The key includes the colours the style uses, so a theme
 * switch produces new keys and nothing stale is drawn.
 */
object IconRender {

    private val cache = LruCache<String, ImageBitmap>(ICON_CACHE_ENTRIES)

    /** A stable key for one icon under one themeset, so a redraw is never repeated. */
    fun key(
        source: ImageBitmap,
        componentKey: String,
        icon: IconStyle,
        palette: Palette,
        plateColor: Color,
        sizePx: Int,
    ): String = buildString {
        append(componentKey).append('@').append(sizePx).append('|')
        append(icon.style).append('|').append(icon.pixelCells).append('|')
        append(icon.tint).append('|')
        append(palette.primary.toArgb()).append('|')
        append(palette.onSurface.toArgb()).append('|')
        append(plateColor.toArgb()).append('|')
        append(source.width).append('x').append(source.height)
    }

    /**
     * The artwork as the theme draws it.
     *
     * [plateColor] is what sits behind the icon: the plate when the theme asks for one, the
     * theme's ground when it does not. `outline` punches it back through the silhouette, so an
     * outline icon is an outline of the app's own shape and not a stroke around a box.
     */
    fun render(
        source: ImageBitmap,
        componentKey: String,
        icon: IconStyle,
        palette: Palette,
        plateColor: Color,
        sizePx: Int,
    ): ImageBitmap {
        val key = key(source, componentKey, icon, palette, plateColor, sizePx)
        cache.get(key)?.let { return it }
        val rendered = runCatching {
            draw(source, icon, palette, plateColor, sizePx)
        }.getOrDefault(source)
        cache.put(key, rendered)
        return rendered
    }

    /** Drops every redraw, for a package update or a wallpaper change of palette. */
    fun clear() = cache.evictAll()

    private fun draw(
        source: ImageBitmap,
        icon: IconStyle,
        palette: Palette,
        plateColor: Color,
        sizePx: Int,
    ): ImageBitmap {
        val src = source.asAndroidBitmap()
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val dst = Rect(0, 0, sizePx, sizePx)
        val ink = palette.onSurface

        when (icon.style) {
            IconStyle.STYLE_MONOCHROME -> canvas.drawBitmap(src, null, dst, silhouette(ink))

            IconStyle.STYLE_DUOTONE -> canvas.drawBitmap(
                src,
                null,
                dst,
                Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(duotone(palette.primary, palette.secondary))
                },
            )

            IconStyle.STYLE_OUTLINE -> {
                canvas.drawBitmap(src, null, dst, silhouette(ink))
                // The interior: the same silhouette, smaller, replacing what is under it. A ring
                // of the artwork's own outline, not a border around a square.
                val inset = sizePx * (1f - OUTLINE_INTERIOR) / 2f
                val inner = Rect(
                    inset.toInt(),
                    inset.toInt(),
                    (sizePx - inset).toInt(),
                    (sizePx - inset).toInt(),
                )
                canvas.drawBitmap(
                    src,
                    null,
                    inner,
                    silhouette(plateColor).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC) },
                )
            }

            IconStyle.STYLE_PIXEL -> {
                val cells = icon.pixelCells.coerceIn(6, 24)
                val small = Bitmap.createBitmap(cells, cells, Bitmap.Config.ARGB_8888)
                Canvas(small).drawBitmap(
                    src,
                    null,
                    Rect(0, 0, cells, cells),
                    Paint(Paint.FILTER_BITMAP_FLAG).apply { isAntiAlias = true },
                )
                // Nearest neighbour on the way back up: every cell is one flat square, which is
                // what makes it read as a pixel icon rather than as a small photograph.
                canvas.drawBitmap(
                    small,
                    null,
                    dst,
                    Paint().apply {
                        isFilterBitmap = false
                        isAntiAlias = false
                        if (icon.tint) colorFilter = PorterDuffColorFilter(palette.primary.toArgb(), PorterDuff.Mode.SRC_IN)
                    },
                )
                small.recycle()
            }

            else -> if (icon.tint) {
                canvas.drawBitmap(src, null, dst, silhouette(palette.primary))
            } else {
                canvas.drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
        return out.asImageBitmap()
    }

    /** The artwork's alpha, painted in one colour: a monochrome icon pack in one line. */
    private fun silhouette(color: Color): Paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        isAntiAlias = true
        colorFilter = PorterDuffColorFilter(color.toArgb(), PorterDuff.Mode.SRC_IN)
    }

    /**
     * Light and dark mapped onto two colours.
     *
     * The matrix takes each pixel's luminance (Rec. 709, the one Android's own greyscale uses)
     * and writes the colour that far along the line from [shadow] to [highlight]. Alpha is left
     * alone, so a transparent icon stays transparent.
     */
    private fun duotone(shadow: Color, highlight: Color): ColorMatrix {
        val dr = highlight.red - shadow.red
        val dg = highlight.green - shadow.green
        val db = highlight.blue - shadow.blue
        return ColorMatrix(
            floatArrayOf(
                dr * LUMA_R, dr * LUMA_G, dr * LUMA_B, 0f, shadow.red * 255f,
                dg * LUMA_R, dg * LUMA_G, dg * LUMA_B, 0f, shadow.green * 255f,
                db * LUMA_R, db * LUMA_G, db * LUMA_B, 0f, shadow.blue * 255f,
                0f, 0f, 0f, 1f, 0f,
            ),
        )
    }

    private const val LUMA_R = 0.2126f
    private const val LUMA_G = 0.7152f
    private const val LUMA_B = 0.0722f

    /** How much of the icon the outline style keeps inside its ring. */
    private const val OUTLINE_INTERIOR = 0.84f

    private const val ICON_CACHE_ENTRIES = 256
}

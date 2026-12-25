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
 * The hard case is a real adaptive icon, which is what almost every app on the phone ships: an
 * opaque background layer edge to edge with the glyph drawn on top. A colour filter that replaces
 * every opaque pixel turns that into a flat square of one colour - the bug he saw on his own
 * screen. So every pack here keeps the artwork's own light and dark:
 *
 * - `monochrome` maps each pixel's luminance into the theme's ink, so a dark background stays dark
 *   and a bright glyph stays bright. One colour, and the app is still recognisable.
 * - `duotone` maps the same luminance onto two colours, the accent at the dark end and the second
 *   accent at the light end.
 * - `outline` draws the glyph's edge and nothing else. It needs to know which pixels are the glyph,
 *   so it uses the adaptive icon's foreground layer when the launcher could read one, and falls
 *   back to a brightness threshold on the flattened icon when it could not.
 * - `pixel` samples the artwork down to a grid of cells and draws them back as flat squares, which
 *   keeps the glyph's colours and shape at a coarser resolution.
 *
 * The work is done once per icon per style and kept in a small cache. The key includes the colours
 * the style uses, so a theme switch produces new keys and nothing stale is drawn.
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
        hasGlyph: Boolean,
    ): String = buildString {
        append(componentKey).append('@').append(sizePx).append('|')
        append(icon.style).append('|').append(icon.pixelCells).append('|')
        append(icon.tint).append('|').append(hasGlyph).append('|')
        append(palette.primary.toArgb()).append('|')
        append(palette.onSurface.toArgb()).append('|')
        append(palette.secondary.toArgb()).append('|')
        append(plateColor.toArgb()).append('|')
        append(source.width).append('x').append(source.height)
    }

    /**
     * The artwork as the theme draws it.
     *
     * [glyph] is the adaptive icon's foreground layer on its own, when the launcher could read it:
     * the app's mark with nothing behind it. It is what makes an outline icon an outline of the
     * app's own shape rather than a border around a square. [plateColor] is what sits behind the
     * icon, which the outline style punches back through the middle.
     */
    fun render(
        source: ImageBitmap,
        componentKey: String,
        icon: IconStyle,
        palette: Palette,
        plateColor: Color,
        sizePx: Int,
        glyph: ImageBitmap? = null,
    ): ImageBitmap {
        // A tile can be handed artwork that cannot be drawn: a bitmap the icon cache still holds
        // after something recycled it, or one the package manager returned with no size at all.
        // Drawing that throws inside the frame, and on a phone the whole launcher closes. Nothing
        // drawn is a fault to see and fix; a closed launcher is not.
        if (!isDrawable(source) || sizePx <= 0) return TRANSPARENT
        val safeGlyph = glyph?.takeIf { isDrawable(it) }
        val key = key(source, componentKey, icon, palette, plateColor, sizePx, safeGlyph != null)
        cache.get(key)?.let { return it }
        val rendered = runCatching {
            draw(source, safeGlyph, icon, palette, plateColor, sizePx)
        }.getOrElse { if (isDrawable(source)) source else TRANSPARENT }
        cache.put(key, rendered)
        return rendered
    }

    /** The one transparent pixel a tile draws when its artwork cannot be drawn at all. */
    fun placeholder(): ImageBitmap = TRANSPARENT

    /** True when a bitmap can still be drawn: it exists, it was not recycled, and it has a size. */
    private fun isDrawable(bitmap: ImageBitmap): Boolean = runCatching {
        val android = bitmap.asAndroidBitmap()
        !android.isRecycled && android.width > 0 && android.height > 0
    }.getOrDefault(false)

    /** Drops every redraw, for a package update or a change of palette. */
    fun clear() = cache.evictAll()

    private fun draw(
        source: ImageBitmap,
        glyph: ImageBitmap?,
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
            // A tint and a monochrome pack are the same idea: the app's mark, in one colour.
            IconStyle.STYLE_MONOCHROME -> {
                val mask = markMask(glyph, src)
                if (mask != null) {
                    canvas.drawBitmap(mask, null, dst, silhouette(ink))
                } else {
                    // No mark could be found in this artwork. Painting the plate instead is the
                    // blank-square bug, so the app's own icon is left exactly as it is.
                    canvas.drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                }
            }

            IconStyle.STYLE_DUOTONE -> canvas.drawBitmap(
                src,
                null,
                dst,
                Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = ColorMatrixColorFilter(
                        duotone(palette.primary, palette.secondary),
                    )
                },
            )

            IconStyle.STYLE_OUTLINE -> {
                // The edge of the mark, in the ink, with the middle left hollow: the plate shows
                // through it. The edge is taken from the mark itself, so it lands on the app's own
                // outline wherever that sits inside the icon.
                val mask = markMask(glyph, src)
                if (mask != null) {
                    val ring = edgeOf(mask, (sizePx * OUTLINE_THICKNESS).toInt().coerceAtLeast(1))
                    canvas.drawBitmap(ring, null, dst, silhouette(ink))
                } else {
                    canvas.drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                }
            }

            IconStyle.STYLE_DITHER -> {
                val bit = dithered(src, sizePx, ink)
                canvas.drawBitmap(bit, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                bit.recycle()
            }

            IconStyle.STYLE_THRESHOLD -> {
                val bit = thresholded(src, sizePx, ink)
                canvas.drawBitmap(bit, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                bit.recycle()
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
                        if (icon.tint) {
                            colorFilter = ColorMatrixColorFilter(luminanceInto(palette.primary))
                        }
                    },
                )
                small.recycle()
            }

            else -> if (icon.tint) {
                val mask = markMask(glyph, src)
                if (mask != null) {
                    canvas.drawBitmap(mask, null, dst, silhouette(palette.primary))
                } else {
                    canvas.drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
                }
            } else {
                canvas.drawBitmap(src, null, dst, Paint(Paint.FILTER_BITMAP_FLAG))
            }
        }
        return out.asImageBitmap()
    }

    /**
     * The artwork as a dither: each pixel is inked when its own tone beats the ordered screen's
     * threshold for that cell, so a light mark prints as sparse dots and a heavy one as a dense
     * field. The icon's alpha is the mask, so the shape is the app's own.
     */
    private fun dithered(source: Bitmap, sizePx: Int, ink: Color): Bitmap {
        val scaled = if (source.width == sizePx && source.height == sizePx) {
            source
        } else {
            Bitmap.createScaledBitmap(source, sizePx, sizePx, true)
        }
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)
        val bayer = arrayOf(
            intArrayOf(0, 8, 2, 10),
            intArrayOf(12, 4, 14, 6),
            intArrayOf(3, 11, 1, 9),
            intArrayOf(15, 7, 13, 5),
        )
        val inkArgb = ink.toArgb()
        val outPixels = IntArray(pixels.size)
        // One screen cell is two pixels of the drawn icon, so the dots are visible at 36dp
        // instead of averaging into a flat grey.
        val cellSize = 2
        for (y in 0 until h) {
            for (x in 0 until w) {
                val index = y * w + x
                val pixel = pixels[index]
                val alpha = (pixel ushr 24) and 0xFF
                if (alpha < 40) continue
                // The cell's own average tone is what the screen compares, not one pixel's.
                var sum = 0
                var count = 0
                val y0 = (y / cellSize) * cellSize
                val x0 = (x / cellSize) * cellSize
                for (dy in 0 until cellSize) {
                    for (dx in 0 until cellSize) {
                        val yy = y0 + dy
                        val xx = x0 + dx
                        if (yy < h && xx < w) {
                            val p = pixels[yy * w + xx]
                            if (((p ushr 24) and 0xFF) >= 40) {
                                val r = (p shr 16) and 0xFF
                                val g = (p shr 8) and 0xFF
                                val b = p and 0xFF
                                sum += (r * 299 + g * 587 + b * 114) / 1000
                                count++
                            }
                        }
                    }
                }
                val luma = if (count == 0) 0 else sum / count
                val threshold = (bayer[(y / cellSize) % 4][(x / cellSize) % 4] + 0.5f) * 255f / 16f
                if (luma > threshold) {
                    outPixels[index] = (alpha shl 24) or (inkArgb and 0x00FFFFFF)
                }
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()
        return out
    }

    /**
     * One bit per pixel, in the ink, on the theme's ground.
     *
     * The midpoint is the icon's own: the middle of the luminance range its visible pixels cover,
     * so a pale icon is not thresholded away and a dark one is not flooded. A glyph that arrives as
     * artwork with transparency (most marks) keeps its alpha as the mask and is painted in the ink
     * whole, because there is no second tone in it to split.
     */
    private fun thresholded(source: Bitmap, sizePx: Int, ink: Color): Bitmap {
        val scaled = if (source.width == sizePx && source.height == sizePx) {
            source
        } else {
            Bitmap.createScaledBitmap(source, sizePx, sizePx, true)
        }
        val w = scaled.width
        val h = scaled.height
        val pixels = IntArray(w * h)
        scaled.getPixels(pixels, 0, w, 0, 0, w, h)

        var opaque = 0
        var minLuma = 255
        var maxLuma = 0
        for (pixel in pixels) {
            if (((pixel ushr 24) and 0xFF) < 128) continue
            opaque++
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            val luma = (r * 299 + g * 587 + b * 114) / 1000
            if (luma < minLuma) minLuma = luma
            if (luma > maxLuma) maxLuma = luma
        }
        val inkArgb = ink.toArgb()
        val inkAlpha = (inkArgb ushr 24) and 0xFF
        // A mark that is mostly transparent is drawn as its own shape: there is one tone in it.
        val isGlyph = opaque * 100 < pixels.size * 60
        val midpoint = (minLuma + maxLuma) / 2

        // The mark is the minority tone: an icon that is a dark plate with a light glyph would
        // otherwise threshold into one solid block of ink, which is a plate, not a mark.
        var above = 0
        var below = 0
        if (!isGlyph) {
            for (pixel in pixels) {
                if (((pixel ushr 24) and 0xFF) < 40) continue
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                if (((r * 299 + g * 587 + b * 114) / 1000) >= midpoint) above++ else below++
            }
        }
        val paintAbove = !isGlyph && above <= below

        val outPixels = IntArray(pixels.size)
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val alpha = (pixel ushr 24) and 0xFF
            if (alpha < 40) continue
            val keep = if (isGlyph) {
                true
            } else {
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                (((r * 299 + g * 587 + b * 114) / 1000) >= midpoint) == paintAbove
            }
            if (keep) {
                outPixels[index] = (alpha * inkAlpha / 255 shl 24) or (inkArgb and 0x00FFFFFF)
            }
        }
        val out = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        out.setPixels(outPixels, 0, w, 0, 0, w, h)
        if (scaled !== source) scaled.recycle()
        return out
    }

    /** The artwork's alpha, painted in one colour: for a mask that is already just a shape. */
    private fun silhouette(color: Color): Paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
        isAntiAlias = true
        colorFilter = PorterDuffColorFilter(color.toArgb(), PorterDuff.Mode.SRC_IN)
    }

    /**
     * One colour, keeping the artwork's own light and dark.
     *
     * A plain tint replaces every opaque pixel with one colour, and an adaptive icon's background
     * layer is opaque edge to edge, so the icon became a blank square of the theme's colour on a
     * real phone. This maps each pixel's luminance into the colour instead: a dark background
     * stays dark, a bright glyph stays bright, and the theme still speaks in one colour.
     */
    fun luminanceInto(color: Color): ColorMatrix = ColorMatrix(
        floatArrayOf(
            LUMA_R * color.red, LUMA_G * color.red, LUMA_B * color.red, 0f, 0f,
            LUMA_R * color.green, LUMA_G * color.green, LUMA_B * color.green, 0f, 0f,
            LUMA_R * color.blue, LUMA_G * color.blue, LUMA_B * color.blue, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )

    /**
     * Light and dark mapped onto two colours.
     *
     * The matrix takes each pixel's luminance and writes the colour that far along the line from
     * [shadow] to [highlight]. Alpha is left alone, so a transparent icon stays transparent.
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

    /**
     * The glyph, taken out of a flattened icon by brightness.
     *
     * When the launcher could not read the adaptive icon's foreground layer, the only thing left
     * is the picture: usually a plate with a brighter mark on it. Pixels brighter than
     * [GLYPH_LUMA] are kept and everything else is dropped. A mark darker than its plate loses
     * this test, which is why the foreground layer is preferred whenever there is one.
     */
    private fun brightMask(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        for (index in pixels.indices) {
            val pixel = pixels[index]
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            val luma = (LUMA_R * red + LUMA_G * green + LUMA_B * blue) / 255f
            if (luma < GLYPH_LUMA) pixels[index] = pixel and 0x00FFFFFF
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /**
     * The app's mark on its own: the adaptive icon's foreground layer when the launcher could read
     * one, and otherwise the bright pixels of the flattened artwork. Null when neither gives a
     * mark, which is the signal to leave the artwork alone rather than paint its plate.
     */
    private fun markMask(glyph: ImageBitmap?, source: Bitmap): Bitmap? {
        val fromLayer = glyph?.asAndroidBitmap()
        if (fromLayer != null && isAMark(fromLayer)) return fromLayer
        // A bright plate defeats a brightness mask: the whole icon counts as "bright", the mask
        // becomes the plate, and a mono theme paints a blank square. So the first mask tried is
        // contrast against the icon's own dominant colour, which finds a dark ring on a bright
        // plate as readily as a bright ring on a dark one.
        val fromContrast = contrastMask(source)
        if (isAMark(fromContrast)) return fromContrast
        val fromBrightness = brightMask(source)
        return if (isAMark(fromBrightness)) fromBrightness else null
    }

    /**
     * A mark is a part of the icon, not all of it. A mask that covers nearly the whole icon is the
     * plate wearing the mark's name, and using it is how a theme ends up painting a blank square.
     */
    private fun isAMark(mask: Bitmap): Boolean {
        val width = mask.width
        val height = mask.height
        val pixels = IntArray(width * height)
        mask.getPixels(pixels, 0, width, 0, 0, width, height)
        var inked = 0
        for (pixel in pixels) if ((pixel ushr 24) >= 0x20) inked++
        val coverage = inked.toFloat() / pixels.size
        return coverage > 0.005f && coverage < 0.7f
    }

    /**
     * Everything in the icon that is not the plate's own colour: the mark, whatever its
     * brightness. The plate is the most common colour in the artwork, which is true of every
     * adaptive icon ever shipped.
     */
    private fun contrastMask(source: Bitmap): Bitmap {
        val width = source.width
        val height = source.height
        val pixels = IntArray(width * height)
        source.getPixels(pixels, 0, width, 0, 0, width, height)
        val counts = HashMap<Int, Int>()
        for (pixel in pixels) {
            if ((pixel ushr 24) < 0x20) continue
            val quantised = pixel and 0x00F0F0F0
            counts[quantised] = (counts[quantised] ?: 0) + 1
        }
        val plate = counts.maxByOrNull { it.value }?.key ?: return brightMask(source)
        val plateRed = (plate shr 16) and 0xFF
        val plateGreen = (plate shr 8) and 0xFF
        val plateBlue = plate and 0xFF
        for (index in pixels.indices) {
            val pixel = pixels[index]
            if ((pixel ushr 24) < 0x20) continue
            val red = (pixel shr 16) and 0xFF
            val green = (pixel shr 8) and 0xFF
            val blue = pixel and 0xFF
            val distance = (kotlin.math.abs(red - plateRed) +
                kotlin.math.abs(green - plateGreen) +
                kotlin.math.abs(blue - plateBlue)) / (255f * 3f)
            if (distance < 0.12f) pixels[index] = pixel and 0x00FFFFFF
        }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
    }

    /** True when a mask actually holds something: a mask of nothing is not a mark. */
    private fun hasInk(mask: Bitmap): Boolean {
        val width = mask.width
        val height = mask.height
        val pixels = IntArray(width * height)
        mask.getPixels(pixels, 0, width, 0, 0, width, height)
        for (pixel in pixels) if ((pixel ushr 24) >= 0x20) return true
        return false
    }

    /**
     * The edge of a mask: a pixel is kept when it is opaque and something within [thickness]
     * pixels of it is not. That is an outline of whatever shape the mask holds, drawn rather than
     * scaled, so it works for a glyph that sits off centre as well as one that does not.
     */
    private fun edgeOf(mask: Bitmap, thickness: Int): Bitmap {
        val width = mask.width
        val height = mask.height
        val source = IntArray(width * height)
        mask.getPixels(source, 0, width, 0, 0, width, height)
        val result = IntArray(width * height)
        val alphaThreshold = 0x20
        for (y in 0 until height) {
            for (x in 0 until width) {
                val index = y * width + x
                val pixel = source[index]
                if ((pixel ushr 24) < alphaThreshold) continue
                var onEdge = false
                var step = 1
                while (step <= thickness && !onEdge) {
                    for (dy in -step..step) {
                        for (dx in -step..step) {
                            if (kotlin.math.abs(dx) != step && kotlin.math.abs(dy) != step) continue
                            val nx = x + dx
                            val ny = y + dy
                            val outside = nx < 0 || ny < 0 || nx >= width || ny >= height
                            if (outside || (source[ny * width + nx] ushr 24) < alphaThreshold) {
                                onEdge = true
                                break
                            }
                        }
                        if (onEdge) break
                    }
                    step++
                }
                if (onEdge) result[index] = pixel
            }
        }
        return Bitmap.createBitmap(result, width, height, Bitmap.Config.ARGB_8888)
    }

    private const val LUMA_R = 0.2126f
    private const val LUMA_G = 0.7152f
    private const val LUMA_B = 0.0722f

    /** Brightness at which a flattened icon's pixel counts as the app's mark. */
    private const val GLYPH_LUMA = 0.45f

    /** How thick the outline style's ring is, as a fraction of the icon. */
    private const val OUTLINE_THICKNESS = 0.035f

    private const val ICON_CACHE_ENTRIES = 256

    /**
     * What a tile draws when its artwork cannot be drawn at all.
     *
     * One transparent pixel: it scales to the tile and paints nothing, so the tile keeps its
     * shape and the row keeps its spacing, and the app whose icon is missing is still tappable.
     */
    private val TRANSPARENT: ImageBitmap by lazy {
        Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

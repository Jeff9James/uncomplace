package app.uncomplace.ui.components

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import app.uncomplace.data.IconStyle
import app.uncomplace.data.Palette

/**
 * One app icon, composited the way the platform composites one, and masked exactly once.
 *
 * Everything about an icon's geometry lives here rather than in the tile: the mask radius, the
 * zoom an adaptive icon is drawn at, and the plate a legacy icon sits on. The tile draws the
 * bitmap this returns and nothing else, so a radius that disagrees with the others is a failing
 * test rather than something to notice on a phone.
 *
 * The two cases are the two things an app can ship:
 *
 * - Adaptive (the launcher could read a foreground layer): the flattened 108dp artwork is drawn
 *   at [IconGeometry.ADAPTIVE_ZOOM] and masked. Its background layer covers the cell edge to edge and
 *   its foreground lands at the size the platform gives it. No plate is painted, because the
 *   app's own background layer is the plate.
 * - Legacy (no foreground layer): the artwork has no parallax margin, so it is drawn at the cell's
 *   size over one plate colour, and masked once.
 */
object IconComposition {

    fun render(
        source: ImageBitmap,
        glyph: ImageBitmap?,
        componentKey: String,
        icon: IconStyle,
        palette: Palette,
        plateColor: Color?,
        sizePx: Int,
    ): ImageBitmap {
        if (sizePx <= 0) return IconRender.placeholder()
        val adaptive = glyph != null
        // The pack's redraw, when the theme has one. A plain theme draws the app's own artwork.
        val artwork = if (IconStyle.redrawsArtwork(icon)) {
            IconRender.render(
                source = source,
                componentKey = componentKey,
                icon = icon,
                palette = palette,
                plateColor = plateColor ?: palette.background,
                sizePx = sizePx,
                glyph = glyph,
            )
        } else {
            source
        }
        // A plate in the artwork's own colour, for the sets that want a hard square: the app's
        // rounded corners are in its artwork, not in this mask, so filling behind it with its own
        // centre colour is the only thing that turns it into a square.
        val flatten = if (icon.plate == IconStyle.PLATE_ARTWORK) centreColour(artwork) else null
        return runCatching {
            compose(
                artwork = artwork,
                sizePx = sizePx,
                adaptive = adaptive,
                plateColor = flatten ?: if (adaptive) null else plateColor,
                cornerRadiusDp = icon.cornerRadiusDp,
            )
        }.getOrElse { artwork }
    }

    /** The artwork's own colour at its centre, which is the colour its glyph sits on. */
    private fun centreColour(artwork: ImageBitmap): Color? = runCatching {
        val bitmap = artwork.asAndroidBitmap()
        Color(bitmap.getPixel(bitmap.width / 2, bitmap.height / 2))
    }.getOrNull()

    private fun compose(
        artwork: ImageBitmap,
        sizePx: Int,
        adaptive: Boolean,
        plateColor: Color?,
        cornerRadiusDp: Float,
    ): ImageBitmap {
        val out = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(out)
        val radius = IconGeometry.radiusPx(sizePx, cornerRadiusDp)
        if (radius > 0f) {
            val mask = Path().apply {
                addRoundRect(
                    RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
                    radius,
                    radius,
                    Path.Direction.CW,
                )
            }
            canvas.save()
            canvas.clipPath(mask)
        }

        plateColor?.let { canvas.drawColor(it.toArgb()) }

        val scale = if (adaptive) IconGeometry.ADAPTIVE_ZOOM else IconGeometry.LEGACY_SCALE
        val drawn = (sizePx * scale).toInt()
        val offset = ((sizePx - drawn) / 2f)
        canvas.drawBitmap(
            artwork.asAndroidBitmap(),
            null,
            RectF(offset, offset, offset + drawn, offset + drawn),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        if (radius > 0f) canvas.restore()
        return out.asImageBitmap()
    }
}

package app.uncomplace

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import app.uncomplace.data.IconArtwork
import app.uncomplace.data.IconStyle
import app.uncomplace.data.Palette
import app.uncomplace.fixtures.IconFixtures
import app.uncomplace.ui.components.IconComposition
import app.uncomplace.ui.components.IconGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * The icon geometry, measured rather than eyeballed.
 *
 * The fault on his screen was geometric: a plate with a ring around it, the app's own artwork
 * shrunk inside a second shape, and a foreground that landed wherever the artwork happened to
 * sit. So these tests measure the drawn result, in pixels, at three cell sizes: the corner radius
 * has to be the one constant, nothing may be drawn outside the mask, and the artwork has to land
 * at the platform's scale rather than at whatever size the app's own bitmap suggests.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class IconGeometryTest {

    private val palette = Palette(
        background = Color(0xFF0B0F0C),
        surface = Color(0xFF121A14),
        onSurface = Color(0xFF8CF7A6),
        primary = Color(0xFFFF2E88),
        onPrimary = Color(0xFF20000C),
        secondary = Color(0xFF00E5FF),
        tertiary = Color(0xFFFFE14D),
    )

    private val plain = IconStyle(style = IconStyle.STYLE_PLAIN, shape = "rounded", cornerRadiusDp = 24f)

    private val sizes = listOf(48, 64, 96)

    /** An adaptive icon: the launcher could read its foreground layer. */
    private fun adaptive(): Pair<ImageBitmap, ImageBitmap> {
        val flattened = IconFixtures.adaptiveIconBitmap(144).asImageBitmap()
        val glyph = IconArtwork.foreground(IconFixtures.adaptiveIcon(), 144)!!
        return flattened to glyph
    }

    /** A legacy icon: a flat bitmap with no foreground layer at all. */
    private fun legacy(): ImageBitmap = IconFixtures.legacyGlyphBitmap(144).asImageBitmap()

    private fun compose(source: ImageBitmap, glyph: ImageBitmap?, sizePx: Int): ImageBitmap =
        IconComposition.render(
            source = source,
            glyph = glyph,
            componentKey = "geometry",
            icon = plain,
            palette = palette,
            plateColor = palette.surface,
            sizePx = sizePx,
        )

    private fun everyFixture(sizePx: Int): List<Pair<String, ImageBitmap>> {
        val (flattened, glyph) = adaptive()
        return listOf(
            "adaptive" to compose(flattened, glyph, sizePx),
            "legacy" to compose(legacy(), null, sizePx),
        )
    }

    /** The first opaque pixel along the top edge: for a rounded rect that is the corner radius. */
    private fun measuredRadius(bitmap: ImageBitmap): Int {
        val pixels = bitmap.toPixelMap()
        for (x in 0 until bitmap.width) {
            if (pixels[x, 0].alpha > 0.5f) return x
        }
        return -1
    }

    @Test
    fun everyIconIsMaskedWithTheOneRadius() {
        sizes.forEach { size ->
            // At the top row the pixel centre sits half a pixel down, so a rounded rect of radius
            // r first becomes opaque at x = r - sqrt(r - 0.25). That is the exact geometry of the
            // mask, which is what makes this a measurement rather than a guess.
            val r = IconGeometry.radiusPx(size)
            val expected = r - kotlin.math.sqrt(r - 0.25f)
            everyFixture(size).forEach { (name, drawn) ->
                val measured = measuredRadius(drawn)
                assertTrue(
                    "$name at $size px: nothing opaque on the top edge, the icon did not draw",
                    measured >= 0,
                )
                assertTrue(
                    "$name at $size px: corner radius measured ${measured}px, the constant is ${expected}px",
                    abs(measured - expected) <= 1.5f,
                )
            }
        }
    }

    @Test
    fun nothingIsDrawnOutsideTheMask() {
        sizes.forEach { size ->
            everyFixture(size).forEach { (name, drawn) ->
                val pixels = drawn.toPixelMap()
                val corners = listOf(0 to 0, size - 1 to 0, 0 to size - 1, size - 1 to size - 1)
                corners.forEach { (x, y) ->
                    assertEquals(
                        "$name at $size px drew at the corner ($x,$y), outside the mask",
                        0f,
                        pixels[x, y].alpha,
                        0.01f,
                    )
                }
            }
        }
    }

    /** A square of one colour in the middle of a bitmap of another: a mark with a known size. */
    private fun mark(size: Int, markSide: Int, background: Int, mark: Int): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            Canvas(bitmap).drawColor(background)
            val inset = (size - markSide) / 2
            Canvas(bitmap).drawRect(
                inset.toFloat(),
                inset.toFloat(),
                (inset + markSide).toFloat(),
                (inset + markSide).toFloat(),
                Paint().apply { color = mark },
            )
        }

    /**
     * The adaptive artwork lands at the platform's scale.
     *
     * An adaptive icon is a 108dp canvas masked to its central 72dp, so its content comes out 1.5
     * times larger than its own bitmap. Drawn at 1.0 - which is what the phone was doing - the
     * app's background layer shows as a margin around its foreground and every icon reads as a
     * plate with a picture shrunk inside it. The mark is small enough that the mask cannot clip
     * it, so the number measured is the scale and nothing else.
     */
    @Test
    fun adaptiveArtworkIsDrawnAtThePlatformScale() {
        val size = 144
        val markSide = 24
        val flattened = mark(size, markSide, 0xFF1B3A6B.toInt(), AndroidColor.WHITE).asImageBitmap()
        val glyph = flattened
        val drawn = compose(flattened, glyph, size).asAndroidBitmap()
        val measured = opaqueWidth(drawn, 0xFF1B3A6B.toInt())
        val expected = markSide * IconGeometry.ADAPTIVE_ZOOM
        assertTrue(
            "the mark came out ${measured}px wide, the platform's scale puts it at ${expected}px",
            abs(measured - expected) <= 2f,
        )
    }

    /** A legacy icon has no parallax margin, so it is drawn at the cell's own size. */
    @Test
    fun legacyArtworkIsDrawnAtTheCellSize() {
        val size = 144
        val markSide = 24
        val artwork = mark(size, markSide, AndroidColor.TRANSPARENT, 0xFFFAC828.toInt()).asImageBitmap()
        val drawn = compose(artwork, null, size).asAndroidBitmap()
        val measured = opaqueWidth(drawn, palette.surface.toArgb())
        val corner = Integer.toHexString(drawn.getPixel(1, 1))
        val centre = Integer.toHexString(drawn.getPixel(72, 72))
        val plate = Integer.toHexString(palette.surface.toArgb())
        assertTrue(
            "the legacy mark came out ${measured}px wide, it should be ${markSide}px; corner=$corner centre=$centre plate=$plate",
            abs(measured - markSide) <= 2f,
        )
    }

    /**
     * The width of the pixels that are clearly the mark rather than the ground it sits on.
     *
     * The mask's edge is anti-aliased, so a pixel there is a blend of the mark and the ground and
     * matches neither exactly. Both are excluded: only pixels that are opaque and far enough from
     * the ground colour count, which is what makes the number a measurement of the mark.
     */
    private fun opaqueWidth(bitmap: Bitmap, background: Int): Int {
        var left = bitmap.width
        var right = -1
        val backgroundR = (background shr 16) and 0xFF
        val backgroundG = (background shr 8) and 0xFF
        val backgroundB = background and 0xFF
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                if ((pixel ushr 24) < 0xFA) continue
                val distance = abs(((pixel shr 16) and 0xFF) - backgroundR) +
                    abs(((pixel shr 8) and 0xFF) - backgroundG) +
                    abs((pixel and 0xFF) - backgroundB)
                if (distance < 60) continue
                if (x < left) left = x
                if (x > right) right = x
            }
        }
        return if (right < left) 0 else right - left + 1
    }
}

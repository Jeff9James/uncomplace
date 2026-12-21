package app.uncomplace

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import app.uncomplace.data.IconStyle
import app.uncomplace.data.Palette
import app.uncomplace.ui.components.IconRender
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The icon pack, tested on pixels.
 *
 * A theme that says its icons are monochrome is making a claim about what is drawn, and the only
 * honest way to check it is to draw one and look at the colour that came out. These go through
 * the same function the home screen calls.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class IconRenderTest {

    private val ink = Color(0xFF39FF6A)
    private val accent = Color(0xFFFF2E88)
    private val second = Color(0xFF00E5FF)
    private val palette = Palette(
        background = Color(0xFF000000),
        surface = Color(0xFF111111),
        onSurface = ink,
        primary = accent,
        onPrimary = Color(0xFF20000C),
        secondary = second,
        tertiary = accent,
    )

    private val size = 64

    private fun solid(color: Int): ImageBitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            .also { Canvas(it).drawColor(color) }
            .asImageBitmap()

    /** Red on the left, blue on the right: an artwork with an edge in the middle. */
    private fun split(): ImageBitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            .also { bitmap ->
                val canvas = Canvas(bitmap)
                canvas.drawColor(AndroidColor.RED)
                canvas.drawRect(
                    size / 2f,
                    0f,
                    size.toFloat(),
                    size.toFloat(),
                    android.graphics.Paint().apply { color = AndroidColor.BLUE },
                )
            }
            .asImageBitmap()

    private fun render(icon: IconStyle, source: ImageBitmap = solid(AndroidColor.RED)): ImageBitmap =
        IconRender.render(
            source = source,
            // The cache key includes the component, as it does on the phone: two different
            // artworks must not share a cached redraw, or this test would measure the first one.
            componentKey = "test-${icon.style}-${icon.pixelCells}-${System.identityHashCode(source)}",
            icon = icon,
            palette = palette,
            plateColor = palette.background,
            sizePx = size,
        )

    private fun ImageBitmap.at(x: Int, y: Int): Color = toPixelMap()[x, y]

    @Test
    fun monochromePaintsTheSilhouetteInTheThemeInk() {
        val out = render(IconStyle(style = IconStyle.STYLE_MONOCHROME))
        val centre = out.at(size / 2, size / 2)
        assertEquals(ink.red, centre.red, 0.02f)
        assertEquals(ink.green, centre.green, 0.02f)
        assertEquals(ink.blue, centre.blue, 0.02f)
    }

    @Test
    fun duotoneMapsDarkToTheInkAndLightToTheAccent() {
        val dark = render(IconStyle(style = IconStyle.STYLE_DUOTONE), source = solid(AndroidColor.BLACK))
            .at(size / 2, size / 2)
        assertEquals("a black pixel is the dark end, the accent", accent.red, dark.red, 0.05f)

        val bright = render(IconStyle(style = IconStyle.STYLE_DUOTONE), source = solid(AndroidColor.WHITE))
            .at(size / 2, size / 2)
        assertEquals("a white pixel is the light end, the second accent", second.red, bright.red, 0.05f)
    }

    @Test
    fun pixelStyleIsDrawnAsFlatCellsRatherThanAsASmallPicture() {
        val out = render(IconStyle(style = IconStyle.STYLE_PIXEL, pixelCells = 8), source = split())
        val cell = size / 8
        // The artwork's own edge is at x = 32, which is the boundary between cell 3 and cell 4.
        // Inside one cell the colour does not change; across the boundary it does. That is what
        // makes it a pixel icon and not a resized photograph.
        assertEquals(out.at(1, 32), out.at(3 * cell - 1, 32))
        assertNotEquals(out.at(3 * cell - 1, 32), out.at(4 * cell + 1, 32))
        assertEquals(out.at(4 * cell + 1, 32), out.at(8 * cell - 1, 32))
    }

    @Test
    fun outlineKeepsTheMiddleHollowAndTheEdgeInked() {
        val out = render(IconStyle(style = IconStyle.STYLE_OUTLINE))
        val middle = out.at(size / 2, size / 2)
        assertEquals("the inside is the plate", palette.background.red, middle.red, 0.03f)
        assertEquals(palette.background.green, middle.green, 0.03f)
        val edge = out.at(1, size / 2)
        assertEquals("the edge is the ink", ink.green, edge.green, 0.05f)
    }

    @Test
    fun plainLeavesTheArtworkAlone() {
        val out = render(IconStyle(style = IconStyle.STYLE_PLAIN), source = solid(AndroidColor.RED))
        val pixel = out.at(size / 2, size / 2)
        assertEquals(1f, pixel.red, 0.02f)
        assertTrue(pixel.green < 0.02f)
    }
}

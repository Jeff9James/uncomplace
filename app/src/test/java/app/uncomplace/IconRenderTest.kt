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
 * the same function the home screen calls, on a plate with a mark on it - the shape a real
 * adaptive icon flattens to. IconPackAdaptiveTest is the other half: the same packs on the shared
 * adaptive fixture, drawn through the tile.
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

    /** A dark plate with a bright mark in the middle: what a flattened adaptive icon looks like. */
    private fun plateWithMark(): ImageBitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            .also { bitmap ->
                val canvas = Canvas(bitmap)
                canvas.drawColor(AndroidColor.rgb(12, 32, 84))
                canvas.drawRect(
                    size * 0.3f,
                    size * 0.3f,
                    size * 0.7f,
                    size * 0.7f,
                    android.graphics.Paint().apply { color = AndroidColor.WHITE },
                )
            }
            .asImageBitmap()

    private fun render(icon: IconStyle, source: ImageBitmap = plateWithMark()): ImageBitmap =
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
    fun monochromePaintsTheMarkInTheThemeInkAtFullStrength() {
        val out = render(IconStyle(style = IconStyle.STYLE_MONOCHROME))
        val mark = out.at(size / 2, size / 2)
        // The mark is the ink itself, not the ink dimmed by the artwork's brightness.
        assertEquals(ink.red, mark.red, 0.02f)
        assertEquals(ink.green, mark.green, 0.02f)
        assertEquals(ink.blue, mark.blue, 0.02f)
        // And the plate around it is not painted: the pack draws the mark, not the background.
        assertTrue("the plate must not be inked", out.at(2, 2).alpha < 0.05f)
    }

    @Test
    fun monochromeLeavesTheArtworkAloneWhenItFindsNoMark() {
        // A flat colour has no mark to find. Painting its plate instead is the blank-square bug.
        val out = render(IconStyle(style = IconStyle.STYLE_MONOCHROME), source = solid(AndroidColor.RED))
        val centre = out.at(size / 2, size / 2)
        assertEquals(1f, centre.red, 0.02f)
        assertTrue(centre.green < 0.02f)
    }

    @Test
    fun duotoneMapsDarkToTheAccentAndLightToTheSecondAccent() {
        val dark = render(IconStyle(style = IconStyle.STYLE_DUOTONE), source = solid(AndroidColor.BLACK))
            .at(size / 2, size / 2)
        assertEquals("a black pixel is the dark end, the accent", accent.red, dark.red, 0.05f)

        val bright = render(IconStyle(style = IconStyle.STYLE_DUOTONE), source = solid(AndroidColor.WHITE))
            .at(size / 2, size / 2)
        assertEquals("a white pixel is the light end", second.blue, bright.blue, 0.05f)
    }

    @Test
    fun pixelStyleIsDrawnAsFlatCellsRatherThanAsASmallPicture() {
        val out = render(IconStyle(style = IconStyle.STYLE_PIXEL, pixelCells = 8), source = plateWithMark())
        // A pixel icon is a few flat colours, not a photograph: an eight-cell sample of a
        // two-colour artwork comes back with a handful of colours and both of the originals.
        val colours = HashSet<Int>()
        var plate = 0
        var mark = 0
        for (y in 0 until size) {
            for (x in 0 until size) {
                val pixel = out.at(x, y)
                colours += (pixel.red * 255).toInt() shl 16 or
                    ((pixel.green * 255).toInt() shl 8) or (pixel.blue * 255).toInt()
                if (pixel.blue > 0.2f && pixel.red < 0.1f) plate++
                if (pixel.red > 0.7f && pixel.green > 0.7f) mark++
            }
        }
        assertTrue("a pixel icon must not keep every shade: " + colours.size, colours.size <= 24)
        assertTrue("the plate must survive", plate > size)
        assertTrue("the mark must survive", mark > size)
    }

    @Test
    fun outlineInksTheEdgeOfTheMarkAndLeavesTheMiddleHollow() {
        val out = render(IconStyle(style = IconStyle.STYLE_OUTLINE))
        // The mark spans 0.3 to 0.7 of the icon, so its edge is at x = 0.3 * 64 = 19 and the
        // middle of the mark is not its edge.
        val middle = out.at(size / 2, size / 2)
        assertTrue("the middle of the mark must stay hollow", middle.alpha < 0.05f)
        val edge = out.at((size * 0.3f).toInt(), size / 2)
        assertEquals("the edge of the mark is the ink", ink.green, edge.green, 0.05f)
        assertTrue("the edge is drawn", edge.alpha > 0.5f)
    }

    @Test
    fun plainLeavesTheArtworkAlone() {
        val out = render(IconStyle(style = IconStyle.STYLE_PLAIN), source = solid(AndroidColor.RED))
        val pixel = out.at(size / 2, size / 2)
        assertEquals(1f, pixel.red, 0.02f)
        assertTrue(pixel.green < 0.02f)
    }
}

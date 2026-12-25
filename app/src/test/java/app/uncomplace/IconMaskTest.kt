package app.uncomplace

import android.graphics.Bitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import app.uncomplace.data.IconArtwork
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.theme.UncomplaceTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The mask has to be the only shape on the grid. Two things can go wrong and both are visible:
 * full-bleed artwork inset inside the mask leaves a second square inside our squircle, and a
 * glyph with padding scaled up to cover the mask is blown out of proportion.
 *
 * These tests measure the artwork, then read the pixels just inside the mask edge of a rendered
 * tile: artwork there, and no band of the neutral fill between the artwork and the shape.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class IconMaskTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun fullBleedArtworkIsMeasuredAsFillingItsEdges() {
        val square = squareBitmap(144)
        assertEquals(1f, IconArtwork.coverage(square.asImageBitmap()), 0.02f)
        assertTrue(IconArtwork.fillsEdges(square.asImageBitmap()))
    }

    @Test
    fun aGlyphInPaddingIsMeasuredAsNotFilling() {
        val glyph = glyphBitmap(144)
        val coverage = IconArtwork.coverage(glyph.asImageBitmap())
        assertTrue("coverage was $coverage", coverage < IconArtwork.FILLS_EDGES_THRESHOLD)
        assertFalse(IconArtwork.fillsEdges(glyph.asImageBitmap()))
    }

    /**
     * The acceptance test: a full-bleed icon drawn through the mask reaches the mask edge, so no
     * neutral band shows between the artwork and the shape.
     */
    @Test
    fun fullBleedArtworkReachesTheMaskEdge() {
        // The artwork's own colour is what this measures, so it runs on a theme that draws the
        // artwork as it is rather than on the instrument's thresholded ink.
        app.uncomplace.data.ThemesetStore(context).select("default")
        val artwork = squareBitmap(144).asImageBitmap()
        composeRule.setContent {
            UncomplaceTheme {
                AppTile(
                    app = app("Veyra", artwork),
                    onClick = {},
                    onLongClick = {},
                    modifier = Modifier.testTag("tile"),
                    iconSizeDp = 72,
                    labelLines = 1,
                )
            }
        }
        composeRule.waitForIdle()

        val pixels = composeRule.onNodeWithTag("tile").captureToImage().toPixelMap()
        val middleX = pixels.width / 2
        val middleY = pixels.height / 3
        // Walk in from the left edge along the middle of the icon: the artwork's own colour has to
        // be what the mask edge cuts, not the neutral fill.
        var artworkPixels = 0
        for (x in 0 until middleX) {
            val pixel = pixels[x, middleY]
            if (pixel.red > 0.6f && pixel.green < 0.45f) artworkPixels++
        }
        assertTrue("artwork pixels along the mask edge: $artworkPixels", artworkPixels > 4)
    }

    private fun app(label: String, icon: ImageBitmap) = app.uncomplace.data.InstalledApp(
        componentName = android.content.ComponentName("app.uncomplace.test", label),
        label = label,
        icon = icon,
        isSystemApp = false,
        artworkCoverage = IconArtwork.coverage(icon),
    )

    private fun squareBitmap(size: Int): Bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        .also { it.eraseColor(0xFFD2411E.toInt()) }

    private fun glyphBitmap(size: Int): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            bitmap.eraseColor(0x00000000)
            val inset = size / 4
            for (y in inset until size - inset) {
                for (x in inset until size - inset) {
                    bitmap.setPixel(x, y, 0xFFFFFFFF.toInt())
                }
            }
        }
}

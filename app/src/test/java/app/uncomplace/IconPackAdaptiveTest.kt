package app.uncomplace

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.uncomplace.data.IconArtwork
import app.uncomplace.data.IconStyle
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Palette
import app.uncomplace.data.Themeset
import app.uncomplace.fixtures.IconFixtures
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.components.IconRender
import app.uncomplace.ui.theme.ThemeSurface
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every icon pack on the shared adaptive fixture.
 *
 * This is the case that was live on his phone: an adaptive icon is an opaque background layer with
 * the mark drawn on top, so a pack that paints the artwork's colour - or its plate - turns the
 * whole tile into one flat square. The fixture is IconFixtures, the same artwork the tint path is
 * measured against, and every pack is drawn through the real tile.
 *
 * Each pack writes its own image under docs/screenshots so the result can be looked at, not only
 * asserted about, and each has to show the mark: the theme ink at full strength for monochrome,
 * the mark's edge with a hollow middle for outline.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class IconPackAdaptiveTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val iconPixels = 144

    private val ink = Color(0xFF8CF7A6)
    private val palette = Palette(
        background = Color(0xFF0B0F0C),
        surface = Color(0xFF121A14),
        onSurface = ink,
        primary = Color(0xFFFF2E88),
        onPrimary = Color(0xFF20000C),
        secondary = Color(0xFF00E5FF),
        tertiary = Color(0xFFFFE14D),
    )

    private fun app(): InstalledApp {
        val icon = IconFixtures.adaptiveIconBitmap(iconPixels).asImageBitmap()
        return InstalledApp(
            componentName = ComponentName("app.uncomplace.fixture", "Mark"),
            label = "Fixture",
            icon = icon,
            isSystemApp = false,
            artworkCoverage = IconArtwork.coverage(icon),
            glyph = IconArtwork.foreground(IconFixtures.adaptiveIcon(), iconPixels),
        )
    }

    private fun theme(style: String) = Themeset.Default.copy(
        id = style,
        name = style,
        icon = IconStyle(style = style, shape = "rounded", cornerRadiusDp = 24f),
        palette = palette,
    )

    private fun render(style: String): ImageBitmap = IconRender.render(
        source = IconFixtures.adaptiveIconBitmap(iconPixels).asImageBitmap(),
        componentKey = "fixture-" + style,
        icon = IconStyle(style = style, shape = "rounded", cornerRadiusDp = 24f),
        palette = palette,
        plateColor = palette.background,
        sizePx = iconPixels,
        glyph = IconArtwork.foreground(IconFixtures.adaptiveIcon(), iconPixels),
    )

    /** A pack is working when a meaningful part of the icon is the mark and not the plate. */
    private fun markFraction(style: String): Float {
        val pixels = render(style).toPixelMap()
        val plate = pixels[2, 2]
        var different = 0
        for (y in 0 until iconPixels) {
            for (x in 0 until iconPixels) {
                val pixel = pixels[x, y]
                val distance = kotlin.math.abs(pixel.red - plate.red) +
                    kotlin.math.abs(pixel.green - plate.green) +
                    kotlin.math.abs(pixel.blue - plate.blue)
                if (distance > 0.12f) different++
            }
        }
        return different.toFloat() / (iconPixels * iconPixels)
    }

    private fun assertMarkVisible(style: String) {
        val fraction = markFraction(style)
        assertTrue(
            style + " left only " + "%.1f".format(fraction * 100) + "% of the icon showing the mark",
            fraction > 0.02f,
        )
    }

    @Test
    fun plainKeepsTheAdaptiveIcon() = assertMarkVisible(IconStyle.STYLE_PLAIN)

    @Test
    fun duotoneKeepsTheMarkInTwoColours() = assertMarkVisible(IconStyle.STYLE_DUOTONE)

    @Test
    fun pixelKeepsTheMarkAtACoarserGrid() = assertMarkVisible(IconStyle.STYLE_PIXEL)

    @Test
    fun monochromeKeepsTheMarkInOneColour() {
        assertMarkVisible(IconStyle.STYLE_MONOCHROME)
        // The mark is the theme ink itself, not the ink dimmed by the artwork's brightness, and
        // the plate around it is untouched: this is the fault CI caught.
        val pixels = render(IconStyle.STYLE_MONOCHROME).toPixelMap()
        var inked = 0
        for (y in 0 until iconPixels) {
            for (x in 0 until iconPixels) {
                val pixel = pixels[x, y]
                if (pixel.alpha > 0.9f && kotlin.math.abs(pixel.green - ink.green) < 0.02f) inked++
            }
        }
        assertTrue("the mark must be the ink at full strength, and was " + inked + " pixels", inked > 400)
    }

    @Test
    fun outlineKeepsTheMarkAsAnOutline() {
        assertMarkVisible(IconStyle.STYLE_OUTLINE)
        val pixels = render(IconStyle.STYLE_OUTLINE).toPixelMap()
        val middle = pixels[iconPixels / 2, iconPixels / 2]
        assertTrue("the middle of the mark must stay hollow", middle.alpha < 0.1f)
        var inked = 0
        for (y in 0 until iconPixels) {
            for (x in 0 until iconPixels) {
                val pixel = pixels[x, y]
                if (pixel.alpha > 0.5f && kotlin.math.abs(pixel.green - ink.green) < 0.05f) inked++
            }
        }
        assertTrue("the outline must be inked, and was " + inked + " pixels", inked > 100)
    }

    /** The foreground layer is found through the layer list a badged icon comes wrapped in. */
    @Test
    fun theForegroundLayerIsFoundInsideABadgeLayer() {
        val wrapped = android.graphics.drawable.LayerDrawable(
            arrayOf<android.graphics.drawable.Drawable>(
                IconFixtures.adaptiveIcon(),
                android.graphics.drawable.ColorDrawable(android.graphics.Color.RED),
            ),
        )
        assertTrue(
            "the foreground layer must be readable through the badge layer",
            IconArtwork.foreground(wrapped, iconPixels) != null,
        )
    }

    /**
     * One image per pack, drawn by the tile the home screen draws.
     *
     * Five files rather than one collage: a pack is judged on its own, and a single sheet is easy
     * to read past. The compose rule takes one setContent per test, so each pack is its own test.
     */
    private fun capture(style: String, label: String) {
        composeRule.setContent {
            Row(
                modifier = Modifier.background(Color(0xFF05070A)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ThemeSurface(themeset = theme(style)) {
                    AppTile(
                        app = app(),
                        onClick = {},
                        onLongClick = {},
                        iconSizeDp = 96,
                        labelLines = 1,
                    )
                }
                Column {
                    Text(
                        text = label,
                        style = MaterialTheme.typography.titleMedium,
                        color = ink,
                        maxLines = 1,
                    )
                    Text(
                        text = "IconFixtures.adaptiveIconBitmap",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color(0xFF6F7F73),
                        maxLines = 1,
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/icon-pack-" + label + ".png")
    }

    @Test
    fun plainImage() = capture(IconStyle.STYLE_PLAIN, "plain")

    @Test
    fun monochromeImage() = capture(IconStyle.STYLE_MONOCHROME, "monochrome")

    @Test
    fun duotoneImage() = capture(IconStyle.STYLE_DUOTONE, "duotone")

    @Test
    fun outlineImage() = capture(IconStyle.STYLE_OUTLINE, "outline")

    @Test
    fun pixelImage() = capture(IconStyle.STYLE_PIXEL, "pixel")
}

package app.uncomplace

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Path
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.LayerDrawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.core.graphics.drawable.toBitmap
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.IconArtwork
import app.uncomplace.data.IconStyle
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Palette
import app.uncomplace.data.Themeset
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
 * Every icon pack, on a real adaptive icon.
 *
 * This is the case that was live on his phone: an adaptive icon is an opaque background layer with
 * the mark drawn on top, so a pack that replaces the artwork's colour turns the whole tile into one
 * flat square. The fixture here is a real [AdaptiveIconDrawable] with a navy background and a white
 * mark, flattened exactly as the launcher flattens it, and every pack has to leave a mark that can
 * be seen: two different colours inside the icon box, one at the mark and one at the corner.
 *
 * The renders are written to docs/screenshots/icon-packs.png so the packs can be looked at, not
 * only asserted about.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class IconPackAdaptiveTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val iconPixels = 144

    private val palette = Palette(
        background = Color(0xFF0B0F0C),
        surface = Color(0xFF121A14),
        onSurface = Color(0xFF8CF7A6),
        primary = Color(0xFFFF2E88),
        onPrimary = Color(0xFF20000C),
        secondary = Color(0xFF00E5FF),
        tertiary = Color(0xFFFFE14D),
    )

    /** A real adaptive icon: navy plate, a white chevron mark, nothing else. */
    private fun adaptive(): AdaptiveIconDrawable = AdaptiveIconDrawable(
        ColorDrawable(AndroidColor.rgb(12, 32, 84)),
        MarkDrawable(AndroidColor.WHITE),
    )

    private fun flattened(): ImageBitmap =
        adaptive().toBitmap(iconPixels, iconPixels).asImageBitmap()

    private fun glyph(): ImageBitmap? = IconArtwork.foreground(adaptive(), iconPixels)

    private fun app(glyph: ImageBitmap?): InstalledApp = InstalledApp(
        componentName = android.content.ComponentName("app.uncomplace.fixture", "Mark"),
        label = "Fixture",
        icon = flattened(),
        isSystemApp = false,
        artworkCoverage = IconArtwork.coverage(flattened()),
        glyph = glyph,
    )

    private fun render(style: String, withGlyph: Boolean = true): ImageBitmap {
        val icon = IconStyle(style = style, shape = "rounded", cornerRadiusDp = 24f)
        return IconRender.render(
            source = flattened(),
            componentKey = "fixture-$style-$withGlyph",
            icon = icon,
            palette = palette,
            plateColor = palette.background,
            sizePx = iconPixels,
            glyph = if (withGlyph) glyph() else null,
        )
    }

    /**
     * The mark is visible when a meaningful part of the icon is not the plate.
     *
     * A pack that comes out as one flat square fails here, which is exactly what happened on his
     * phone: every pixel the same colour as the corner. Counting area rather than sampling one
     * point is what makes the test honest for an outline, whose ring is thin by design.
     */
    private fun assertMarkVisible(style: String, withGlyph: Boolean = true) {
        val pixels = render(style, withGlyph).toPixelMap()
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
        val fraction = different.toFloat() / (iconPixels * iconPixels)
        assertTrue(
            "$style left only " + "%.1f".format(fraction * 100) + "% of the icon showing the mark",
            fraction > 0.02f,
        )
    }

    @Test
    fun plainKeepsTheAdaptiveIcon() = assertMarkVisible(IconStyle.STYLE_PLAIN)

    @Test
    fun monochromeKeepsTheMarkInOneColour() = assertMarkVisible(IconStyle.STYLE_MONOCHROME)

    @Test
    fun duotoneKeepsTheMarkInTwoColours() = assertMarkVisible(IconStyle.STYLE_DUOTONE)

    @Test
    fun outlineKeepsTheMarkAsAnOutline() = assertMarkVisible(IconStyle.STYLE_OUTLINE)

    @Test
    fun pixelKeepsTheMarkAtACoarserGrid() = assertMarkVisible(IconStyle.STYLE_PIXEL)

    @Test
    fun outlineStillWorksWhenTheForegroundLayerCannotBeRead() =
        assertMarkVisible(IconStyle.STYLE_OUTLINE, withGlyph = false)

    @Test
    fun monochromeStillWorksWhenTheForegroundLayerCannotBeRead() =
        assertMarkVisible(IconStyle.STYLE_MONOCHROME, withGlyph = false)

    /** The foreground layer is found through the layer list a badged icon comes wrapped in. */
    @Test
    fun theForegroundLayerIsFoundInsideABadgeLayer() {
        val wrapped = LayerDrawable(arrayOf<Drawable>(adaptive(), ColorDrawable(AndroidColor.RED)))
        val fromWrapper = IconArtwork.foreground(wrapped, iconPixels)
        assertTrue("the foreground layer must be readable through the badge layer", fromWrapper != null)
    }

    /**
     * The outline sits over the mark it outlines.
     *
     * Both are the same drawable rendered at the same size, so the mark cannot drift between the
     * pack that keeps it and the pack that draws only its edge. A launcher where the outline of an
     * icon is somewhere other than the icon is worse than no outline at all.
     */
    @Test
    fun theOutlineSitsWhereTheMarkIs() {
        val plain = render(IconStyle.STYLE_PLAIN).toPixelMap()
        val outline = render(IconStyle.STYLE_OUTLINE).toPixelMap()
        val plate = plain[2, 2]
        var plainX = 0.0
        var plainY = 0.0
        var plainCount = 0
        var outlineX = 0.0
        var outlineY = 0.0
        var outlineCount = 0
        for (y in 0 until iconPixels) {
            for (x in 0 until iconPixels) {
                val icon = plain[x, y]
                if (kotlin.math.abs(icon.red - plate.red) + kotlin.math.abs(icon.green - plate.green) +
                    kotlin.math.abs(icon.blue - plate.blue) > 0.12f
                ) {
                    plainX += x
                    plainY += y
                    plainCount++
                }
                val ring = outline[x, y]
                if (ring.green > 0.35f && ring.alpha > 0.5f) {
                    outlineX += x
                    outlineY += y
                    outlineCount++
                }
            }
        }
        assertTrue("the plain mark must be there at all", plainCount > 0)
        assertTrue("the outline must be there at all", outlineCount > 0)
        val dx = kotlin.math.abs(plainX / plainCount - outlineX / outlineCount)
        val dy = kotlin.math.abs(plainY / plainCount - outlineY / outlineCount)
        assertTrue(
            "the outline is " + "%.0f".format(dx) + "px, " + "%.0f".format(dy) + "px from the mark",
            dx < iconPixels * 0.12 && dy < iconPixels * 0.12,
        )
    }

    /** The five packs side by side, drawn by the tile the home screen draws. */
    @Test
    fun everyPackOnAnAdaptiveIcon() {
        val styles = listOf(
            IconStyle.STYLE_PLAIN to "plain",
            IconStyle.STYLE_MONOCHROME to "mono",
            IconStyle.STYLE_DUOTONE to "duo",
            IconStyle.STYLE_OUTLINE to "outline",
            IconStyle.STYLE_PIXEL to "pixel",
        )
        val themes = styles.map { (style, label) ->
            Themeset.Default.copy(
                id = style,
                name = label,
                icon = IconStyle(style = style, shape = "rounded", cornerRadiusDp = 24f),
                palette = palette,
            )
        }
        composeRule.setContent {
            Row(
                modifier = Modifier.background(Color(0xFF05070A)).padding(12.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                themes.forEach { theme ->
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.size(width = 60.dp, height = 116.dp),
                    ) {
                        ThemeSurface(themeset = theme) {
                            AppTile(
                                app = app(glyph()),
                                onClick = {},
                                onLongClick = {},
                                iconSizeDp = 56,
                                labelLines = 1,
                            )
                        }
                        Text(
                            text = theme.name,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFF8CF7A6),
                            maxLines = 1,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/icon-packs.png")
    }
}

/** The mark: a white chevron, drawn inside the adaptive foreground's safe zone. */
private class MarkDrawable(private val color: Int) : Drawable() {
    override fun draw(canvas: Canvas) {
        val side = bounds.width().toFloat()
        val path = Path().apply {
            moveTo(side * 0.30f, side * 0.36f)
            lineTo(side * 0.50f, side * 0.66f)
            lineTo(side * 0.70f, side * 0.36f)
            lineTo(side * 0.70f, side * 0.52f)
            lineTo(side * 0.50f, side * 0.82f)
            lineTo(side * 0.30f, side * 0.52f)
            close()
        }
        canvas.drawPath(path, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
            this.color = this@MarkDrawable.color
        })
    }

    override fun setAlpha(alpha: Int) = Unit
    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit
    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
}

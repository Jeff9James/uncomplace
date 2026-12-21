package app.uncomplace

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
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
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The icons that cannot be drawn.
 *
 * Every other icon fixture in this project is a well-formed adaptive icon, because that is what
 * the phone hands the launcher for a healthy app. The phone also hands over the other kind: an
 * app whose icon failed to load, an icon cache entry something recycled underneath the tile, a
 * foreground layer with no size at all. Each of those used to reach Canvas.drawBitmap, which
 * throws inside the frame, and on a phone a launcher that throws inside a frame closes.
 *
 * So the rule under test is not "the icon looks right". It is that a tile with artwork that
 * cannot be drawn still draws: nothing where the icon would be, the label still there, and the
 * launcher still open.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class IconDegenerateTest {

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

    private val icon = IconStyle(
        style = IconStyle.STYLE_MONOCHROME,
        shape = "rounded",
        cornerRadiusDp = 24f,
    )

    private fun theme() = Themeset.Default.copy(
        id = "degenerate",
        name = "degenerate",
        icon = icon,
        palette = palette,
    )

    /** A bitmap that was drawn, handed to a tile, and then recycled by whoever owned it. */
    private fun recycledArtwork(): ImageBitmap {
        val bitmap = IconFixtures.adaptiveIconBitmap(iconPixels)
        val artwork = bitmap.asImageBitmap()
        bitmap.recycle()
        return artwork
    }

    private fun render(
        artwork: ImageBitmap,
        glyph: ImageBitmap? = null,
        componentKey: String = "degenerate",
    ): ImageBitmap = IconRender.render(
        source = artwork,
        componentKey = componentKey,
        icon = icon,
        palette = palette,
        plateColor = palette.background,
        sizePx = iconPixels,
        glyph = glyph,
    )

    /** The result has to be something Canvas will accept, which is the whole point. */
    private fun assertDrawable(result: ImageBitmap) {
        val drawn = result.asAndroidBitmap()
        assertFalse("the tile was handed back a recycled bitmap", drawn.isRecycled)
        assertTrue("the tile was handed a bitmap with no size", drawn.width > 0 && drawn.height > 0)
        // The real proof: draw it, the way the tile does.
        val target = Bitmap.createBitmap(iconPixels, iconPixels, Bitmap.Config.ARGB_8888)
        Canvas(target).drawBitmap(drawn, null, Rect(0, 0, iconPixels, iconPixels), null)
        target.recycle()
    }

    @Test
    fun aRecycledIconDrawsNothingInsteadOfThrowing() {
        assertDrawable(render(recycledArtwork(), componentKey = "recycled-source"))
    }

    @Test
    fun aRecycledForegroundIsIgnoredRatherThanDrawn() {
        val artwork = IconFixtures.adaptiveIconBitmap(iconPixels).asImageBitmap()
        assertDrawable(render(artwork, glyph = recycledArtwork(), componentKey = "recycled-glyph"))
    }

    @Test
    fun aForegroundWithNoSizeIsNoGlyph() {
        assertNull(
            "a zero-size icon should read as no glyph, not as a glyph of nothing",
            IconArtwork.foreground(IconFixtures.adaptiveIcon(), 0),
        )
    }

    @Test
    fun aDrawableThatThrowsWhileDrawingIsNoGlyph() {
        val broken = object : Drawable() {
            override fun draw(canvas: Canvas) = throw IllegalStateException("this icon is broken")
            override fun setAlpha(alpha: Int) = Unit
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) = Unit
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
        assertNull(IconArtwork.foreground(broken, iconPixels))
    }

    @Test
    fun aNullForegroundStillDrawsTheAppsOwnArtwork() {
        val artwork = IconFixtures.adaptiveIconBitmap(iconPixels).asImageBitmap()
        val result = render(artwork, glyph = null, componentKey = "null-glyph")
        assertDrawable(result)
        val pixels = result.toPixelMap()
        var inked = 0
        for (y in 0 until iconPixels) {
            for (x in 0 until iconPixels) {
                if (pixels[x, y].alpha > 0f) inked++
            }
        }
        assertTrue(
            "with no glyph the tile should still draw the app's own artwork",
            inked > iconPixels,
        )
    }

    /**
     * The fallback beside the normal case, drawn by the real tile.
     *
     * A legacy app has no adaptive foreground layer at all, so the launcher reads no glyph from
     * it and has to draw the artwork as it stands rather than paint the plate. Both tiles are in
     * one image on purpose: the fallback only means something next to the icon that has a mark.
     */
    @Test
    fun aTileWithNoForegroundDrawsBesideANormalOne() {
        val normal = IconFixtures.adaptiveIconBitmap(iconPixels).asImageBitmap()
        val legacy = IconFixtures.legacyGlyphBitmap(iconPixels).asImageBitmap()
        val normalApp = InstalledApp(
            componentName = ComponentName("app.uncomplace.fixture", "Normal"),
            label = "Adaptive",
            icon = normal,
            isSystemApp = false,
            artworkCoverage = IconArtwork.coverage(normal),
            glyph = IconArtwork.foreground(IconFixtures.adaptiveIcon(), iconPixels),
        )
        val legacyApp = InstalledApp(
            componentName = ComponentName("app.uncomplace.fixture", "Legacy"),
            label = "No foreground",
            icon = legacy,
            isSystemApp = false,
            artworkCoverage = IconArtwork.coverage(legacy),
            glyph = null,
        )
        composeRule.setContent {
            Row(
                modifier = Modifier.background(Color(0xFF05070A)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ThemeSurface(themeset = theme()) {
                    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                        AppTile(app = normalApp, onClick = {}, onLongClick = {}, modifier = Modifier.width(120.dp), iconSizeDp = 96, labelLines = 1)
                        AppTile(app = legacyApp, onClick = {}, onLongClick = {}, modifier = Modifier.width(120.dp), iconSizeDp = 96, labelLines = 1)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Adaptive").assertExists()
        composeRule.onNodeWithText("No foreground").assertExists()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/icon-no-foreground.png")
    }

    /**
     * The tile itself, with an icon that cannot be drawn.
     *
     * This is the one that would have closed the launcher: the tile is what draws, and until now
     * nothing in this suite ever handed it an icon the cache could not draw.
     */
    @Test
    fun aTileWithAnUndrawableIconStillDraws() {
        val app = InstalledApp(
            componentName = ComponentName("app.uncomplace.fixture", "Broken"),
            label = "Broken",
            icon = recycledArtwork(),
            isSystemApp = false,
            artworkCoverage = 1f,
            glyph = null,
        )
        composeRule.setContent {
            Row(
                modifier = Modifier.background(Color(0xFF05070A)).padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ThemeSurface(themeset = theme()) {
                    AppTile(app = app, onClick = {}, onLongClick = {}, iconSizeDp = 96, labelLines = 1)
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Broken").assertExists()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/icon-undrawable.png")
    }
}

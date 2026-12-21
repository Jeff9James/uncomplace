package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.fixtures.IconFixtures
import app.uncomplace.data.ClockStyle
import app.uncomplace.data.GridStyle
import app.uncomplace.data.IconArtwork
import app.uncomplace.data.IconStyle
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Palette
import app.uncomplace.data.Themeset
import app.uncomplace.data.TypeStyle
import app.uncomplace.data.WallpaperStyle
import app.uncomplace.data.WidgetStyle
import app.uncomplace.ui.components.AppTile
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
 * A real adaptive icon on a theme that asks for mono icons.
 *
 * He ran 0.8.0 on his phone and every tile was a blank square of the theme's green. The cause was
 * the tile's colour filter: a tint filter replaces every opaque pixel with one colour, and an
 * adaptive icon's background layer is opaque from edge to edge, so the artwork was painted out.
 * No render caught it because the fixtures were flat bitmaps and the fixture themes left tint off.
 *
 * These tests load the icon the way [app.uncomplace.data.LauncherRepository] loads a real app's
 * icon, an [AdaptiveIconDrawable] with a distinct background and foreground, drawn to a bitmap at
 * the grid's pixel size, and then draw it through [AppTile] on a tint theme. The glyph has to
 * survive: a pixel in the middle of the icon must differ from a pixel at its edge.
 *
 *     ./gradlew testDebugUnitTest --tests '*IconTintTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class IconTintTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aTintThemeKeepsTheGlyphOfARealAdaptiveIcon() {
        val artwork = IconFixtures.adaptiveIconBitmap()
        composeRule.setContent {
            ThemeSurface(themeset = tintTheme()) {
                AppTile(
                    app = app("Brave", artwork.asImageBitmap()),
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
        // Find the icon inside the tile rather than assuming where it is: the tile is wider than
        // the icon, so a fixed offset can land on the tile's own background and compare that with
        // the icon, which proves nothing. The icon's own span is what has to carry two colours.
        val background = pixels[0, 0]
        fun isIcon(x: Int, y: Int): Boolean {
            val p = pixels[x, y]
            return kotlin.math.abs(p.red - background.red) +
                kotlin.math.abs(p.green - background.green) +
                kotlin.math.abs(p.blue - background.blue) > 0.05f
        }
        val row = (0 until pixels.height).maxByOrNull { y ->
            (0 until pixels.width).count { x -> isIcon(x, y) }
        } ?: 0
        val span = (0 until pixels.width).filter { x -> isIcon(x, row) }
        assertTrue("no icon found in the tile", span.size > 20)
        val left = span.first()
        val width = span.last() - left
        val centre = pixels[left + width / 2, row]
        // Inside the icon's own span, a fifth of the way in: the background layer, not the glyph.
        val edge = pixels[left + width / 5, row]
        val difference = kotlin.math.abs(centre.red - edge.red) +
            kotlin.math.abs(centre.green - edge.green) +
            kotlin.math.abs(centre.blue - edge.blue)
        assertTrue(
            "glyph and background are the same colour: centre=$centre edge=$edge " +
                "(difference $difference). A tint theme painted the artwork out.",
            difference > 0.15f,
        )
    }

    /** The image he can look at: the same tile, tint on, drawn through the real tile. */
    @Test
    fun theTintTileRenders() {
        val artwork = IconFixtures.adaptiveIconBitmap()
        composeRule.setContent {
            ThemeSurface(themeset = tintTheme()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    Column(
                        modifier = Modifier.fillMaxSize().padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(
                            "Tint theme, real adaptive icon",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        AppTile(
                            app = app("Brave", artwork.asImageBitmap()),
                            onClick = {},
                            onLongClick = {},
                            iconSizeDp = 96,
                            labelLines = 1,
                        )
                        AppTile(
                            app = app("Calendar", IconFixtures.legacyGlyphBitmap().asImageBitmap()),
                            onClick = {},
                            onLongClick = {},
                            iconSizeDp = 96,
                            labelLines = 1,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/icon-tint.png")
    }

    /**
     * What the phone hands the launcher for a real app: an adaptive icon with a background layer
     * that covers the square and a foreground layer that carries the glyph, drawn to a bitmap the
     * way LauncherRepository does it.
     */
    private fun adaptiveIconBitmap(size: Int = 144): Bitmap {
        val background = ColorDrawable(AndroidColor.rgb(27, 58, 107))
        val foreground = object : Drawable() {
            private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = AndroidColor.WHITE }
            override fun draw(canvas: Canvas) {
                val inset = bounds.width() * 0.28f
                canvas.drawOval(
                    bounds.left + inset,
                    bounds.top + inset,
                    bounds.right - inset,
                    bounds.bottom - inset,
                    paint,
                )
            }

            override fun setAlpha(alpha: Int) {}
            override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}
            @Deprecated("Deprecated in Java")
            override fun getOpacity(): Int = android.graphics.PixelFormat.TRANSLUCENT
        }
        val drawable = AdaptiveIconDrawable(background, foreground)
        return drawable.toBitmap(size, size)
    }

    /** A legacy app: a glyph floating in transparent padding. */
    private fun glyphBitmap(size: Int = 144): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            val inset = size / 4
            for (y in inset until size - inset) {
                for (x in inset until size - inset) {
                    bitmap.setPixel(x, y, AndroidColor.rgb(250, 200, 40))
                }
            }
        }

    /** The theme he was running: mono icons, the app's green as the one colour. */
    private fun tintTheme() = Themeset(
        id = "tint-fixture",
        name = "Tint fixture",
        icon = IconStyle(shape = "rounded", cornerRadiusDp = 20f, insetDp = 6f, tint = true),
        palette = Palette(
            mode = "static",
            background = Color(0xFF0B0F0C),
            surface = Color(0xFF141A15),
            onSurface = Color(0xFFE6F5E9),
            primary = Color(0xFF3DFF7A),
            onPrimary = Color(0xFF06140A),
        ),
        type = TypeStyle(),
        grid = GridStyle(columns = 4, iconSizeDp = 72, labelLines = 2),
        clock = ClockStyle(),
        label = app.uncomplace.data.LabelStyle(),
        footer = app.uncomplace.data.FooterStyle(),
        texture = app.uncomplace.data.TextureStyle(),
        surfaces = app.uncomplace.data.SurfaceStyle(),
        widgets = WidgetStyle(),
        wallpaper = WallpaperStyle(),
        motion = app.uncomplace.data.MotionStyle(),
        home = app.uncomplace.data.HomeStyle(),
    )

    private fun app(label: String, icon: androidx.compose.ui.graphics.ImageBitmap) = InstalledApp(
        componentName = ComponentName("app.uncomplace.fixture", label),
        label = label,
        icon = icon,
        isSystemApp = false,
        artworkCoverage = IconArtwork.coverage(icon),
    )
}

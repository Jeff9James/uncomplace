package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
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
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.components.HomePreview
import app.uncomplace.ui.settings.ThemePickerScreen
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
 * Every theme, rendered through the code the launcher runs.
 *
 * The old renders drew a home screen by hand and never entered the theme, so the icon mask in
 * them was the default squircle whatever the theme asked for: the square themes looked rounded
 * and the picture said nothing about the theme. These go through [ThemeSurface], which is where
 * a themeset becomes the icon mask, the type scale, the palette and the scrim, so what is in the
 * PNG is what the phone draws.
 *
 *     ./gradlew testDebugUnitTest --tests '*ThemeRenderTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ThemeRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val store: ThemesetStore by lazy { ThemesetStore(context) }

    private fun theme(id: String): Themeset =
        store.builtIns.first { it.id == id }

    @Test
    fun pixelated() = render("pixelated")

    @Test
    fun hackerTerminal() = render("hacker-terminal")

    @Test
    fun tuiRetro() = render("tui-retro")

    @Test
    fun windowsXp() = render("windows-xp")

    @Test
    fun liquidGlass() = render("liquid-glass", file = "liquid-glass")

    @Test
    fun defaultTheme() = render("default")

    @Test
    fun cyberpunk() = render("cyberpunk")

    @Test
    fun materialYou() = render("material-you")

    /**
     * The acceptance test for the mask: a theme that asks for square icons gets a pixel in the
     * corner of the icon box, and a theme that asks for a squircle does not. Nothing else in the
     * app decides the icon outline, so this is the whole path from JSON to pixels.
     */
    @Test
    fun everyThemeUsesTheOneIconMask() {
        // A theme used to pick the icon's outline, so a square theme drew a square icon and this
        // test proved it. The rule is the other way round now: an icon has one mask, the
        // platform's, whatever the theme says. So every theme has to leave the icon box's corner
        // cut away, and the surface behind shows there instead of artwork.
        val themes = listOf("pixelated", "instrument", "default")
        composeRule.setContent {
            // A column, not a row: a tile pushed off the window edge is not captured, and a
            // capture of a node that is not on screen is not evidence of anything.
            Column {
                themes.forEach { id ->
                    Box(modifier = Modifier.size(100.dp)) {
                        ThemeSurface(theme(id)) {
                            Surface(color = Color.Black) {
                                AppTile(
                                    app = SampleApps.first(),
                                    onClick = {},
                                    onLongClick = {},
                                    modifier = Modifier.testTag("tile-$id"),
                                    iconSizeDp = 72,
                                    labelLines = 1,
                                )
                            }
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val density = composeRule.density.density
        // The tile is 100dp wide with 4dp of horizontal and 10dp of vertical padding, and the
        // icon is 72dp centred in it, so the icon's top-left corner is at (14dp, 10dp).
        val cornerX = (14 * density).toInt() + 2
        val cornerY = (10 * density).toInt() + 2

        themes.forEach { id ->
            val pixels = composeRule.onNodeWithTag("tile-$id").captureToImage().toPixelMap()
            val corner = pixels[cornerX, cornerY]
            assertTrue(
                "$id: the icon's corner must be cut by the one mask and show the surface " +
                    "behind it, but it was ${corner.red},${corner.green},${corner.blue}",
                corner.red < 0.05f && corner.green < 0.05f && corner.blue < 0.05f,
            )
        }
    }

    /**
     * The densest grids a theme can end up on: six columns, where a cell is about 54dp wide and a
     * long name has the least room it will ever have. Nothing may break mid-word here.
     */
    @Test
    fun labelsAtSixColumns() {
        val default = theme("default")
        val glass = theme("liquid-glass")
        composeRule.setContent {
            Column(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.weight(1f)) {
                    HomePreview(
                        themeset = default.copy(grid = default.grid.copy(columns = 6)),
                        apps = SampleApps,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
                Box(modifier = Modifier.weight(1f)) {
                    HomePreview(
                        themeset = glass.copy(grid = glass.grid.copy(columns = 6)),
                        apps = SampleApps,
                        modifier = Modifier.fillMaxSize(),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/labels-six-columns.png")
    }

    /** The picker as he sees it: every theme with its own home screen beside its name. */
    @Test
    fun themePicker() {
        composeRule.setContent {
            app.uncomplace.ui.theme.UncomplaceTheme {
                ThemePickerScreen(store = store, apps = SampleApps, onBack = {})
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/theme-picker.png")
    }

    /** The instrument theme's two grounds: the same look on black and on paper. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xhdpi")
    fun instrumentDark() = render("instrument", "instrument-dark")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight-xhdpi")
    fun instrumentLight() = render("instrument", "instrument-light")

    /**
     * Every clock style the schema allows, drawn by the code the launcher runs.
     *
     * Four of them set the time in the theme's face and three are drawn from tables (block cells,
     * characters, segments). One image, one row each, so a style that draws nothing or draws over
     * its own date is a picture rather than a theory.
     */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h2520dp-xhdpi")
    fun everyClockStyle() {
        val base = theme("default")
        val styles = listOf("large", "compact", "mono", "panel", "bitmap", "ascii", "hairline")
        composeRule.setContent {
            Column(modifier = Modifier.fillMaxSize()) {
                styles.forEach { style ->
                    Box(modifier = Modifier.weight(1f)) {
                        HomePreview(
                            themeset = base.copy(clock = base.clock.copy(style = style, rule = true)),
                            apps = SampleApps.take(4),
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/clocks-all-styles.png")
    }

    /**
     * The home screen with a phone's worth of apps.
     *
     * The theme renders above use a twelve-app fixture. On a 360x780dp screen at four columns
     * that is three rows, so the bottom quarter of the picture is bare and the canon's dead-space
     * ruler reads the fixture rather than the phone. This render is the same code path with forty
     * apps, which is what a launcher actually holds, so the ruler has something honest to score.
     */
    @Test
    fun aFullGridAtTheDefaultTheme() = renderFull("default")

    /**
     * Every theme on a phone's worth of apps, one render each, so the canon's dead-space ruler can
     * be read for the whole theme set instead of the default alone. Same code path, same fixture
     * as [aFullGridAtTheDefaultTheme].
     */
    @Test
    fun aFullGridAtMaterialYou() = renderFull("material-you")

    @Test
    fun aFullGridAtCyberpunk() = renderFull("cyberpunk")

    @Test
    fun aFullGridAtHackerTerminal() = renderFull("hacker-terminal")

    @Test
    fun aFullGridAtTuiRetro() = renderFull("tui-retro")

    @Test
    fun aFullGridAtPixelated() = renderFull("pixelated")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xhdpi")
    fun aFullGridAtInstrumentDark() = renderFull("instrument", "instrument-dark")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight-xhdpi")
    fun aFullGridAtInstrumentLight() = renderFull("instrument", "instrument-light")

    @Test
    fun aFullGridAtWindowsXp() = renderFull("windows-xp")

    @Test
    fun aFullGridAtLiquidGlass() = renderFull("liquid-glass")

    /**
     * windows-xp lays out five columns, so forty apps make eight rows and leave a band under them.
     * Fifty is what its columns need to reach the same height as the four-column themes at forty.
     */
    @Test
    fun aFullGridAtWindowsXpWithFifty() = renderFull("windows-xp", "windows-xp-fifty", 50)

    /** A phone's worth of apps: the fixture the canon ruler is honest on. */
    private fun renderFull(id: String, file: String = id, count: Int = 40) {
        val themeset = theme(id)
        // Each copy needs its own component name: the grid keys its tiles by it, and forty copies
        // of one package name is a duplicate key, which the grid refuses.
        val many = (0 until count).map { index ->
            val sample = SampleApps[index % SampleApps.size]
            sample.copy(
                componentName = android.content.ComponentName("app.sample", "App$index"),
                label = sample.label + " " + (index / SampleApps.size + 1),
            )
        }
        composeRule.setContent {
            HomePreview(
                themeset = themeset,
                apps = many,
                modifier = Modifier.fillMaxSize(),
            )
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/home-$file-full.png")
    }

    private fun render(id: String, file: String = id) {
        val themeset = theme(id)
        composeRule.setContent {
            HomePreview(
                themeset = themeset,
                apps = SampleApps,
                modifier = Modifier.fillMaxSize(),
            )
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/home-$file.png")
    }
}

/** Twelve icons with the colours a real phone's grid has, two of them a glyph with padding. */
private val SampleApps: List<InstalledApp> = listOf(
    "Adobe Lightroom" to 0xFF001E36,
    "Amazon" to 0xFFFF9900,
    "Digital Wellbeing" to 0xFF4285F4,
    "Google Play Store" to 0xFF34A853,
    "Instagram" to 0xFFE1306C,
    "Keep Notes" to 0xFFFBBC04,
    "Maps" to 0xFF34A853,
    "Obsidian" to 0xFF7C3AED,
    "PhonePe" to 0xFF5F259F,
    "Photos" to 0xFF4285F4,
    "Settings" to 0xFF9AA0A6,
    "WhatsApp" to 0xFF25D366,
    // Twenty-four, because that is what his own home screen holds. A twelve-app render reads as
    // an empty screen and hides both the density fault and the truncation fault.
    "Calendar" to 0xFF4285F4,
    "Camera" to 0xFF9AA0A6,
    "Clock" to 0xFF4285F4,
    "Contacts" to 0xFFEA4335,
    "Discord" to 0xFF5865F2,
    "Documents" to 0xFF34A853,
    "FamApp" to 0xFFFF9900,
    "Gallery" to 0xFFE1306C,
    "Gmail" to 0xFFEA4335,
    "My Files" to 0xFFFBBC04,
    "Notion" to 0xFF1F1F1F,
    "Phone" to 0xFF34A853,
).mapIndexed { index, (label, color) ->
    InstalledApp(
        componentName = ComponentName("app.uncomplace.sample", label.replace(" ", "")),
        label = label,
        icon = if (index % 6 == 5) glyphIcon(color.toInt()) else fullBleedIcon(color.toInt()),
        isSystemApp = false,
        artworkCoverage = if (index % 6 == 5) 0.5f else 1f,
    )
}

/** What an adaptive icon looks like to a launcher: a square that reaches its own edges. */
private fun fullBleedIcon(color: Int) =
    Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawRect(0f, 0f, 144f, 144f, Paint().apply { this.color = color })
    }.asImageBitmap()

/** A legacy icon: a glyph floating in padding, which keeps its inset inside the mask. */
private fun glyphIcon(color: Int) =
    Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawCircle(72f, 72f, 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }.asImageBitmap()

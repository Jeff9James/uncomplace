package app.uncomplace

import android.content.ComponentName
import android.appwidget.AppWidgetHost
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.runtime.remember
import android.text.format.DateFormat
import androidx.compose.ui.platform.LocalContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.ThemesetStore
import app.uncomplace.data.WidgetStore
import app.uncomplace.data.WallpaperBackdrop
import app.uncomplace.ui.components.WidgetOfferHeader
import app.uncomplace.ui.components.WidgetOfferList
import app.uncomplace.ui.systemBarsInsets
import app.uncomplace.ui.widgets.StackEditorDialog
import app.uncomplace.ui.widgets.WidgetPickerSheet
import app.uncomplace.ui.widgets.WidgetOffer
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.HomeScreen
import app.uncomplace.ui.HomeUiState
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.settings.SettingsScreen
import app.uncomplace.ui.settings.ThemePickerScreen
import app.uncomplace.ui.components.AppMark
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.ThemeSurface
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The real home screen and the real drawer, rendered with a simulated status bar, navigation bar
 * and back-gesture strip, at the metrics of a 360dp-wide phone: a Galaxy M17e class device is
 * 720x1600 at 2x, and One UI reports a 24dp status bar and a 24dp gesture bar there.
 *
 * The insets are injected through the app's own composition locals, so this exercises the same
 * layout code the phone runs, not a copy of it. Run with:
 *
 *     ./gradlew testDebugUnitTest --tests '*InsetScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class InsetScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun homeClearsTheSystemBars() = render(file = "insets-home.png")

    @Test
    fun settingsClearsTheSystemBars() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context)
        composeRule.setContent {
            SimulatedDevice {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        SettingsScreen(
                            settings = settings,
                            frameStats = FrameStats(),
                            onBack = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/insets-settings.png")
    }

    /** The home screen on a real wallpaper, blurred and sharp, so the treatment can be judged. */
    @Test
    @Config(sdk = [34], qualifiers = "w900dp-h780dp-xhdpi")
    fun homeOnWallpaper() {
        // The blur asks for the window width in pixels, so the seeded wallpaper is that wide.
        val widthPx = with(composeRule.density) { 900.dp.roundToPx() }
        WallpaperBackdrop.seedForTest(sampleWallpaper(widthPx))
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Row(modifier = Modifier.fillMaxSize().background(Color(0xFF07070A))) {
                WallpaperPane(blur = true, Modifier.weight(1f))
                WallpaperPane(blur = false, Modifier.weight(1f))
            }
        }
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/home-wallpaper.png")
    }

    /** The per-app widget sheet: header, then a card per widget with its size and description. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
    fun appWidgetsSheet() {
        val offers = listOf(
            WidgetOffer(
                info = AppWidgetProviderInfo(),
                appLabel = "Clock",
                label = "Analogue",
                sizeLabel = "3x3",
                columns = 3,
                rows = 3,
                description = "A face, hands and nothing else.",
                preview = samplePreview(0xFFE07A5F),
            ),
            WidgetOffer(
                info = AppWidgetProviderInfo(),
                appLabel = "Clock",
                label = "Digital",
                sizeLabel = "3x1",
                columns = 3,
                rows = 1,
                description = "Time in words, one line.",
                preview = null,
            ),
            WidgetOffer(
                info = AppWidgetProviderInfo(),
                appLabel = "Clock",
                label = "World clock",
                sizeLabel = "3x2",
                columns = 3,
                rows = 2,
                description = "Four cities and their hours.",
                preview = samplePreview(0xFF4285F4),
            ),
        )
        composeRule.setContent {
            SimulatedDevice {
                UncomplaceTheme {
                    Surface(color = MaterialTheme.colorScheme.surface) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .windowInsetsPadding(
                                    systemBarsInsets().only(WindowInsetsSides.Top),
                                ),
                        ) {
                            WidgetOfferHeader(
                                appLabel = "Clock",
                                appIcon = samplePreview(0xFF9AA0A6),
                                count = offers.size,
                            )
                            WidgetOfferList(offers = offers, onPick = {})
                        }
                    }
                }
            }
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/widget-sheet.png")
    }

    private fun samplePreview(color: Long): androidx.compose.ui.graphics.ImageBitmap = Bitmap
        .createBitmap(96, 64, Bitmap.Config.ARGB_8888)
        .also { bitmap ->
            Canvas(bitmap).drawRect(0f, 0f, 96f, 64f, Paint().apply { this.color = color.toInt() })
        }
        .asImageBitmap()

    /**
     * The One UI-style widget picker: app header, widgets grouped by name, each size drawn as a
     * preview at its own shape, size under it, in a masonry flow.
     */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
    fun widgetPickerSheet() {
        val offers = listOf(
            WidgetOffer(
                info = AppWidgetProviderInfo(),
                appLabel = "Battery",
                label = "Battery status (circles)",
                sizeLabel = "2x1",
                columns = 2,
                rows = 1,
                description = "",
                preview = samplePreview(0xFF34A853),
            ),
            WidgetOffer(
                info = AppWidgetProviderInfo(),
                appLabel = "Battery",
                label = "Battery status (circles)",
                sizeLabel = "2x2",
                columns = 2,
                rows = 2,
                description = "",
                preview = samplePreview(0xFF34A853),
            ),
            WidgetOffer(
                info = AppWidgetProviderInfo(),
                appLabel = "Battery",
                label = "Battery status (list)",
                sizeLabel = "4x1",
                columns = 4,
                rows = 1,
                description = "",
                preview = samplePreview(0xFF4285F4),
            ),
            WidgetOffer(
                info = AppWidgetProviderInfo(),
                appLabel = "Battery",
                label = "Battery status (list)",
                sizeLabel = "4x2",
                columns = 4,
                rows = 2,
                description = "",
                preview = samplePreview(0xFF4285F4),
            ),
            WidgetOffer(
                info = AppWidgetProviderInfo(),
                appLabel = "Battery",
                label = "Battery ring",
                sizeLabel = "1x1",
                columns = 1,
                rows = 1,
                description = "",
                preview = null,
            ),
        )
        composeRule.setContent {
            UncomplaceTheme {
                WidgetPickerSheet(
                    groups = listOf("com.android.battery" to offers),
                    // The empty-state action: in a render there is nothing to rescan.
                    onRefresh = {},
                    // A host of its own: in a render nothing is bound, so every card keeps the
                    // preview the provider ships, which is what the render is showing.
                    host = AppWidgetHost(
                        ApplicationProvider.getApplicationContext(),
                        WIDGET_HOST_ID_FOR_RENDER,
                    ),
                    onPick = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/widget-picker.png")
    }

    /**
     * The instrument panel: the real home screen under the Instrument theme, with its readings and
     * its frame-time plot. The frame times are recorded by a real [FrameStats] as the test clock
     * advances, so the plot is the shape of actual frames rather than a drawn sample.
     */
    /**
     * The home's structure is the home's, not the theme's: every built-in themeset has to draw the
     * clock, the status and segment blocks, the apps readout, the labelled grid and the footer.
     *
     * One test per theme, because a test rule takes a single setContent and a theme switched
     * inside one composition did not recompose: eleven identical pictures are not evidence.
     */
    private fun renderStructure(
        id: String,
        apps: List<InstalledApp> = PanelApps,
        suffix: String = "",
        columns: Int? = null,
    ) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val themeset = ThemesetStore(context).builtIns.first { it.id == id }
        val settings = SettingsStore(context)
        // The column count lives in the app's own preferences, so a test that set three columns
        // would leave three columns for every test after it. Each render states its own count, and
        // a render that does not name one is auto.
        settings.updateGridColumns(columns ?: SettingsStore.COLUMNS_AUTO)
        val widgets = WidgetStore(context)
        widgets.slots.forEach { slot -> slot.active?.let { widgets.remove(it.appWidgetId) } }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SimulatedDevice {
                ThemeSurface(themeset) {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        HomeScreen(
                            state = HomeUiState(
                                apps = apps,
                                isLoading = false,
                                isDefaultLauncher = true,
                            ),
                            settings = settings,
                            widgets = widgets,
                            frameStats = FrameStats(),
                            onLaunch = { _, _ -> },
                            onSetAsDefault = {},
                            onOpenAppInfo = {},
                            onUninstall = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/structure-$id$suffix.png")
    }


    // Every set, at both app counts and at every column count the launcher offers.
    // The sets are structured separately, so one set holding is not evidence about another:
    // a set that draws its own dock or its own readout has to answer for itself.
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewDefault() = renderStructure("default", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyDefault() = renderStructure("default", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsDefault() = renderStructure("default", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsDefault() = renderStructure("default", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsDefault() = renderStructure("default", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewCyberpunk() = renderStructure("cyberpunk", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyCyberpunk() = renderStructure("cyberpunk", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsCyberpunk() = renderStructure("cyberpunk", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsCyberpunk() = renderStructure("cyberpunk", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsCyberpunk() = renderStructure("cyberpunk", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewLiquidGlass() = renderStructure("liquid-glass", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyLiquidGlass() = renderStructure("liquid-glass", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsLiquidGlass() = renderStructure("liquid-glass", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsLiquidGlass() = renderStructure("liquid-glass", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsLiquidGlass() = renderStructure("liquid-glass", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewWindowsXp() = renderStructure("windows-xp", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyWindowsXp() = renderStructure("windows-xp", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsWindowsXp() = renderStructure("windows-xp", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsWindowsXp() = renderStructure("windows-xp", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsWindowsXp() = renderStructure("windows-xp", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewInstrument() = renderStructure("instrument", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyInstrument() = renderStructure("instrument", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsInstrument() = renderStructure("instrument", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsInstrument() = renderStructure("instrument", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsInstrument() = renderStructure("instrument", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewTuiRetro() = renderStructure("tui-retro", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyTuiRetro() = renderStructure("tui-retro", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsTuiRetro() = renderStructure("tui-retro", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsTuiRetro() = renderStructure("tui-retro", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsTuiRetro() = renderStructure("tui-retro", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewPixelated() = renderStructure("pixelated", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyPixelated() = renderStructure("pixelated", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsPixelated() = renderStructure("pixelated", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsPixelated() = renderStructure("pixelated", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsPixelated() = renderStructure("pixelated", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewMaterialYou() = renderStructure("material-you", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyMaterialYou() = renderStructure("material-you", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsMaterialYou() = renderStructure("material-you", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsMaterialYou() = renderStructure("material-you", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsMaterialYou() = renderStructure("material-you", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewNoir() = renderStructure("noir", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyNoir() = renderStructure("noir", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsNoir() = renderStructure("noir", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsNoir() = renderStructure("noir", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsNoir() = renderStructure("noir", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewHackerTerminal() = renderStructure("hacker-terminal", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyHackerTerminal() = renderStructure("hacker-terminal", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsHackerTerminal() = renderStructure("hacker-terminal", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsHackerTerminal() = renderStructure("hacker-terminal", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsHackerTerminal() = renderStructure("hacker-terminal", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomFewDot() = renderStructure("dot", PanelApps.take(6), "-few")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun bottomManyDot() = renderStructure("dot", PanelApps, "-many")
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names3ColsDot() = renderStructure("dot", PanelApps, "-cols3", columns = 3)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names4ColsDot() = renderStructure("dot", PanelApps, "-cols4", columns = 4)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun names5ColsDot() = renderStructure("dot", PanelApps, "-cols5", columns = 5)
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureDefault() = renderStructure("default")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureCyberpunk() = renderStructure("cyberpunk")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureLiquidGlass() = renderStructure("liquid-glass")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureWindowsXp() = renderStructure("windows-xp")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureInstrument() = renderStructure("instrument")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureTuiRetro() = renderStructure("tui-retro")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structurePixelated() = renderStructure("pixelated")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureMaterialYou() = renderStructure("material-you")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureNoir() = renderStructure("noir")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureHackerTerminal() = renderStructure("hacker-terminal")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun structureDot() = renderStructure("dot")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
    fun instrumentPanelDark() = renderPanel("home-panel-dark")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-notnight-xhdpi")
    fun instrumentPanelLight() = renderPanel("home-panel-light")

    private fun renderPanel(file: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ThemesetStore(context).select("instrument")
        val settings = SettingsStore(context)
        val widgets = WidgetStore(context)
        widgets.slots.forEach { slot -> slot.active?.let { widgets.remove(it.appWidgetId) } }
        // No frame sampling in the harness: a Choreographer callback that reschedules itself
        // forever is a composition that never goes idle, so the plot is drawn from whatever
        // FrameStats holds, which here is nothing.
        val frames = FrameStats()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SimulatedDevice {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        HomeScreen(
                            state = HomeUiState(
                                apps = PanelApps,
                                isLoading = false,
                                isDefaultLauncher = true,
                            ),
                            settings = settings,
                            widgets = widgets,
                            frameStats = frames,
                            onLaunch = { _, _ -> },
                            onSetAsDefault = {},
                            onOpenAppInfo = {},
                            onUninstall = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/$file.png")
    }

    /** The whole settings page in one frame, so the version on the Perf header is visible. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h1500dp-xhdpi")
    fun settingsFullPage() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context)
        composeRule.setContent {
            SimulatedDevice {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        SettingsScreen(
                            settings = settings,
                            frameStats = FrameStats(),
                            onBack = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-full.png")
    }

    /** Widgets on the home screen: header and Remove / Stack, and no Move button anywhere. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
    fun widgetsOnTheHomeScreen() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context).apply { updateWidgetsOnHome(true) }
        val widgets = WidgetStore(context)
        widgets.slots.forEach { slot -> slot.active?.let { widgets.remove(it.appWidgetId) } }
        widgets.add(
            app.uncomplace.data.PlacedWidget(
                appWidgetId = 901,
                provider = ComponentName("app.uncomplace.test", "Clock"),
                label = "Clock",
            ),
        )
        widgets.add(
            app.uncomplace.data.PlacedWidget(
                appWidgetId = 902,
                provider = ComponentName("app.uncomplace.test", "Weather"),
                label = "Weather",
            ),
        )
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SimulatedDevice {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        HomeScreen(
                            state = HomeUiState(
                                apps = SampleApps,
                                isLoading = false,
                                isDefaultLauncher = true,
                            ),
                            settings = settings,
                            widgets = widgets,
                            frameStats = FrameStats(),
                            onLaunch = { _, _ -> },
                            onSetAsDefault = {},
                            onOpenAppInfo = {},
                            onUninstall = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/widgets-home.png")
    }

    /** The stack editor: order is dragged now, so the only button left is Pull out. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
    fun stackEditorHasNoMoveButtons() {
        val slot = app.uncomplace.data.WidgetSlot(
            id = "render",
            widgets = listOf(
                app.uncomplace.data.PlacedWidget(
                    911,
                    ComponentName("app.uncomplace.test", "Clock"),
                    "Clock",
                ),
                app.uncomplace.data.PlacedWidget(
                    912,
                    ComponentName("app.uncomplace.test", "Weather"),
                    "Weather",
                ),
                app.uncomplace.data.PlacedWidget(
                    913,
                    ComponentName("app.uncomplace.test", "Notes"),
                    "Notes",
                ),
            ),
            activeIndex = 0,
        )
        composeRule.setContent {
            UncomplaceTheme {
                StackEditorDialog(
                    slot = slot,
                    onMove = { _, _ -> },
                    onPullOut = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/widgets-stack-editor.png")
    }

    /** The themeset library, as the picker shows it: every theme, and which one is applied. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
    fun themeLibrary() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    ThemePickerScreen(
                        store = app.uncomplace.data.ThemesetStore(context),
                        onBack = {},
                    )
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/themes.png")
    }

    /** The app's own mark, at the size it is drawn on the About page and as the launcher icon. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h400dp-xhdpi")
    fun appMark() {
        composeRule.setContent {
            UncomplaceTheme {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(24.dp),
                        horizontalArrangement = Arrangement.spacedBy(24.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        AppMark(size = 96.dp)
                        AppMark(size = 48.dp)
                        AppMark(size = 24.dp)
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/app-mark.png")
    }

    /**
     * The same home screen under two themesets, which is the proof that a theme is the whole look
     * and not a colour swap: palette, icon shape, icon size, label lines and clock style all come
     * from the JSON.
     */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
    fun homeUnderPixelated() = renderTheme("pixelated", "home-pixelated.png")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
    fun homeUnderTuiRetro() = renderTheme("tui-retro", "home-tui-retro.png")

    /** His theme, on his phone: the ground, the mono icons, the setup card and the date. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
    fun homeUnderHackerTerminal() = renderTheme("hacker-terminal", "home-hacker-terminal.png")

    /** The card and the date over a wallpaper, which is what he was looking at. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
    fun homeSetupCardUnderHackerTerminal() =
        renderTheme("hacker-terminal", "home-setup-card.png", defaultLauncher = false)

    private fun renderTheme(themeId: String, file: String, defaultLauncher: Boolean = true) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        app.uncomplace.data.ThemesetStore(context).select(themeId)
        val settings = SettingsStore(context)
        val widgets = WidgetStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SimulatedDevice {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        HomeScreen(
                            state = HomeUiState(
                                apps = SampleApps,
                                isLoading = false,
                                isDefaultLauncher = defaultLauncher,
                            ),
                            settings = settings,
                            widgets = widgets,
                            frameStats = FrameStats(),
                            onLaunch = { _, _ -> },
                            onSetAsDefault = {},
                            onOpenAppInfo = {},
                            onUninstall = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/$file")
    }

    private fun render(file: String) {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context)
        // The clock ticks on a coroutine loop; hold the test clock so the loop suspends instead
        // of the capture waiting on it forever.
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            SimulatedDevice {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        HomeScreen(
                            state = HomeUiState(
                                apps = SampleApps,
                                isLoading = false,
                                isDefaultLauncher = true,
                            ),
                            settings = settings,
                            widgets = WidgetStore(context),
                            frameStats = FrameStats(),
                            onLaunch = { _, _ -> },
                            onSetAsDefault = {},
                            onOpenAppInfo = {},
                            onUninstall = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/$file")
    }
}

private val StatusBarHeight = 24.dp
private val NavBarHeight = 24.dp
private val GestureSideWidth = 24.dp

/** A phone's system bars, drawn on top, with the insets the phone would report. */
@Composable
private fun SimulatedDevice(content: @Composable () -> Unit) {
    val density = LocalDensity.current
    val status = with(density) { StatusBarHeight.roundToPx() }
    val nav = with(density) { NavBarHeight.roundToPx() }
    val side = with(density) { GestureSideWidth.roundToPx() }
    CompositionLocalProvider(
        LocalSystemBars provides WindowInsets(left = 0, top = status, right = 0, bottom = nav),
        LocalSystemGestures provides WindowInsets(left = side, top = 0, right = side, bottom = nav),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(Color(0xFF07070A))) {
            content()
            SimulatedStatusBar(
                modifier = Modifier.align(Alignment.TopCenter).fillMaxWidth().height(StatusBarHeight),
            )
            SimulatedNavBar(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .height(NavBarHeight),
            )
        }
    }
}

@Composable
private fun SimulatedStatusBar(modifier: Modifier = Modifier) {
    // The phone's own clock and the panel header must agree: a render where one says 9:08 and
    // the other says 9:18 reads as broken even though both are drawn by the harness. Both now
    // format the same instant the same way.
    val context = LocalContext.current
    val clock = remember {
        val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
        LocalDateTime.now().format(DateTimeFormatter.ofPattern(pattern))
    }
    Box(modifier = modifier.background(Color.Black.copy(alpha = 0.34f))) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = clock,
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFFEDEBF1),
            )
            Spacer(Modifier.weight(1f))
            ComposeCanvas(modifier = Modifier.size(width = 54.dp, height = 11.dp)) {
                val barWidth = size.width * 0.09f
                // Signal: four bars, tallest last.
                repeat(4) { index ->
                    val height = size.height * (0.35f + index * 0.2f)
                    drawRect(
                        color = Color(0xFFEDEBF1),
                        topLeft = Offset(index * barWidth * 1.5f, size.height - height),
                        size = Size(barWidth, height),
                    )
                }
                // Wi-Fi: two arcs.
                val wifiCenter = Offset(size.width * 0.42f, size.height * 0.92f)
                repeat(2) { ring ->
                    drawArc(
                        color = Color(0xFFEDEBF1),
                        startAngle = 200f,
                        sweepAngle = 140f,
                        useCenter = false,
                        topLeft = Offset(
                            wifiCenter.x - size.height * (0.35f + ring * 0.3f),
                            wifiCenter.y - size.height * (0.35f + ring * 0.3f),
                        ),
                        size = Size(
                            size.height * (0.7f + ring * 0.6f),
                            size.height * (0.7f + ring * 0.6f),
                        ),
                        style = Stroke(width = size.height * 0.1f),
                    )
                }
                // Battery: body plus a nub.
                drawRoundRect(
                    color = Color(0xFFEDEBF1),
                    topLeft = Offset(size.width * 0.68f, size.height * 0.1f),
                    size = Size(size.width * 0.26f, size.height * 0.8f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1.5f),
                    style = Stroke(width = size.height * 0.1f),
                )
                drawRoundRect(
                    color = Color(0xFFEDEBF1),
                    topLeft = Offset(size.width * 0.95f, size.height * 0.36f),
                    size = Size(size.width * 0.05f, size.height * 0.3f),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(1f),
                )
            }
        }
        // The front camera: a waterdrop cutout, drawn where the phone has one.
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .padding(top = 2.dp)
                .size(width = 11.dp, height = 11.dp)
                .background(Color.Black, CircleShape),
        )
    }
}

@Composable
private fun SimulatedNavBar(modifier: Modifier = Modifier) {
    Box(modifier = modifier.background(Color.Black.copy(alpha = 0.12f))) {
        Box(
            modifier = Modifier
                .align(Alignment.Center)
                .size(width = 108.dp, height = 4.dp)
                .background(Color(0xFFEDEBF1).copy(alpha = 0.85f), CircleShape),
        )
    }
}

@Composable
private fun WallpaperPane(blur: Boolean, modifier: Modifier = Modifier) {
    UncomplaceTheme {
        Column(modifier = modifier.fillMaxSize()) {
            Text(
                text = if (blur) "BLURRED (DEFAULT)" else "SHARP",
                style = MaterialTheme.typography.labelSmall,
                color = Color(0xFF8E8A96),
                modifier = Modifier.padding(start = 12.dp, top = 8.dp),
            )
            Box(modifier = Modifier.weight(1f)) {
                HomeScreen(
                    state = HomeUiState(
                        apps = SampleApps,
                        isLoading = false,
                        isDefaultLauncher = true,
                    ),
                    settings = SettingsStore(LocalContext.current)
                        .apply { updateWallpaperBlur(blur) },
                    widgets = WidgetStore(LocalContext.current),
                    frameStats = FrameStats(),
                    onLaunch = { _, _ -> },
                    onSetAsDefault = {},
                    onOpenAppInfo = {},
                    onUninstall = {},
                )
            }
        }
    }
}

/**
 * A stand-in wallpaper with something to see over its whole height: a warm sky, a bright disc,
 * coarse stripes and soft blobs. The stripes are what a blur has to destroy, and nothing in it is
 * a flat black slab, so the proof image cannot be mistaken for a half-drawn screen.
 */
private fun sampleWallpaper(width: Int): Bitmap {
    val height = (width * 20) / 9
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val sky = Paint().apply {
        shader = android.graphics.LinearGradient(
            0f, 0f, 0f, height.toFloat(),
            intArrayOf(
                0xFFF6E7C1.toInt(),
                0xFFE07A5F.toInt(),
                0xFF6B4A5A.toInt(),
                0xFF3A2F3E.toInt(),
            ),
            floatArrayOf(0f, 0.42f, 0.75f, 1f),
            android.graphics.Shader.TileMode.CLAMP,
        )
    }
    canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), sky)

    // Coarse stripes over the upper two thirds: detail for the blur to remove.
    val stripe = Paint().apply { color = 0x66FFFFFF }
    var x = 0f
    while (x < width) {
        canvas.drawRect(x, 0f, x + 24f, height * 0.66f, stripe)
        x += 60f
    }

    // A bright disc and two soft blobs, spread down the height so no region is empty.
    canvas.drawCircle(
        width * 0.74f,
        height * 0.16f,
        width * 0.12f,
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFF3C4.toInt() },
    )
    canvas.drawOval(
        android.graphics.RectF(width * -0.1f, height * 0.52f, width * 0.6f, height * 0.72f),
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x88F2A65A.toInt() },
    )
    canvas.drawOval(
        android.graphics.RectF(width * 0.45f, height * 0.78f, width * 1.1f, height * 0.95f),
        Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x774A6B8A.toInt() },
    )
    return bitmap
}

private val SampleApps: List<InstalledApp> = listOf(
    // First, so the mixed case is in the picture: these two carry no mark, every other icon
    // carries one, and a mono theme has to draw the first two untouched.
    SampleApp("Bank", 0xFF6D4C41, markless = true),
    SampleApp("Notes", 0xFF37474F, markless = true),
    SampleApp("Adobe Lightroom", 0xFF001E36),
    SampleApp("Amazon", 0xFFFF9900),
    SampleApp("Digital Wellbeing", 0xFF4285F4),
    SampleApp("Google Play Store", 0xFF34A853),
    SampleApp("Instagram", 0xFFE1306C),
    SampleApp("Keep Notes", 0xFFFBBC04),
    SampleApp("Maps", 0xFF34A853),
    SampleApp("Obsidian", 0xFF7C3AED),
    SampleApp("PhonePe", 0xFF5F259F),
    SampleApp("Photos", 0xFF4285F4),
    SampleApp("Settings", 0xFF9AA0A6),
    SampleApp("WhatsApp", 0xFF25D366),
    // Two apps whose icon carries no mark at all: a flat plate. A mono theme must draw these
    // untouched rather than paint their plate in the theme colour, and they have to be in the
    // picture or that case is never seen.
)

private fun SampleApp(label: String, color: Long, markless: Boolean = false): InstalledApp = InstalledApp(
    componentName = ComponentName("app.uncomplace.sample", label.replace(" ", "")),
    label = label,
    icon = if (markless) plateIcon(color) else sampleIcon(color),
    isSystemApp = false,
        artworkCoverage = 1f,
)

/**
 * A fixture icon with a mark inside it, not a flat square: a mono theme maps an icon's luminance
 * into one colour, and a flat fill has only one luminance, so a flat fixture would render as a
 * blank tile and hide whether the glyph path works.
 */
/** An icon with no mark: one flat plate, which is what a broken adaptive icon looks like. */
private fun plateIcon(color: Long) = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
    .also { bitmap ->
        Canvas(bitmap).drawRect(
            0f,
            0f,
            144f,
            144f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toInt() },
        )
    }
    .asImageBitmap()

private fun sampleIcon(color: Long) = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888)
    .also { bitmap ->
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toInt() }
        canvas.drawRect(0f, 0f, 144f, 144f, paint)
        val mark = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = 0xFFFFFFFF.toInt() }
        canvas.drawCircle(72f, 72f, 34f, mark)
        val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toInt() }
        canvas.drawCircle(72f, 72f, 18f, inner)
    }
    .asImageBitmap()

/** A host id that belongs to no real launcher, used only to render the picker. */
private const val WIDGET_HOST_ID_FOR_RENDER = 4242

/**
 * Twenty-four apps, which is what his own home screen holds. A twelve-app render leaves a third
 * of the panel bare and makes the density look worse than it is.
 */
private val PanelApps: List<InstalledApp> = SampleApps + listOf(
    SampleApp("Calendar", 0xFF4285F4),
    SampleApp("Camera", 0xFF9AA0A6),
    SampleApp("Clock", 0xFF4285F4),
    SampleApp("Contacts", 0xFFEA4335),
    SampleApp("Discord", 0xFF5865F2),
    SampleApp("Documents", 0xFF34A853),
    SampleApp("FamApp", 0xFFFF9900),
    SampleApp("Gallery", 0xFFE1306C),
    SampleApp("Gmail", 0xFFEA4335),
    SampleApp("My Files", 0xFFFFB300),
    SampleApp("Notion", 0xFF21201E),
    SampleApp("Phone", 0xFF34A853),
)

package app.uncomplace

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.ThemesetStore
import app.uncomplace.data.WidgetStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.HomeScreen
import app.uncomplace.ui.HomeUiState
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The proof he asked for: every surface of the instrument look at 1080x2400, on black and on
 * paper, drawn by the code the phone runs.
 *
 *     ./gradlew testDebugUnitTest --tests '*InstrumentProofTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-480dpi")
class InstrumentProofTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun home(file: String) {
        ThemesetStore(context).select("instrument")
        val settings = SettingsStore(context)
        val widgets = WidgetStore(context)
        widgets.slots.forEach { slot -> slot.active?.let { widgets.remove(it.appWidgetId) } }
        // Real samples, so the plot and spectrum bands draw: a band with nothing in it does not
        // ship, and a proof that leaves them out proves nothing about them.
        val frames = FrameStats()
        frames.seedSamples((0 until 34).map { index -> 9.0 + (index * 7 % 11) + (index % 3) * 2.5 })
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Frame {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        HomeScreen(
                            state = HomeUiState(
                                apps = proofApps(),
                                isLoading = false,
                                isDefaultLauncher = true,
                            ),
                            settings = settings,
                            widgets = widgets,
                            frameStats = frames,
                            readingsOverride = ProofReadings,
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
        composeRule.onRoot().captureRoboImage("../docs/screenshots/proof-$file.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun homeDark() = home("home-dark")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun homePaper() = home("home-paper")

    /** The accessibility disclosure: the screen Play requires before the service is used. */
    private fun disclosure(file: String) {
        ThemesetStore(context).select("instrument")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Frame {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        app.uncomplace.ui.AccessibilityDisclosureScreen(
                            onConsent = {},
                            onDecline = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(600)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/proof-$file.png")
    }

    /**
     * The disclosure scrolled to its end. The question this answers is not "does the text look
     * nice" but "can the last line and both buttons be seen at once, with the footer clear of
     * them", which is what a reviewer watching the video has to be able to answer.
     */
    private fun disclosureEnd(file: String) {
        ThemesetStore(context).select("instrument")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Frame {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        app.uncomplace.ui.AccessibilityDisclosureScreen(
                            onConsent = {},
                            onDecline = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(600)
        repeat(4) {
            composeRule.onNodeWithTag("disclosure_body").performTouchInput { swipeUp() }
            composeRule.mainClock.advanceTimeBy(200)
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/proof-$file.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun disclosureEndDark() = disclosureEnd("disclosure-end-dark")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun disclosureEndPaper() = disclosureEnd("disclosure-end-paper")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun disclosureDark() = disclosure("disclosure-dark")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun disclosurePaper() = disclosure("disclosure-paper")

    /** The theme picker: the first of the pickers, and the one with previews in it. */
    private fun themePicker(file: String) {
        ThemesetStore(context).select("instrument")
        val store = ThemesetStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Frame {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        app.uncomplace.ui.settings.ThemePickerScreen(
                            store = store,
                            apps = proofApps(),
                            onBack = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(800)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/proof-$file.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun themePickerDark() = themePicker("theme-picker-dark")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun themePickerPaper() = themePicker("theme-picker-paper")

    /** The settings hub, the same 1080x2400 frame and the same grounds. */
    private fun settingsHub(file: String, startPage: app.uncomplace.ui.settings.SettingsPage? = null) {
        ThemesetStore(context).select("instrument")
        val settings = SettingsStore(context)
        val pie = app.uncomplace.data.OneHandedStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Frame {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        app.uncomplace.ui.settings.SettingsScreen(
                            settings = settings,
                            frameStats = FrameStats(),
                            onBack = {},
                            pie = pie,
                            // The appearance page draws the grid at the current values, so the
                            // proof needs apps in it or the preview proves nothing.
                            previewApps = proofApps().take(8),
                            startPage = startPage,
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/proof-$file.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun settingsDark() = settingsHub("settings-dark")

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun settingsPaper() = settingsHub("settings-paper")

    /** One page under the hub, so a page's bands are proved and not assumed. */
    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-night-xxhdpi")
    fun settingsAppearanceDark() =
        settingsHub("settings-appearance-dark", app.uncomplace.ui.settings.SettingsPage.APPEARANCE)

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h800dp-notnight-xxhdpi")
    fun settingsAppearancePaper() =
        settingsHub("settings-appearance-paper", app.uncomplace.ui.settings.SettingsPage.APPEARANCE)
}

/** The screen the phone draws into: the system bars as insets, nothing else around it. */
@androidx.compose.runtime.Composable
private fun Frame(content: @androidx.compose.runtime.Composable () -> Unit) {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val status = with(density) { 24.dp.roundToPx() }
    val nav = with(density) { 16.dp.roundToPx() }
    val bars = androidx.compose.foundation.layout.WindowInsets(0, status, 0, nav)
    androidx.compose.runtime.CompositionLocalProvider(
        app.uncomplace.ui.LocalSystemBars provides bars,
        app.uncomplace.ui.LocalSystemGestures provides bars,
    ) { content() }
}

/** Twelve names, the way a phone's first screen reads. */
private val ProofNames = listOf(
    "Maps", "Wallet", "Camera", "Photos", "Signal", "Tasks",
    "Notes", "Drive", "Radio", "Bank", "Keys", "Games",
)

/** A phone's app list: forty marks on different grounds, which is what a launcher actually holds. */
private fun proofApps(): List<app.uncomplace.data.InstalledApp> = run {
    val grounds = listOf(
        0xFF1B1B1B, 0xFFF2F2F2, 0xFFE2523B, 0xFF2F6FEB, 0xFF1E7A3C,
        0xFF7A2FBF, 0xFFF2B01E, 0xFF9AA0A6, 0xFF0B3D5C, 0xFFB0306E,
    )
    val marks = listOf("M", "W", "C", "P", "S", "T", "N", "D", "R", "B", "K", "G")
    (0 until 40).map { index ->
        app.uncomplace.data.InstalledApp(
            componentName = android.content.ComponentName("app.sample", "App" + index),
            label = ProofNames[index % ProofNames.size],
            icon = realIcon(grounds[index % grounds.size], index),
            isSystemApp = false,
            artworkCoverage = 1f,
        )
    }
}

/**
 * One icon, made the way a phone's icon is made: the framework's own icon artwork on a coloured
 * plate. The shapes are real (a camera, a handset, a folder), so the threshold is proved on
 * artwork rather than on a letter in a box.
 */
private fun realIcon(ground: Long, seed: Int): androidx.compose.ui.graphics.ImageBitmap {
    val size = 192
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(ground.toInt())
    val luma = (((ground shr 16 and 0xFF) * 299 + (ground shr 8 and 0xFF) * 587 + (ground and 0xFF) * 114) / 1000)
    val ink = if (luma > 140) 0xFF101010.toInt() else 0xFFFFFFFF.toInt()
    val artwork = androidx.core.content.ContextCompat.getDrawable(
        androidx.test.core.app.ApplicationProvider.getApplicationContext(),
        RealIcons[seed % RealIcons.size],
    )
    if (artwork != null) {
        val inset = 34
        artwork.setBounds(inset, inset, size - inset, size - inset)
        artwork.setTint(ink)
        artwork.draw(canvas)
    }
    return bitmap.asImageBitmap()
}

/** Twelve real icon drawables, the framework's own artwork. */
private val RealIcons = listOf(
    android.R.drawable.ic_menu_camera,
    android.R.drawable.ic_menu_call,
    android.R.drawable.ic_menu_gallery,
    android.R.drawable.ic_menu_send,
    android.R.drawable.ic_menu_edit,
    android.R.drawable.ic_menu_save,
    android.R.drawable.ic_menu_search,
    android.R.drawable.ic_menu_myplaces,
    android.R.drawable.ic_menu_agenda,
    android.R.drawable.ic_menu_compass,
    android.R.drawable.ic_menu_manage,
    android.R.drawable.ic_menu_preferences,
)

/** The readings the instrument's header draws: fixed, because a test harness has no battery. */
private val ProofReadings = app.uncomplace.ui.panel.PanelReadings(
    batteryPercent = 68,
    charging = false,
    memoryUsedBytes = 3_400_000_000L,
    memoryTotalBytes = 8_000_000_000L,
    storageUsedBytes = 118_000_000_000L,
    storageTotalBytes = 256_000_000_000L,
    network = "5G",
    appCount = 40,
)

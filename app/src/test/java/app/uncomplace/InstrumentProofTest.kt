package app.uncomplace

import android.content.Context
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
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
        val frames = FrameStats()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            Frame {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        HomeScreen(
                            state = HomeUiState(
                                apps = ProofApps,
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
private val ProofApps: List<app.uncomplace.data.InstalledApp> = run {
    val grounds = listOf(
        0xFF1B1B1B, 0xFFF2F2F2, 0xFFE2523B, 0xFF2F6FEB, 0xFF1E7A3C,
        0xFF7A2FBF, 0xFFF2B01E, 0xFF9AA0A6, 0xFF0B3D5C, 0xFFB0306E,
    )
    val marks = listOf("M", "W", "C", "P", "S", "T", "N", "D", "R", "B", "K", "G")
    (0 until 40).map { index ->
        app.uncomplace.data.InstalledApp(
            componentName = android.content.ComponentName("app.sample", "App" + index),
            label = ProofNames[index % ProofNames.size],
            icon = proofIcon(grounds[index % grounds.size], index, marks[index % marks.size]),
            isSystemApp = false,
            artworkCoverage = 1f,
        )
    }
}

/**
 * One icon: a ground with a mark on it, drawn the way a real icon arrives. Half of them are light
 * grounds with a dark mark, half dark grounds with a light mark, so the threshold rule is proved on
 * both rather than on the easy case.
 */
private fun proofIcon(
    ground: Long,
    seed: Int,
    mark: String,
): androidx.compose.ui.graphics.ImageBitmap {
    val size = 192
    val bitmap = android.graphics.Bitmap.createBitmap(size, size, android.graphics.Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(ground.toInt())
    val luma = (((ground shr 16 and 0xFF) * 299 + (ground shr 8 and 0xFF) * 587 + (ground and 0xFF) * 114) / 1000)
    val markColor = if (luma > 140) 0xFF101010.toInt() else 0xFFF4F4F4.toInt()
    val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
        color = markColor
        style = android.graphics.Paint.Style.STROKE
        strokeWidth = 14f
    }
    val fill = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = markColor }
    when (seed % 3) {
        0 -> {
            // A plate with a glyph on it, the way a real icon is drawn.
            val glyph = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = markColor
                textSize = 96f
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            canvas.drawText(mark, 96f, 128f, glyph)
        }
        1 -> {
            // A two-tone mark: a filled bar, a rule, and the app's letter, which is what most
            // marks actually are.
            canvas.drawRect(48f, 40f, 144f, 70f, fill)
            canvas.drawRect(48f, 148f, 108f, 168f, fill)
            val glyph = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = markColor
                textSize = 64f
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            canvas.drawText(mark, 96f, 122f, glyph)
        }
        else -> {
            // A glyph alone on transparency, so the mask is the mark and the ground shows through.
            canvas.drawColor(0x00000000)
            val glyph = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = markColor
                style = android.graphics.Paint.Style.STROKE
                strokeWidth = 16f
            }
            canvas.drawCircle(96f, 96f, 52f, glyph)
            canvas.drawLine(96f, 44f, 96f, 148f, glyph)
            val letter = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = markColor
                textSize = 56f
                textAlign = android.graphics.Paint.Align.CENTER
                typeface = android.graphics.Typeface.DEFAULT_BOLD
            }
            canvas.drawText(mark, 96f, 116f, letter)
        }
    }
    return bitmap.asImageBitmap()
}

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

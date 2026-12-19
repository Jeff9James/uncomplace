package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.WidgetStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.HomeScreen
import app.uncomplace.ui.HomeUiState
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.systemBarsInsets
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The screenshots show what the layout looks like; this checks the numbers behind them.
 *
 * What this proves off-device: the screens read Compose's live window insets rather than a value
 * captured at startup, and a given inset turns into real padding. What it cannot prove: that
 * Android hands this app a non-zero inset on a particular phone. That half is the system's and
 * only a device answers it, which is why the app logs a warning when the top inset is zero and
 * prints the insets it saw on the performance page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class InsetLayoutTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val statusBar = 24.dp
    private val screenHeight = 780.dp

    @Test
    fun theMarkAndThePillClearAGivenInset() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val statusPx = with(composeRule.density) { statusBar.roundToPx() }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            CompositionLocalProvider(LocalSystemBars provides WindowInsets(top = statusPx)) {
                UncomplaceTheme {
                    CompositionLocalProvider(LocalReducedMotion provides true) {
                        HomeScreen(
                            state = HomeUiState(
                                apps = listOf(LayoutApp("Settings")),
                                isLoading = false,
                                isDefaultLauncher = true,
                            ),
                            settings = SettingsStore(context),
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
        composeRule.mainClock.advanceTimeBy(500)

        val mark = composeRule.onNodeWithContentDescription("uncomplace settings")
            .getUnclippedBoundsInRoot()
        assertTrue(
            "the settings mark starts at ${mark.top}, inside the $statusBar status bar",
            mark.top >= statusBar,
        )

        val pill = composeRule.onNodeWithText("All apps").getUnclippedBoundsInRoot()
        assertTrue(
            "the pill ends at ${pill.bottom}, past the bottom of the $screenHeight screen",
            pill.bottom <= screenHeight,
        )
    }

    @Test
    fun productionReadsTheLiveWindowInsets() {
        var fromFallback: WindowInsets? = null
        var fromCompose: WindowInsets? = null
        composeRule.setContent {
            fromFallback = systemBarsInsets()
            fromCompose = WindowInsets.systemBars
        }
        composeRule.waitForIdle()
        assertSame(
            "systemBarsInsets() must hand back Compose's own live insets when nothing overrides " +
                "them, not a copy captured at startup",
            fromCompose,
            fromFallback,
        )
    }
}

private fun LayoutApp(label: String): InstalledApp = InstalledApp(
    componentName = ComponentName("app.uncomplace.sample", label),
    label = label,
    icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap(),
    isSystemApp = false,
)

package app.uncomplace

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.OneHandedStore
import app.uncomplace.data.SettingsStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.settings.SettingsScreen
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
 * The settings hub, rendered by the code the phone runs: the eight subsection rows in order,
 * then About below a divider. Every row carries a name, a one-line description and a chevron.
 *
 *     ./gradlew testDebugUnitTest --tests '*SettingsHubScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class SettingsHubScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /**
     * The appearance page, which is the page he compares against his own reference: caps section
     * headers, roomy rows, the switch, the slider with its tick marks, and chips as rounded
     * outlines with the chosen one filled. The hub is opened by tapping its first row, so the
     * frame comes from the same code path the phone runs.
     */
    @Test
    fun theAppearancePage() {
        val settings = SettingsStore(context)
        val pie = OneHandedStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Frame {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            SettingsScreen(
                                settings = settings,
                                frameStats = FrameStats(),
                                onBack = {},
                                pie = pie,
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        val appearance = composeRule.onAllNodesWithText("Appearance").fetchSemanticsNodes()
        if (appearance.isNotEmpty()) {
            composeRule.onAllNodesWithText("Appearance")[0].performClick()
            composeRule.mainClock.advanceTimeBy(1_000)
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-appearance.png")
    }

    @Test
    fun theHub() {
        val settings = SettingsStore(context)
        val pie = OneHandedStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Frame {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            SettingsScreen(
                                settings = settings,
                                frameStats = FrameStats(),
                                onBack = {},
                                pie = pie,
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-hub.png")
    }
}

@Composable
private fun Frame(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            content()
        }
    }
}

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
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.flow.FlowAction
import app.uncomplace.flow.FlowRule
import app.uncomplace.flow.FlowStore
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.flow.FlowScreen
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
 * The Flow page, rendered by the code the phone runs.
 *
 * Recorded rather than compared, like the JSON surfaces: the point of the test is the picture.
 * Read it, and a line that touches a border, a label that does not fit or a colour that vanishes
 * into its ground is the failure.
 *
 *     ./gradlew testDebugUnitTest --tests '*FlowScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class FlowScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** Two rules, one on and one off, so both row states are on screen at once. */
    private fun seededStore(): FlowStore {
        val store = FlowStore(context)
        store.updateEnabled(true)
        store.put(
            FlowRule(
                id = "flow-edge-drawer",
                name = "Left edge opens the drawer",
                actions = listOf(FlowAction(FlowAction.TYPE_LAUNCH, target = "com.android.settings")),
            ),
        )
        store.put(
            FlowRule(
                id = "flow-volume-media",
                name = "Volume keys set media volume",
                enabled = false,
                actions = listOf(FlowAction(FlowAction.TYPE_LAUNCH, target = "com.spotify.music")),
            ),
        )
        return store
    }

    @Test
    fun theFlowPageWithTwoRules() {
        seededStore()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            FlowScreen(onBack = {})
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/flow-rules.png")
    }
}

@Composable
private fun PhoneFrame(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            content()
        }
    }
}

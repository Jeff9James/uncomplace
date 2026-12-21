package app.uncomplace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import app.uncomplace.data.PieSetup
import app.uncomplace.ui.pie.HANDLE_TAG
import app.uncomplace.ui.pie.PieLayer
import app.uncomplace.ui.pie.RING_TAG
import app.uncomplace.ui.theme.UncomplaceTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The handle opens the ring, and the ring stays open after the finger lifts.
 *
 * This is the test the phone needed. He reported the handle twice: that the ring only exists while
 * the finger is down, and that the handle could not be found. The emulator smoke photographed the
 * home screen twice and got the same picture, which proves the gesture never opened the ring, not
 * that it works.
 *
 * The gesture is driven the way a finger drives it, through the same pointer input the phone runs,
 * and the assertion is on the ring's presence after the gesture has ended.
 *
 * One case deliberately lives in the instrumented test instead of here: a finger landing at an
 * absolute point near the screen edge. In this harness the handle reports its bounds at the
 * top-left of the window, so an absolute point cannot be trusted to be on the handle, and a test
 * that failed on that would be reporting the harness rather than the app. HandleEdgeTest asks the
 * same question on the emulator, where the layout is real.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class PieLatchTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun render(setup: PieSetup) {
        composeRule.setContent {
            UncomplaceTheme {
                Layer(setup)
            }
        }
    }

    @Composable
    private fun Layer(setup: PieSetup) {
        Box(modifier = Modifier.fillMaxSize()) {
            PieLayer(
                setup = setup,
                apps = emptyList(),
                recent = emptyList(),
                onLaunch = { _, _ -> },
                onRecordLaunch = { },
                hintShown = true,
                onHintSeen = {},
            )
        }
    }

    @Test
    fun theRingIsClosedBeforeTheGesture() {
        render(PieSetup())
        composeRule.onNodeWithTag(RING_TAG).assertDoesNotExist()
        composeRule.onNodeWithTag(HANDLE_TAG).assertIsDisplayed()
    }

    /** The fault he reported: a drag inward from the handle has to open the ring. */
    @Test
    fun aDragInwardFromTheHandleOpensTheRing() {
        render(PieSetup())
        composeRule.onNodeWithTag(HANDLE_TAG).performTouchInput {
            swipe(
                start = centerRight,
                end = centerRight - Offset(width.toFloat() * 0.9f, 0f),
                durationMillis = 300,
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RING_TAG).assertExists()
    }

    /** And it stays open: a ring that closes when the finger lifts cannot be read or tapped. */
    @Test
    fun theRingStaysOpenAfterTheFingerLifts() {
        render(PieSetup())
        composeRule.onNodeWithTag(HANDLE_TAG).performTouchInput {
            swipe(
                start = centerRight,
                end = centerRight - Offset(width.toFloat() * 0.9f, 0f),
                durationMillis = 300,
            )
        }
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(2_000)
        composeRule.onNodeWithTag(RING_TAG).assertExists()
    }

    /** The other half of what he reported: a tap on the handle opens the ring too. */
    @Test
    fun aTapOnTheHandleOpensTheRing() {
        render(PieSetup())
        composeRule.onNodeWithTag(HANDLE_TAG).performTouchInput { click(center) }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RING_TAG).assertExists()
    }
}

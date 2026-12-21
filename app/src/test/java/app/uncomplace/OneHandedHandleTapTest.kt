package app.uncomplace

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.printToString
import androidx.compose.ui.test.performTouchInput
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSide
import app.uncomplace.data.Themeset
import app.uncomplace.ui.onehanded.ONE_HANDED_HANDLE_TAG
import app.uncomplace.ui.onehanded.ONE_HANDED_RING_TAG
import app.uncomplace.ui.onehanded.OneHandedLayer
import app.uncomplace.ui.theme.ThemeSurface
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A finger on the visible handle has to open the ring.
 *
 * He has reported a handle that does nothing twice. Everything else we run asks the drawing code
 * what it drew, or swipes at a coordinate derived by hand, and neither of those is a touch on the
 * real handle: a mark in the wrong place, a touch box that is not where the mark is, and a
 * gesture that never fires all pass both. This renders the real [OneHandedLayer] in the real layout and
 * clicks the handle node itself, so the only way it can pass is if a press on the handle reaches
 * the gesture and opens the ring.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h400dp-xhdpi")
class OneHandedHandleTapTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun setLayer(side: OneHandedSide) {
        composeRule.setContent {
            ThemeSurface(themeset = Themeset.Default) {
                Box(modifier = Modifier.fillMaxSize()) {
                    OneHandedLayer(
                        setup = OneHandedSetup.Default.copy(side = side),
                        apps = emptyList(),
                        recent = emptyList(),
                        onLaunch = { _, _ -> },
                        onRecordLaunch = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
    }

    @Test
    fun aTapOnTheRightHandleOpensTheRing() {
        setLayer(OneHandedSide.RIGHT)
        composeRule.onNodeWithTag(ONE_HANDED_RING_TAG).assertDoesNotExist()
        composeRule.onNodeWithTag(ONE_HANDED_HANDLE_TAG).assertExists()
        composeRule.onNodeWithTag(ONE_HANDED_HANDLE_TAG).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ONE_HANDED_RING_TAG).assertExists(tree())
    }

    @Test
    fun aTapOnTheLeftHandleOpensTheRing() {
        setLayer(OneHandedSide.LEFT)
        composeRule.onNodeWithTag(ONE_HANDED_RING_TAG).assertDoesNotExist()
        composeRule.onNodeWithTag(ONE_HANDED_HANDLE_TAG).assertExists()
        composeRule.onNodeWithTag(ONE_HANDED_HANDLE_TAG).performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ONE_HANDED_RING_TAG).assertExists(tree())
    }

    @Test
    fun aDragInwardOpensTheRing() {
        setLayer(OneHandedSide.RIGHT)
        composeRule.onNodeWithTag(ONE_HANDED_RING_TAG).assertDoesNotExist()
        // The drag the gesture actually documents: inward past OPEN_DISTANCE_DP, then up.
        composeRule.onNodeWithTag(ONE_HANDED_HANDLE_TAG).performTouchInput {
            down(center)
            advanceEventTime(50)
            moveBy(Offset(-200f, 0f))
            advanceEventTime(50)
            moveBy(Offset(-40f, 0f))
            advanceEventTime(50)
            up()
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(ONE_HANDED_RING_TAG).assertExists(tree())
    }

    /** The tree at the moment of the failure, so the next red run says why instead of just no. */
    private fun tree(): String =
        "the ring did not open. The tree after the gesture was:\n" +
            composeRule.onRoot(useUnmergedTree = true).printToString(maxDepth = 8)
}

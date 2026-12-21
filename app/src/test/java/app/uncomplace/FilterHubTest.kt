package app.uncomplace

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.uncomplace.ui.settings.FilterScreen
import app.uncomplace.ui.theme.UncomplaceTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The screen filter became a hub of five rows, and a hub with no way back is a trap. This presses
 * the door: the hub lists its five sections and none of the filter's own controls, one section
 * opens, and Back returns to the hub rather than leaving the page.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class FilterHubTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theHubOpensASectionAndBackReturnsToIt() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                FilterScreen(onBack = {})
            }
        }
        composeRule.mainClock.advanceTimeBy(500)

        // The hub: its sections are here, and the filter's own controls are not.
        composeRule.onNodeWithText("Veil").assertIsDisplayed()
        composeRule.onNodeWithText("Permissions").assertIsDisplayed()
        composeRule.onNodeWithText("Dim").assertDoesNotExist()

        // Into one section.
        composeRule.onNodeWithText("Veil").performClick()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithText("Veil now").assertIsDisplayed()
        composeRule.onNodeWithText("Permissions").assertDoesNotExist()

        // Back returns to the hub, it does not leave the page.
        composeRule.onNodeWithContentDescription("Back", useUnmergedTree = true)
            .performClick()
        composeRule.mainClock.advanceTimeBy(500)
        composeRule.onNodeWithText("Permissions").assertIsDisplayed()
        composeRule.onNodeWithText("Veil now").assertDoesNotExist()
    }
}

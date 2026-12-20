package app.uncomplace

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.SettingsStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.settings.SettingsScreen
import app.uncomplace.ui.theme.UncomplaceTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Drawer widgets are only a real setting when the app drawer is a surface of its own. The row stays
 * on the page either way, disabled with a reason rather than hidden, and the reason names the same
 * option the option above it is called: "Make App Drawer the home screen".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SettingsWidgetRowsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theDrawerWidgetRowIsDisabledAndSaysWhyWhenTheDrawerIsNotHome() {
        val settings = settings().apply { updateDrawerIsHome(false) }
        show(settings)

        composeRule.onNodeWithText("Widgets on the app drawer").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("widgets-on-drawer-switch").performScrollTo().assertIsNotEnabled()
        composeRule.onNodeWithText(
            "Turn on \"Make App Drawer the home screen\" first. Until the app drawer is a " +
                "surface of its own, widgets have nowhere to sit there.",
        ).performScrollTo().assertIsDisplayed()
    }

    @Test
    fun theDrawerWidgetRowWorksOnceTheDrawerIsHome() {
        val settings = settings().apply { updateDrawerIsHome(true) }
        show(settings)

        composeRule.onNodeWithText("Make App Drawer the home screen").performScrollTo()
            .assertIsDisplayed()
        composeRule.onNodeWithTag("widgets-on-drawer-switch").performScrollTo().assertIsEnabled()
        composeRule.onNodeWithText(
            "Off hides them there. Holding empty space brings them back.",
        ).performScrollTo().assertIsDisplayed()
    }

    private fun settings() = SettingsStore(ApplicationProvider.getApplicationContext<Context>())

    private fun show(settings: SettingsStore) {
        composeRule.setContent {
            UncomplaceTheme {
                SettingsScreen(settings = settings, frameStats = FrameStats(), onBack = {})
            }
        }
        composeRule.waitForIdle()
    }
}

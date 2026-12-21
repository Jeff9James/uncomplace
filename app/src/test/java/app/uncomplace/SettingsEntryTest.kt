package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.WidgetStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.HomeScreen
import app.uncomplace.ui.HomeUiState
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The settings mark is the launcher's only door into settings, so it is worth a test that
 * presses it rather than a claim that it can be pressed.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SettingsEntryTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theMarkOpensSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    HomeScreen(
                        state = HomeUiState(
                            apps = listOf(EntryApp("Settings", 0xFF9AA0A6)),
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
        composeRule.mainClock.advanceTimeBy(500)

        // Closed to begin with: the settings page's own heading is not on screen.
        composeRule.onNodeWithText("Grid columns").assertDoesNotExist()

        composeRule.onNodeWithContentDescription("uncomplace settings", useUnmergedTree = true)
            .performClick()
        composeRule.mainClock.advanceTimeBy(1_000)

        // The page's first section heading and its own back affordance: the two things that say
        // the settings page is the screen in front of the user, whatever the page has grown to.
        // The row this test used to look for ("Grid columns") now sits below the fold on a 780dp
        // screen because the lock screen section was added above it, and a lazy list does not
        // compose what is off screen, so asserting on it would assert on the page's length.
        composeRule.onNodeWithText("APPEARANCE").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Back", useUnmergedTree = true)
            .assertIsDisplayed()
    }
}

private fun EntryApp(label: String, color: Long): InstalledApp = InstalledApp(
    componentName = ComponentName("app.uncomplace.sample", label),
    label = label,
    icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawRect(0f, 0f, 96f, 96f, Paint().apply { this.color = color.toInt() })
    }.asImageBitmap(),
    isSystemApp = false,
        artworkCoverage = 1f,
)

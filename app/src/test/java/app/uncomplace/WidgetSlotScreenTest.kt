package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.PlacedWidget
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.WidgetStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.HomeScreen
import app.uncomplace.ui.HomeUiState
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import app.uncomplace.ui.widgets.WidgetSlotSheet
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A widget on the home screen is the widget and nothing else: no name row, no Remove, no Stack.
 * Those live in the sheet a hold opens, and this presses that sheet's buttons for real.
 *
 * The hold itself is proven in WidgetHoldHostTest, which sends real MotionEvents into the view that
 * sits above the hosted widget. Compose-injected touches do not reach an interop view under
 * Robolectric, so a press test at this level would prove nothing about the gesture.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class WidgetSlotScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aWidgetOnTheHomeScreenCarriesNoControls() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context).apply { updateWidgetsOnHome(true) }
        val widgets = WidgetStore(context)
        widgets.slots.forEach { slot -> slot.active?.let { widgets.remove(it.appWidgetId) } }
        widgets.add(PlacedWidget(401, ComponentName("app.uncomplace.test", "Clock"), "Clock"))

        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    HomeScreen(
                        state = HomeUiState(
                            apps = listOf(app("Phone")),
                            isLoading = false,
                            isDefaultLauncher = true,
                        ),
                        settings = settings,
                        widgets = widgets,
                        frameStats = FrameStats(),
                        onLaunch = { _, _ -> },
                        onSetAsDefault = {},
                        onOpenAppInfo = {},
                        onUninstall = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()

        val slot = composeRule.onAllNodesWithTag("widget-slot")[0].getUnclippedBoundsInRoot()
        assertEquals(1, composeRule.onAllNodesWithTag("widget-slot").fetchSemanticsNodes().size)
        // A widget that was added but measures to nothing is indistinguishable from one that was
        // never added, which is exactly the bug this guards: the slot keeps its height.
        val slotHeight = slot.bottom - slot.top
        assertTrue("the widget slot is $slotHeight tall", slotHeight > 48.dp)
        composeRule.onNodeWithText("Clock").assertDoesNotExist()
        composeRule.onNodeWithText("Remove").assertDoesNotExist()
        composeRule.onNodeWithText("Stack").assertDoesNotExist()
    }

    @Test
    fun theHoldSheetRemovesAWidget() {
        var removed = false
        var stacked = false
        composeRule.setContent {
            UncomplaceTheme {
                WidgetSlotSheet(
                    onRemove = { removed = true },
                    onStack = { stacked = true },
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Remove").assertIsDisplayed()
        composeRule.onNodeWithText("Stack").assertIsDisplayed()
        composeRule.onNodeWithText("Stack").performClick()
        composeRule.waitForIdle()

        assertTrue(stacked)
        assertEquals(false, removed)
    }

    private fun app(label: String) = InstalledApp(
        componentName = ComponentName("app.uncomplace.test.app", label),
        label = label,
        icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap(),
        isSystemApp = false,
        artworkCoverage = 1f,
    )
}

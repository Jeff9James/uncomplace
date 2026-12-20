package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Widgets move by drag and only by drag. This renders the real home screen with two widgets on it,
 * presses one for real, drags it, and reads the store afterwards: a test that a menu has no Move
 * button would pass just as well if dragging did nothing.
 *
 * The drag is read on the slot's own Compose content, which includes the header row. The hosted
 * widget view below it belongs to another app and keeps its own touches, so the header is where a
 * drag is reliable. That is what these presses use, and it is what the report says.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class WidgetDragTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun draggingAWidgetDownTheHomeScreenReordersIt() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context).apply {
            updateWidgetsOnHome(true)
            updateDrawerIsHome(false)
        }
        val widgets = WidgetStore(context)
        widgets.add(widget(101, "Clock"))
        widgets.add(widget(102, "Weather"))
        assertEquals(listOf(101, 102), widgets.slots.map { it.active!!.appWidgetId })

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

        // No Move anywhere: the only way a widget changes place is the drag below.
        composeRule.onNodeWithText("Move").assertDoesNotExist()

        composeRule.onAllNodesWithTag("widget-slot")[0].performTouchInput {
            down(center)
            // Hold past the long-press threshold, then carry the row past its neighbour.
            advanceEventTime(1_000)
            moveBy(Offset(0f, 260f))
            advanceEventTime(200)
            moveBy(Offset(0f, 260f))
            advanceEventTime(200)
            up()
        }
        composeRule.waitForIdle()

        assertEquals(listOf(102, 101), WidgetStore(context).slots.map { it.active!!.appWidgetId })
    }

    @Test
    fun aWidgetCannotBeDraggedOutOfItsOwnList() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context).apply { updateWidgetsOnHome(true) }
        val widgets = WidgetStore(context)
        widgets.add(widget(201, "Clock"))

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

        composeRule.onAllNodesWithTag("widget-slot")[0].performTouchInput {
            down(center)
            advanceEventTime(1_000)
            moveBy(Offset(0f, -900f))
            advanceEventTime(200)
            up()
        }
        composeRule.waitForIdle()

        val slots = WidgetStore(context).slots
        assertEquals(1, slots.size)
        assertTrue(slots.single().widgets.any { it.appWidgetId == 201 })
    }

    /**
     * A widget carries no controls of its own: holding it opens its menu, and the menu is the only
     * place Remove and Stack live. This presses the widget for real and then presses Remove.
     */
    @Test
    fun aHoldOnTheWidgetOpensItsMenuAndRemoveWorks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val settings = SettingsStore(context).apply { updateWidgetsOnHome(true) }
        val widgets = WidgetStore(context)
        widgets.add(widget(301, "Clock"))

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

        // The widget is the whole slot: no title row, no buttons on the screen.
        composeRule.onNodeWithText("Clock").assertDoesNotExist()
        composeRule.onNodeWithText("Remove").assertDoesNotExist()

        composeRule.onAllNodesWithTag("widget-slot")[0].performTouchInput { longClick() }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Remove").assertIsDisplayed()
        composeRule.onNodeWithText("Stack").assertIsDisplayed()
        composeRule.onNodeWithText("Remove").performClick()
        composeRule.waitForIdle()

        assertEquals(0, WidgetStore(context).slots.size)
    }

    private fun widget(id: Int, label: String) = PlacedWidget(
        appWidgetId = id,
        provider = ComponentName("app.uncomplace.test", label),
        label = label,
    )

    private fun app(label: String) = InstalledApp(
        componentName = ComponentName("app.uncomplace.test.app", label),
        label = label,
        icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap(),
        isSystemApp = false,
    )
}

package app.uncomplace

import android.content.ComponentName
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotFocused
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNode
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.requestFocus
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.ui.settings.RingHoldPicker
import app.uncomplace.ui.settings.StepAsideList
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The surfaces this block draws, seen without the device: the list of apps the ring stays out of,
 * and the picker for what a hold runs.
 *
 * Both are drawn from the composables the app itself draws, so a row that loses its switch or a
 * picker that flattens seventy actions into one list shows up in a frame rather than in a review.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class OneHandedHoldRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** Four apps, each with a real icon, so the rows are drawn as they are on the phone. */
    private fun apps(): List<InstalledApp> {
        val icon = android.graphics.Bitmap
            .createBitmap(24, 24, android.graphics.Bitmap.Config.ARGB_8888)
            .asImageBitmap()
        return listOf("Maps", "Gallery", "Chess", "Notes").map { name ->
            InstalledApp(
                componentName = ComponentName("app.uncomplace.fixture", name),
                label = name,
                icon = icon,
                isSystemApp = false,
                artworkCoverage = 1f,
                glyph = null,
            )
        }
    }

    /** The rows, with two apps already stepped aside, which is the state worth seeing. */
    @Test
    fun theStepAsideRowsDrawEveryApp() {
        val apps = apps()
        val selected = apps.take(2).map { it.componentName.packageName }
        composeRule.setContent {
            UncomplaceTheme {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("onehanded-step-aside-rows"),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    StepAsideList(apps = apps, selected = selected, onToggle = {})
                }
            }
        }
        composeRule.waitForIdle()
        apps.forEach { composeRule.onNodeWithText(it.label).assertExists() }
        composeRule.onNodeWithTag("onehanded-step-aside-rows")
            .captureRoboImage("../docs/screenshots/onehanded-step-aside-rows.png")
    }

    /**
     * The search field, held to the two things it has to do: it waits for a finger, and it filters.
     *
     * Drawn outside a dialog window on purpose. A text field inside a dialog window does not report
     * idle under Robolectric in this project, so a frame of the dialog cannot be taken here; what
     * the field does can be, and this is it. The dialog's own frame is taken on a device.
     */
    @Test
    fun theSearchFieldWaitsForATouchAndThenFilters() {
        val apps = apps()
        composeRule.setContent {
            UncomplaceTheme {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("onehanded-step-aside-search"),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    StepAsideList(apps = apps, selected = emptyList(), onToggle = {})
                }
            }
        }
        composeRule.waitForIdle()
        // Nothing is focused when the list opens, so nothing types itself and no keyboard covers
        // the list before anyone asked for it.
        composeRule.onNode(hasSetTextAction()).assertIsNotFocused()
        apps.forEach { composeRule.onNodeWithText(it.label).assertExists() }

        // A search narrows the list to the rows it matches, and drops the ones it does not.
        composeRule.onNode(hasSetTextAction()).requestFocus()
        composeRule.onNode(hasSetTextAction()).performTextInput("gal")
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Gallery").assertExists()
        composeRule.onNodeWithText("Maps").assertDoesNotExist()
        composeRule.onNodeWithText("Chess").assertDoesNotExist()
    }

    /** The picker for a hold on the ring's centre: the actions under their groups, then the rings. */
    @Test
    fun theHoldPickerGroupsTheActionsAndWhatTheyOpen() {
        val rings = OneHandedSetup.Default.rings
        composeRule.setContent {
            UncomplaceTheme {
                RingHoldPicker(
                    rings = rings,
                    onPick = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Second action on a hold of the centre").assertExists()
        captureScreenRoboImage("../docs/screenshots/onehanded-hold-picker.png")
    }
}

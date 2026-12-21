package app.uncomplace

import android.content.ComponentName
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.ui.settings.RingHoldPicker
import app.uncomplace.ui.settings.StepAsideDialog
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
 * The list is drawn twice on purpose. Once as rows with no dialog around them, and once inside the
 * dialog it really opens in. A picture of the rows is the one worth having, and a dialog lives in
 * its own window: when one of the two hangs, the pair says which.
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

    /** The same list in the dialog it opens in, so the frame is what he actually sees. */
    @Test
    fun theStepAsideDialogHoldsTheSameList() {
        val apps = apps()
        val selected = apps.take(2).map { it.componentName.packageName }
        composeRule.setContent {
            UncomplaceTheme {
                StepAsideDialog(
                    apps = apps,
                    selected = selected,
                    onToggle = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Apps it stays out of").assertExists()
        apps.forEach { composeRule.onNodeWithText(it.label).assertExists() }
        captureScreenRoboImage("../docs/screenshots/onehanded-step-aside.png")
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

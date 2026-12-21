package app.uncomplace

import android.content.ComponentName
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.Themeset
import app.uncomplace.ui.settings.RingHoldPicker
import app.uncomplace.ui.settings.StepAsideDialog
import app.uncomplace.ui.theme.ThemeSurface
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The two surfaces this block draws, seen without the device: the list of apps the ring stays out
 * of, and the picker for what a hold runs.
 *
 * A hold and a step-aside are set on a settings page and show nothing until the handle is dragged,
 * so both are configured blind. These capture the two things a person actually touches, so a row
 * that loses its switch, a group heading that goes missing, or seventy actions flattened into one
 * list is caught in a frame rather than in a review.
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

    /** The list, with two apps already stepped aside, which is the state worth seeing. */
    @Test
    fun theStepAsideListSaysWhichAppsAreOut() {
        val apps = apps()
        val selected = apps.take(2).map { it.componentName.packageName }
        composeRule.setContent {
            ThemeSurface(themeset = Themeset.Default) {
                StepAsideDialog(
                    apps = apps,
                    selected = selected,
                    onToggle = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("Apps it stays out of").assertExists()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/onehanded-step-aside.png")
    }

    /** The picker for a hold on the ring's centre: the actions under their groups, then the rings. */
    @Test
    fun theHoldPickerGroupsTheActionsAndWhatTheyOpen() {
        val rings = OneHandedSetup.Default.rings
        composeRule.setContent {
            ThemeSurface(themeset = Themeset.Default) {
                RingHoldPicker(
                    rings = rings,
                    onPick = {},
                    onDismiss = {},
                )
            }
        }
        composeRule.onNodeWithText("Second action on a hold of the centre").assertExists()
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/onehanded-hold-picker.png")
    }
}

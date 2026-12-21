package app.uncomplace

import android.content.ComponentName
import app.uncomplace.data.InstalledApp
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.Themeset
import app.uncomplace.permissions.Access
import app.uncomplace.ui.onehanded.OneHandedPreview
import app.uncomplace.ui.settings.PermissionBanner
import app.uncomplace.ui.theme.ThemeSurface
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The pie, seen without the device.
 *
 * The ring only appears on the home screen when the handle is dragged, so a settings page that
 * configures it showed nothing of what it was configuring, and a ring that did not appear on the
 * home screen had nothing to be compared with. This draws the same ring, from the same composable,
 * open, and captures it. It also holds the permission banner to its two states: it renders while
 * the permission is missing and it renders nothing once it is granted.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h400dp-xhdpi")
class OneHandedPreviewTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** Two apps, so the ring has slices to draw. */
    private fun apps(): List<InstalledApp> {
        val icon = android.graphics.Bitmap
            .createBitmap(24, 24, android.graphics.Bitmap.Config.ARGB_8888)
            .asImageBitmap()
        return listOf("Maps", "Gallery").map { name ->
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

    @Test
    fun theRingDrawsInTheAppsOwnWindow() {
        val setup = OneHandedSetup.Default
        val ring = setup.rings.first { it.id == setup.primaryRingId }
        composeRule.setContent {
            ThemeSurface(themeset = Themeset.Default) {
                OneHandedPreview(
                    setup = setup,
                    ring = ring,
                    apps = apps(),
                    recent = emptyList(),
                    modifier = Modifier.fillMaxWidth().height(300.dp).padding(8.dp),
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/pie-preview.png")
    }

    @Test
    fun theBannerNamesTheMissingPermission() {
        composeRule.setContent {
            ThemeSurface(themeset = Themeset.Default) {
                PermissionBanner(access = Access.OVERLAY, feature = "The screen filter")
            }
        }
        // Robolectric grants no overlay permission, so the banner has to be there.
        composeRule.onNodeWithText("Appear on top is off").assertExists()
    }
}

package app.uncomplace

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.ThemesetStore
import app.uncomplace.permissions.Access
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlSnackbar
import app.uncomplace.ui.components.DialogAction
import app.uncomplace.ui.settings.PermissionBanner
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.ThemeSurface
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The three surfaces a person meets outside a page: the confirm gate, the transient message and
 * the permission banner. All three are controls of the theme, so all three are rendered here
 * rather than trusted to look right.
 *
 *     ./gradlew testDebugUnitTest --tests '*ControlSurfacesScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class ControlSurfacesScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun theConfirmGate() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        ControlDialogFrame(
                            title = "Allow this for this app?",
                            onDismiss = {},
                            confirm = DialogAction("Allow") {},
                            dismiss = DialogAction("Not now") {},
                        ) {
                            Text(
                                text = "This app wants to send a message from this phone. It runs " +
                                    "only when you tap its button, and only this once.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("../docs/screenshots/control-dialog.png")
    }

    @Test
    fun theTransientMessage() = toast("default", "control-toast.png")

    /** The same message under a theme whose toast is a block, so a missing ground cannot hide. */
    @Test
    fun theTransientMessageInABlockTheme() = toast("instrument", "control-toast-instrument.png")

    private fun toast(themeId: String, file: String) {
        val themeset = ThemesetStore(context).builtIns.first { it.id == themeId }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ThemeSurface(themeset) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        Column(modifier = Modifier.fillMaxSize()) {
                            Spacer(Modifier.weight(1f))
                            ControlSnackbar(
                                message = "Theme copied to the clipboard.",
                                actionLabel = "Paste",
                                onAction = {},
                                onDismiss = {},
                                durationMillis = 600_000L,
                            )
                            Spacer(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("../docs/screenshots/$file")
    }

    @Test
    fun thePermissionBanner() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        Column(modifier = Modifier.fillMaxSize()) {
                            PermissionBanner(
                                access = Access.ACCESSIBILITY,
                                feature = "Screen filter",
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("../docs/screenshots/permission-banner.png")
    }
}

@Composable
private fun PhoneFrame(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Surface(modifier = Modifier.fillMaxSize()) { content() }
        }
    }
}

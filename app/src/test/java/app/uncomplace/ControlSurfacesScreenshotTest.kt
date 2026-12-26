package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.ThemesetStore
import app.uncomplace.permissions.Access
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.components.ControlErrorMark
import app.uncomplace.ui.components.ControlSnackbar
import app.uncomplace.ui.components.DialogAction
import app.uncomplace.data.InstalledApp
import app.uncomplace.ui.settings.PermissionBanner
import app.uncomplace.ui.settings.StepAsideDialog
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

    /**
     * A converted dialog, drawn by the code the phone runs: the step-aside picker is one of the
     * dialogs that used to be a Material card, and its frame, rows and buttons are the app's own
     * now.
     */
    @Test
    fun theStepAsideDialog() {
        val apps = listOf("Amazon", "Maps", "Photos", "WhatsApp").mapIndexed { index, label ->
            InstalledApp(
                componentName = ComponentName("app.uncomplace.sample", label),
                label = label,
                icon = squareIcon(0xFF000000.toInt() or (index * 0x2A2A2A)),
                isSystemApp = false,
                artworkCoverage = 1f,
            )
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        StepAsideDialog(
                            apps = apps,
                            selected = listOf("Maps"),
                            onToggle = {},
                            onDismiss = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("../docs/screenshots/control-step-aside.png")
    }

    /** An error is a mark under the field, not a red the palette never had. */
    @Test
    fun theErrorMark() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            Text("A field that is wrong", style = MaterialTheme.typography.bodyLarge)
                            OutlinedTextField(
                                value = "#12ZZ",
                                onValueChange = {},
                                singleLine = true,
                                isError = true,
                                label = { Text("Tint") },
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            )
                            ControlErrorMark(visible = true)
                            Text(
                                text = "Not a colour. Six digits after the #, like #BCB0A0.",
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                            Spacer(Modifier.height(24.dp))
                            Text("A field that is right", style = MaterialTheme.typography.bodyLarge)
                            OutlinedTextField(
                                value = "#BCB0A0",
                                onValueChange = {},
                                singleLine = true,
                                label = { Text("Tint") },
                                modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            )
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("../docs/screenshots/control-error-mark.png")
    }

    /** An app the system gave no icon for: a dithered block with its initial, not a grey square. */
    @Test
    fun theMonogramFallback() {
        val apps = listOf("Amazon" to false, "Maps" to false, "Photos" to true).mapIndexed { index, (label, hasIcon) ->
            InstalledApp(
                componentName = ComponentName("app.uncomplace.sample", label),
                label = label,
                icon = squareIcon(0xFF1F6F54.toInt()),
                isSystemApp = false,
                artworkCoverage = 1f,
                hasIcon = hasIcon,
            )
        }
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    PhoneFrame {
                        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                            Text("Two apps with no icon, one with its own", style = MaterialTheme.typography.bodyLarge)
                            Spacer(Modifier.height(16.dp))
                            androidx.compose.foundation.layout.Row {
                                apps.forEach { app ->
                                    AppTile(
                                        app = app,
                                        onClick = { _ -> },
                                        onLongClick = {},
                                        iconSizeDp = 56,
                                        modifier = Modifier.padding(end = 16.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("../docs/screenshots/control-monogram.png")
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

/** A square icon, which is all a render needs from an app. */
private fun squareIcon(color: Int) =
    Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawRect(0f, 0f, 144f, 144f, Paint().apply { this.color = color })
    }.asImageBitmap()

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

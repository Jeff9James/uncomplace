package app.uncomplace

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.lock.LockSettingsStore
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.settings.LockScreenSettings
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The lock screen's settings page, rendered by the code the phone runs: every control carries the
 * one line that says what it changes, and the chosen accent is ringed on its own swatch.
 *
 *     ./gradlew testDebugUnitTest --tests '*LockSettingsScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LockSettingsScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    @Config(sdk = [34], qualifiers = "w360dp-h1100dp-xhdpi")
    fun theLockPage() {
        LockSettingsStore(context).updateAccentArgb(0xFF9BD9A0.toInt())
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(
                    LocalReducedMotion provides true,
                    // Settings is plain Material 3 wherever it is drawn. Without this the section
                    // renders in the theme's control language, and the frame shows outline boxes
                    // and dividers that the page does not have on the phone.
                    app.uncomplace.ui.components.LocalPlainMaterial provides true,
                ) {
                    Frame {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            // The page opens under the title bar, so the render starts with the
                            // same top inset instead of putting the first banner on the edge.
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 24.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                LockScreenSettings()
                            }
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/lock-settings.png")
    }

    /** The narrow phone: the banner copy has to fit in two lines here too. */
    @Test
    @Config(sdk = [34], qualifiers = "w320dp-h1100dp-xhdpi")
    fun theLockPageAt320() {
        LockSettingsStore(context).updateAccentArgb(0xFF9BD9A0.toInt())
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(
                    LocalReducedMotion provides true,
                    // Settings is plain Material 3 wherever it is drawn. Without this the section
                    // renders in the theme's control language, and the frame shows outline boxes
                    // and dividers that the page does not have on the phone.
                    app.uncomplace.ui.components.LocalPlainMaterial provides true,
                ) {
                    Frame {
                        Surface(modifier = Modifier.fillMaxSize()) {
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .padding(top = 24.dp)
                                    .verticalScroll(rememberScrollState()),
                            ) {
                                LockScreenSettings()
                            }
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/lock-settings-320.png")
    }
}

@Composable
private fun Frame(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            content()
        }
    }
}

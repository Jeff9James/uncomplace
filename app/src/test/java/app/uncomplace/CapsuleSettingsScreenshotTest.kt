package app.uncomplace

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.capsule.CapsuleSettings
import app.uncomplace.data.OneHandedStore
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.flow.FlowScreen
import app.uncomplace.ui.settings.FilterScreen
import app.uncomplace.ui.settings.LockScreenSettings
import app.uncomplace.ui.settings.OneHandedEditorScreen
import app.uncomplace.ui.settings.ThemePickerScreen
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.settings.CapsuleScreen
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
 * The Dynamic Island page, rendered by the code the phone runs.
 *
 * The point of the frame is density and shape: the layout and corners are one row of chips each,
 * side by side with the chosen one filled, and the tuning sits behind one closed row. A page of
 * full-width bars is what this picture is meant to catch.
 *
 *     ./gradlew testDebugUnitTest --tests '*CapsuleSettingsScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class CapsuleSettingsScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun theDynamicIslandPage() {
        val settings = CapsuleSettings(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(
                    LocalReducedMotion provides true,
                    // Settings is plain Material 3 on the phone, so the frame has to be drawn the
                    // same way: without this the pages render in the theme's control language and
                    // the pictures show outline boxes the app does not have.
                    app.uncomplace.ui.components.LocalPlainMaterial provides true,
                ) {
                    CompositionLocalProvider(
                        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
                        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            CapsuleScreen(settings = settings, onBack = {})
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-dynamic-island.png")
    }

    /**
     * A page whose chip row is long: the theme picker, at his phone's width. The chip fix made
     * every chip as wide as its own label, so this frame is where a row that no longer fits has to
     * wrap onto a second line instead of squeezing a label to one letter.
     */
    @Test
    fun theThemePickerWithItsLongChipRow() {
        val store = ThemesetStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(
                    LocalReducedMotion provides true,
                    // Settings is plain Material 3 on the phone, so the frame has to be drawn the
                    // same way: without this the pages render in the theme's control language and
                    // the pictures show outline boxes the app does not have.
                    app.uncomplace.ui.components.LocalPlainMaterial provides true,
                ) {
                    CompositionLocalProvider(
                        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
                        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            ThemePickerScreen(store = store, onBack = {})
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-theme-picker.png")
    }

    /** The one handed editor: the page that had the most stacked rows before the chip fix. */
    @Test
    fun theOneHandedEditor() {
        val store = OneHandedStore(context)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(
                    LocalReducedMotion provides true,
                    // Settings is plain Material 3 on the phone, so the frame has to be drawn the
                    // same way: without this the pages render in the theme's control language and
                    // the pictures show outline boxes the app does not have.
                    app.uncomplace.ui.components.LocalPlainMaterial provides true,
                ) {
                    CompositionLocalProvider(
                        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
                        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            OneHandedEditorScreen(store = store, apps = emptyList(), onBack = {})
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-one-handed-editor.png")
    }

    /** The lock screen page, for the same check. */
    @Test
    fun theLockScreenPage() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(
                    LocalReducedMotion provides true,
                    // Settings is plain Material 3 on the phone, so the frame has to be drawn the
                    // same way: without this the pages render in the theme's control language and
                    // the pictures show outline boxes the app does not have.
                    app.uncomplace.ui.components.LocalPlainMaterial provides true,
                ) {
                    CompositionLocalProvider(
                        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
                        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            LockScreenSettings()
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-lock-screen.png")
    }

    /** The screen filter page: the overlay grant must appear once, and its choices as chips. */
    @Test
    fun theScreenFilterPage() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(
                    LocalReducedMotion provides true,
                    // Settings is plain Material 3 on the phone, so the frame has to be drawn the
                    // same way: without this the pages render in the theme's control language and
                    // the pictures show outline boxes the app does not have.
                    app.uncomplace.ui.components.LocalPlainMaterial provides true,
                ) {
                    CompositionLocalProvider(
                        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
                        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            FilterScreen(onBack = {})
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-screen-filter.png")
    }

    /** The Action Center page, for the same two checks. */
    @Test
    fun theActionCenterPage() {
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(
                    LocalReducedMotion provides true,
                    // Settings is plain Material 3 on the phone, so the frame has to be drawn the
                    // same way: without this the pages render in the theme's control language and
                    // the pictures show outline boxes the app does not have.
                    app.uncomplace.ui.components.LocalPlainMaterial provides true,
                ) {
                    CompositionLocalProvider(
                        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
                        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(MaterialTheme.colorScheme.background),
                        ) {
                            FlowScreen(onBack = {})
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/settings-action-center.png")
    }
}

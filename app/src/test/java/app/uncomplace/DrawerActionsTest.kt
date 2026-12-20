package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.WidgetStore
import app.uncomplace.ui.drawer.DrawerScreen
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The per-app widget sheet opens from a long press on an icon. The home grid has had that since
 * the sheet existed; the drawer is where it is easiest to lose, and it is the only door for an app
 * that is not on the home screen, so it gets a test that presses rather than a claim.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class DrawerActionsTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun aLongPressInTheDrawerHandsTheAppBack() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        var longPressed: InstalledApp? = null

        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    DrawerScreen(
                        apps = listOf(app("Clock")),
                        iconSizeDp = 48,
                        labelLines = 2,
                        onLaunch = { _, _ -> },
                        onLongPressApp = { longPressed = it },
                        blurWallpaper = false,
                    )
                }
            }
        }
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Clock").performTouchInput { longClick() }
        composeRule.waitForIdle()

        assertEquals("Clock", longPressed?.label)
        // A long press opens the sheet; it places nothing on its own.
        assertEquals(0, WidgetStore(context).slots.size)
    }

    private fun app(label: String) = InstalledApp(
        componentName = ComponentName("app.uncomplace.test", label),
        label = label,
        icon = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).asImageBitmap(),
        isSystemApp = false,
    )
}

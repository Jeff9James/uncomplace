package app.uncomplace

import android.app.AppOpsManager
import android.content.Context
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.Themeset
import app.uncomplace.permissions.Access
import app.uncomplace.ui.settings.PermissionBanner
import app.uncomplace.ui.theme.ThemeSurface
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * The banner has to leave when the permission arrives.
 *
 * He granted appear-on-top and the red banner still said it was off, because the page read the
 * permission once when it composed and the grant happens in another app. This grants the appop
 * while the banner is composed, resumes the page, and asserts the banner is gone - which is his
 * report, asserted.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionBannerTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<androidx.activity.ComponentActivity>()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private var granted = false

    private fun grantOverlay() {
        granted = true
    }

    @org.junit.Before
    fun probe() {
        app.uncomplace.permissions.AccessProbe.override = { access, _ ->
            access == Access.OVERLAY && granted
        }
    }

    @org.junit.After
    fun clearProbe() {
        app.uncomplace.permissions.AccessProbe.override = null
    }

    @Test
    fun theBannerGoesWhenThePermissionIsGrantedWhileItIsOnScreen() {
        composeRule.setContent {
            ThemeSurface(themeset = Themeset.Default) {
                PermissionBanner(access = Access.OVERLAY, feature = "The screen filter")
            }
        }
        composeRule.onNodeWithText("Appear on top is off").assertExists()

        grantOverlay()
        // The page comes back to the front, which is the moment the grant is real: the shared
        // state re-reads on resume and once more a beat later.
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        composeRule.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        composeRule.waitForIdle()
        composeRule.mainClock.advanceTimeBy(1_500)
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Appear on top is off").assertDoesNotExist()
    }
}

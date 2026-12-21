package app.uncomplace

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowLooper

/**
 * The app has to open.
 *
 * He installed 0.9.1 over 0.8.1 and it died before drawing anything: the drawer closed and came
 * straight back. Every test in this project drew a screen or called a store directly, and none of
 * them started the app, so nothing in CI could see it. This test starts the application and the
 * real MainActivity with the stores holding data an older version wrote, and fails on any
 * exception. A value from a previous version must never be able to stop the launcher opening.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class AppLaunchTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** A themeset as 0.8.1 wrote it into the user's own library: the fields of that version. */
    private val oldUserTheme = """
        [{
          "schemaVersion": 1,
          "id": "my-theme",
          "name": "My theme",
          "icon": { "shape": "squircle", "legacyInsetDp": 4, "tint": false },
          "palette": { "mode": "static", "background": "#101014", "surface": "#1B1A20",
                       "onSurface": "#EDEBF1", "primary": "#FF9E64", "onPrimary": "#3A1A05" },
          "type": { "roundness": 50, "labelStyle": "normal" },
          "grid": { "columns": 4, "iconSizeDp": 52, "labelLines": 2,
                    "tileCornerRadiusDp": 24, "spacingDp": 2, "rowSpacingDp": 2 },
          "clock": { "style": "large", "showDate": true },
          "widgets": { "cornerRadiusDp": 24, "showStackDots": true },
          "wallpaper": { "blur": true, "scrim": 0.35 }
        }]
    """.trimIndent()

    /** The settings 0.8.1 left behind. */
    private fun seedOldData() {
        context.getSharedPreferences("uncomplace.themes", Context.MODE_PRIVATE).edit()
            .putString("selectedTheme", "my-theme")
            .putString("userThemes", oldUserTheme)
            .apply()

        val settings = context.getSharedPreferences("uncomplace.settings", Context.MODE_PRIVATE)
        settings.edit()
            .putInt("iconSizeDp", 52)
            .putInt("gridColumns", 4)
            .putInt("labelLines", 2)
            .putBoolean("widgetsOnHome", true)
            .putBoolean("wallpaperBlur", true)
            .apply()
    }

    @Test
    fun theAppOpensWithDataWrittenByAnOlderVersion() {
        seedOldData()
        // No try/catch: a crash here is the failure. The test's job is to make start-up failure
        // impossible to ship, so it must not swallow the exception it exists to catch.
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        assertNotNull("MainActivity did not reach a created state", controller.get())
    }

    @Test
    fun theAppOpensOnAFreshInstall() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
        ShadowLooper.idleMainLooper()
        assertNotNull("MainActivity did not reach a created state", controller.get())
    }
}

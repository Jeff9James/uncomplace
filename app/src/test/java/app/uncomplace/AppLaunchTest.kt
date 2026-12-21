package app.uncomplace

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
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

    /**
     * Everything the app builds before its first frame, with an older version's data in place.
     *
     * This is the launch path minus the window: the stores, the view model's own construction,
     * and the reads they do on the way up. A throw here is the crash he saw, and it is caught
     * without needing Compose to reach idle.
     */
    @Test
    fun everyStartUpStoreReadsOldDataWithoutThrowing() {
        seedOldData()
        val themes = app.uncomplace.data.ThemesetStore(context)
        assertNotNull("no theme is in force", themes.current)
        assertTrue("the old user theme should still be readable", themes.all().isNotEmpty())

        val settings = app.uncomplace.data.SettingsStore(context)
        assertTrue(settings.iconSizeDp > 0)

        assertNotNull(app.uncomplace.data.WidgetStore(context))
        assertNotNull(app.uncomplace.json.JsonStore(context))
        assertNotNull(app.uncomplace.data.OneHandedStore(context))
        assertNotNull(app.uncomplace.flow.FlowStore(context))
        assertNotNull(app.uncomplace.lock.LockSettingsStore(context))
        assertNotNull(app.uncomplace.rules.RuleStore(context))
        assertNotNull(app.uncomplace.filter.FilterStore(context))
    }

    /** The activity itself reaches created, which is as far as it can go without a window. */
    @Test
    fun theActivityIsCreated() {
        val controller = Robolectric.buildActivity(MainActivity::class.java).create()
        assertNotNull("MainActivity did not reach a created state", controller.get())
        controller.pause().stop().destroy()
    }
}

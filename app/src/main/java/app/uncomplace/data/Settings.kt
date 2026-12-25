package app.uncomplace.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The launcher's own preferences. Small on purpose: everything here is a number the home
 * screen reads directly, persisted so it survives a restart.
 */
class SettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Icon size in dp, 40 to 72. */
    var iconSizeDp by mutableIntStateOf(prefs.getInt(KEY_ICON_SIZE, DEFAULT_ICON_SIZE))
        private set

    /** 0 means "decide from the window size class". */
    var gridColumns by mutableIntStateOf(prefs.getInt(KEY_COLUMNS, COLUMNS_AUTO))
        private set

    /** 1 or 2. Two is the default: a launcher that abbreviates names looks unfinished. */
    var labelLines by mutableIntStateOf(prefs.getInt(KEY_LABEL_LINES, DEFAULT_LABEL_LINES))
        private set

    /** Package names pinned to the front of the home screen's app list. */
    var pinnedApps by mutableStateOf(prefs.getStringSet(KEY_PINNED, emptySet()) ?: emptySet())
        private set

    /** Widgets on the home screen. Off hides them until a long press brings them back. */
    var widgetsOnHome by mutableStateOf(prefs.getBoolean(KEY_WIDGETS_ON_HOME, true))
        private set

    /**
     * Whether the long-press hint has done its job. The gesture has no other signifier on the home
     * screen, so the hint stays until the gesture is used once and then never comes back.
     */
    var widgetHintSeen by mutableStateOf(prefs.getBoolean(KEY_WIDGET_HINT_SEEN, false))
        private set

    /** When on, the wallpaper behind the home screen is blurred. On by default. */
    var wallpaperBlur by mutableStateOf(prefs.getBoolean(KEY_WALLPAPER_BLUR, true))
        private set

    /**
     * A picture the person supplies as the theme's artwork, drawn behind the home screen's grid.
     * Empty means none. It is their own image, held as a URI this app has read access to, so no
     * store, no download and no payment is involved anywhere.
     */
    var artworkUri by mutableStateOf(prefs.getString(KEY_ARTWORK_URI, null))
        private set

    /**
     * The answer to the accessibility disclosure: 0 never asked, 1 agreed, 2 said not now. Play
     * requires the ask before the service is used, and requires that a refusal is remembered and
     * respected rather than asked again on every launch.
     */
    var accessibilityConsent by mutableIntStateOf(
        prefs.getInt(KEY_ACCESSIBILITY_CONSENT, CONSENT_UNASKED),
    )
        private set

    fun updateAccessibilityConsent(value: Int) {
        accessibilityConsent = value
        prefs.edit().putInt(KEY_ACCESSIBILITY_CONSENT, value).apply()
    }

    fun updateIconSizeDp(value: Int) {
        iconSizeDp = value.coerceIn(MIN_ICON_SIZE, MAX_ICON_SIZE)
        prefs.edit().putInt(KEY_ICON_SIZE, iconSizeDp).apply()
    }

    fun updateGridColumns(value: Int) {
        gridColumns = if (value == COLUMNS_AUTO) COLUMNS_AUTO else value.coerceIn(3, 6)
        prefs.edit().putInt(KEY_COLUMNS, gridColumns).apply()
    }

    fun togglePinned(packageName: String) {
        val next = pinnedApps.toMutableSet()
        if (!next.add(packageName)) next.remove(packageName)
        pinnedApps = next
        prefs.edit().putStringSet(KEY_PINNED, next).apply()
    }

    fun updateWidgetsOnHome(value: Boolean) {
        widgetsOnHome = value
        prefs.edit().putBoolean(KEY_WIDGETS_ON_HOME, value).apply()
    }

    fun updateWidgetHintSeen(value: Boolean) {
        widgetHintSeen = value
        prefs.edit().putBoolean(KEY_WIDGET_HINT_SEEN, value).apply()
    }

    fun updateWallpaperBlur(value: Boolean) {
        wallpaperBlur = value
        prefs.edit().putBoolean(KEY_WALLPAPER_BLUR, value).apply()
    }

    fun updateArtwork(uri: String?) {
        artworkUri = uri
        prefs.edit().putString(KEY_ARTWORK_URI, uri).apply()
    }

    fun updateLabelLines(value: Int) {
        labelLines = value.coerceIn(1, 2)
        prefs.edit().putInt(KEY_LABEL_LINES, labelLines).apply()
    }

    companion object {
        const val CONSENT_UNASKED = 0
        const val CONSENT_ACCEPTED = 1
        const val CONSENT_DECLINED = 2
        const val COLUMNS_AUTO = 0
        const val MIN_ICON_SIZE = 40
        const val MAX_ICON_SIZE = 72
        const val DEFAULT_ICON_SIZE = 52
        const val DEFAULT_LABEL_LINES = 2

        private const val PREFS = "uncomplace.settings"
        private const val KEY_ACCESSIBILITY_CONSENT = "accessibilityConsent"
        private const val KEY_ICON_SIZE = "iconSizeDp"
        private const val KEY_COLUMNS = "gridColumns"
        private const val KEY_LABEL_LINES = "labelLines"
        private const val KEY_ARTWORK_URI = "artworkUri"
        private const val KEY_WALLPAPER_BLUR = "wallpaperBlur"
        private const val KEY_WIDGETS_ON_HOME = "widgetsOnHome"
        private const val KEY_WIDGET_HINT_SEEN = "widgetHintSeen"
        private const val KEY_PINNED = "pinnedApps"
    }
}

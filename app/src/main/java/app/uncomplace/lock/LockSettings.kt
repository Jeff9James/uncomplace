package app.uncomplace.lock

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** The pages the lock panel can show. The order the user puts them in is the order they appear. */
enum class LockPage {
    WIDGETS,
    NOTIFICATIONS,
    CONTROLS,
    NOTES,
    CALENDAR,
    STATUS,
}

/** Where the panel's accent colour comes from. */
enum class AccentSource(val label: String) {
    FIXED("Picked"),
    WALLPAPER("From the wallpaper"),
    PHOTO("From a photo"),
}

/** The edge tab's shape. */
enum class LockTabShape(val label: String) {
    BAR("Bar"),
    ROUNDED("Rounded"),
    PILL("Pill"),
}

/** The parts of a notification that can be hidden before the phone is unlocked, one by one. */
enum class HiddenPart {
    SENDER,
    TEXT,
    AVATAR,
    MEDIA,
}

/** Where the tab that opens the panel sits. */
enum class TabEdge {
    RIGHT,
    LEFT,
    BOTTOM,
}

/**
 * The lock panel's own preferences.
 *
 * Everything here is a choice the user made, so it is persisted and read back by the service, the
 * panel and the settings page alike. Nothing here is a value the app invented: a default that the
 * user has not touched is written down as the default it is, and the settings page shows the
 * stored value rather than a made-up one.
 */
class LockSettingsStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Whether the tab is drawn over the lock screen at all. */
    var tabEnabled by mutableStateOf(prefs.getBoolean(KEY_TAB_ENABLED, true))
        private set

    /** Which edge the tab sits on. */
    var tabEdge by mutableStateOf(readEnum(KEY_TAB_EDGE, TabEdge.RIGHT))
        private set

    /** How far the tab stands out from its edge, in dp. */
    var tabThicknessDp by mutableIntStateOf(prefs.getInt(KEY_TAB_THICKNESS, DEFAULT_TAB_THICKNESS))
        private set

    /** How long the tab is along its edge, in dp. */
    var tabLengthDp by mutableIntStateOf(prefs.getInt(KEY_TAB_LENGTH, DEFAULT_TAB_LENGTH))
        private set

    /** The panel's accent, as ARGB. Zero means "the launcher's own accent", not "black". */
    var accentArgb by mutableIntStateOf(prefs.getInt(KEY_ACCENT, 0))
        private set

    /** Where the accent comes from: a colour picked here, or the wallpaper. */
    var accentSource by mutableStateOf(
        runCatching { AccentSource.valueOf(prefs.getString(KEY_ACCENT_SOURCE, "FIXED").orEmpty()) }
            .getOrDefault(AccentSource.FIXED),
    )
        private set

    /** The shape of the edge tab: a plain bar, a rounded bar, or a pill. */
    var tabShape by mutableStateOf(
        runCatching { LockTabShape.valueOf(prefs.getString(KEY_TAB_SHAPE, "ROUNDED").orEmpty()) }
            .getOrDefault(LockTabShape.ROUNDED),
    )
        private set

    fun updateAccentSource(value: AccentSource, colour: Int? = null) {
        accentSource = value
        if (colour != null) accentArgb = colour
        prefs.edit()
            .putString(KEY_ACCENT_SOURCE, value.name)
            .putInt(KEY_ACCENT, accentArgb)
            .apply()
    }

    fun updateTabShape(value: LockTabShape) {
        tabShape = value
        prefs.edit().putString(KEY_TAB_SHAPE, value.name).apply()
    }

    /** The pages, in the user's order. At least one is always on. */
    var pages by mutableStateOf(readPages())
        private set

    /**
     * On the lock screen, a calendar row shows the time and the event's title, or the time alone.
     * Sillby offers both because a title on a locked screen can be the one thing someone does not
     * want read over their shoulder.
     */
    var calendarTimeOnly by mutableStateOf(prefs.getBoolean(KEY_CALENDAR_TIME_ONLY, false))
        private set

    /** Group the notifications page by who wrote, rather than by which app carried it. */
    var groupByPerson by mutableStateOf(prefs.getBoolean(KEY_GROUP_BY_PERSON, false))
        private set

    /** How long notification history is kept, in days. Sillby's range is 1 to 30. */
    var retentionDays by mutableIntStateOf(
        prefs.getInt(KEY_RETENTION, DEFAULT_RETENTION).coerceIn(MIN_RETENTION, MAX_RETENTION),
    )
        private set

    /** Apps whose notifications the panel never shows. */
    var excludedApps by mutableStateOf(readStringSet(KEY_EXCLUDED))
        private set

    /** What is hidden, per package, before the phone is unlocked. */
    var hiddenParts by mutableStateOf(readRules())
        private set

    /** Notifications kept at the top of the panel. */
    var pinnedKeys by mutableStateOf(readStringSet(KEY_PINNED))
        private set

    /** Notifications that survive "clear all". */
    var keptKeys by mutableStateOf(readStringSet(KEY_KEPT))
        private set

    fun updateTabEnabled(value: Boolean) {
        tabEnabled = value
        prefs.edit().putBoolean(KEY_TAB_ENABLED, value).apply()
    }

    fun updateTabEdge(value: TabEdge) {
        tabEdge = value
        prefs.edit().putString(KEY_TAB_EDGE, value.name).apply()
    }

    fun updateTabThicknessDp(value: Int) {
        tabThicknessDp = value.coerceIn(MIN_TAB_THICKNESS, MAX_TAB_THICKNESS)
        prefs.edit().putInt(KEY_TAB_THICKNESS, tabThicknessDp).apply()
    }

    fun updateTabLengthDp(value: Int) {
        tabLengthDp = value.coerceIn(MIN_TAB_LENGTH, MAX_TAB_LENGTH)
        prefs.edit().putInt(KEY_TAB_LENGTH, tabLengthDp).apply()
    }

    fun updateAccentArgb(value: Int) {
        accentArgb = value
        prefs.edit().putInt(KEY_ACCENT, value).apply()
    }

    fun updatePages(value: List<LockPage>) {
        pages = value.ifEmpty { listOf(LockPage.NOTIFICATIONS) }
        prefs.edit().putString(KEY_PAGES, pages.joinToString(",") { it.name }).apply()
    }

    /** Turn one page on or off, keeping the order of the rest. */
    fun togglePage(page: LockPage) {
        val next = if (page in pages) pages - page else pages + page
        // A panel with no pages is a tab that opens nothing, so the last one stays.
        updatePages(next.ifEmpty { listOf(page) })
    }

    /** Move a page one place along, which is the only reordering the page list needs. */
    fun movePage(page: LockPage, towardsEnd: Boolean) {
        val index = pages.indexOf(page)
        if (index < 0) return
        val target = if (towardsEnd) index + 1 else index - 1
        if (target !in pages.indices) return
        val reordered = pages.toMutableList()
        reordered.removeAt(index)
        reordered.add(target, page)
        updatePages(reordered)
    }

    fun updateCalendarTimeOnly(value: Boolean) {
        calendarTimeOnly = value
        prefs.edit().putBoolean(KEY_CALENDAR_TIME_ONLY, value).apply()
    }

    fun updateGroupByPerson(value: Boolean) {
        groupByPerson = value
        prefs.edit().putBoolean(KEY_GROUP_BY_PERSON, value).apply()
    }

    fun updateRetentionDays(value: Int) {
        retentionDays = value.coerceIn(MIN_RETENTION, MAX_RETENTION)
        prefs.edit().putInt(KEY_RETENTION, retentionDays).apply()
    }

    fun toggleExcluded(packageName: String) {
        val next = excludedApps.toMutableSet()
        if (!next.add(packageName)) next.remove(packageName)
        excludedApps = next
        prefs.edit().putStringSet(KEY_EXCLUDED, next).apply()
    }

    /** Hide or show one part of one app's notifications on the lock screen. */
    fun toggleHiddenPart(packageName: String, part: HiddenPart) {
        val current = hiddenParts[packageName].orEmpty()
        val next = if (part in current) current - part else current + part
        val rules = hiddenParts.toMutableMap()
        if (next.isEmpty()) rules.remove(packageName) else rules[packageName] = next
        hiddenParts = rules
        writeRules(rules)
    }

    fun isHidden(packageName: String, part: HiddenPart): Boolean =
        hiddenParts[packageName]?.contains(part) == true

    fun togglePinned(key: String) {
        val next = pinnedKeys.toMutableSet()
        if (!next.add(key)) next.remove(key)
        pinnedKeys = next
        prefs.edit().putStringSet(KEY_PINNED, next).apply()
    }

    fun toggleKept(key: String) {
        val next = keptKeys.toMutableSet()
        if (!next.add(key)) next.remove(key)
        keptKeys = next
        prefs.edit().putStringSet(KEY_KEPT, next).apply()
    }

    private fun readPages(): List<LockPage> {
        val raw = prefs.getString(KEY_PAGES, null) ?: return DEFAULT_PAGES
        val pages = raw.split(',')
            .mapNotNull { name -> LockPage.entries.firstOrNull { it.name == name.trim() } }
        return pages.ifEmpty { DEFAULT_PAGES }
    }

    private fun readStringSet(key: String): Set<String> =
        prefs.getStringSet(key, emptySet()) ?: emptySet()

    private fun readRules(): Map<String, Set<HiddenPart>> {
        val raw = prefs.getString(KEY_HIDDEN, null) ?: return emptyMap()
        return runCatching {
            val root = JSONObject(raw)
            root.keys().asSequence().associateWith { packageName ->
                val array = root.optJSONArray(packageName) ?: JSONArray()
                (0 until array.length()).mapNotNull { index ->
                    val name = array.optString(index)
                    HiddenPart.entries.firstOrNull { it.name == name }
                }.toSet()
            }.filterValues { it.isNotEmpty() }
        }.getOrDefault(emptyMap())
    }

    private fun writeRules(rules: Map<String, Set<HiddenPart>>) {
        val root = JSONObject()
        rules.forEach { (packageName, parts) ->
            root.put(packageName, JSONArray(parts.map { it.name }))
        }
        prefs.edit().putString(KEY_HIDDEN, root.toString()).apply()
    }

    private inline fun <reified T : Enum<T>> readEnum(key: String, fallback: T): T {
        val raw = prefs.getString(key, null) ?: return fallback
        return enumValues<T>().firstOrNull { it.name == raw } ?: fallback
    }

    companion object {
        const val MIN_RETENTION = 1
        const val MAX_RETENTION = 30
        const val DEFAULT_RETENTION = 7
        const val MIN_TAB_THICKNESS = 24
        const val MAX_TAB_THICKNESS = 72
        const val DEFAULT_TAB_THICKNESS = 40
        const val MIN_TAB_LENGTH = 48
        const val MAX_TAB_LENGTH = 240
        const val DEFAULT_TAB_LENGTH = 96

        private val DEFAULT_PAGES = listOf(
            LockPage.NOTIFICATIONS,
            LockPage.WIDGETS,
            LockPage.CONTROLS,
        )

        private const val PREFS = "uncomplace.settings"
        private const val KEY_TAB_ENABLED = "lockTabEnabled"
        private const val KEY_TAB_EDGE = "lockTabEdge"
        private const val KEY_TAB_THICKNESS = "lockTabThickness"
        private const val KEY_TAB_LENGTH = "lockTabLength"
        private const val KEY_ACCENT_SOURCE = "lockAccentSource"
    private const val KEY_TAB_SHAPE = "lockTabShape"
    private const val KEY_ACCENT = "lockAccent"
        private const val KEY_PAGES = "lockPages"
        private const val KEY_GROUP_BY_PERSON = "lockGroupByPerson"
        private const val KEY_CALENDAR_TIME_ONLY = "lockCalendarTimeOnly"
        private const val KEY_RETENTION = "lockRetentionDays"
        private const val KEY_EXCLUDED = "lockExcludedApps"
        private const val KEY_HIDDEN = "lockHiddenParts"
        private const val KEY_PINNED = "lockPinned"
        private const val KEY_KEPT = "lockKept"
    }
}

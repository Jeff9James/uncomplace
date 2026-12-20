package app.uncomplace.data

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * Every themeset the launcher knows: the ones built into the app, and the ones that were pasted in.
 *
 * A themeset is raw JSON in and raw JSON out. There is no editor here and no CLI: a model writes
 * JSON, it is pasted in, it is validated by being read with defaults, and it applies immediately.
 * The same object comes back out of [export] so it can be handed to a model again.
 */
class ThemesetStore(private val context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var builtIns by mutableStateOf(loadBuiltIns())
        private set

    var userThemes by mutableStateOf(loadUserThemes())
        private set

    var selectedId by mutableStateOf(prefs.getString(KEY_SELECTED, "default") ?: "default")
        private set

    /** The themeset in force. Falls back to the built-in default rather than to nothing. */
    val current: Themeset
        get() = (builtIns + userThemes).firstOrNull { it.id == selectedId }
            ?: builtIns.firstOrNull { it.id == "default" }
            ?: Themeset.Default

    fun all(): List<Themeset> = builtIns + userThemes

    /**
     * Applies a themeset, and writes its grid into the launcher's own settings so the rows on the
     * settings page and the grid on the home screen say the same thing. The rows still win after
     * that: a theme is a starting point the user can then adjust.
     */
    fun select(id: String) {
        selectedId = id
        prefs.edit().putString(KEY_SELECTED, id).apply()
        val theme = current
        val settings = SettingsStore(context)
        settings.updateGridColumns(theme.grid.columns)
        settings.updateIconSizeDp(theme.grid.iconSizeDp)
        settings.updateLabelLines(theme.grid.labelLines)
        settings.updateWallpaperBlur(theme.wallpaper.blur)
    }

    /**
     * Reads a pasted themeset and keeps it. Returns the themeset, or the reason it could not be
     * read. A themeset whose JSON is broken is refused; a themeset that is merely incomplete is
     * accepted, because every field has a default.
     */
    fun import(json: String): Result<Themeset> = runCatching {
        val parsed = JSONObject(json)
        if (parsed.optString("id").isBlank()) {
            error("a themeset needs an id")
        }
        val themeset = Themeset.fromJson(parsed)
        if (themeset.id in builtIns.map { it.id }) {
            error("\"${themeset.id}\" is a built-in theme; give yours another id")
        }
        userThemes = userThemes.filterNot { it.id == themeset.id } + themeset
        writeUserThemes()
        select(themeset.id)
        themeset
    }

    fun delete(id: String): Boolean {
        if (builtIns.any { it.id == id }) return false
        val remaining = userThemes.filterNot { it.id == id }
        if (remaining.size == userThemes.size) return false
        userThemes = remaining
        writeUserThemes()
        if (selectedId == id) select("default")
        return true
    }

    /** The current themeset as JSON, exactly the shape [import] reads. */
    fun export(): String = current.toJson().toString(2)

    /** The schema, in words, for a model that is asked to write one. */
    fun schema(): String = Themeset.SCHEMA_DOC

    private fun loadBuiltIns(): List<Themeset> = runCatching {
        context.assets.list(THEMES_DIR)
            .orEmpty()
            .filter { it.endsWith(".json") }
            .mapNotNull { fileName ->
                runCatching {
                    val text = context.assets.open("$THEMES_DIR/$fileName")
                        .use { it.readBytes().toString(Charsets.UTF_8) }
                    Themeset.fromJson(text, Themeset.Default.copy(id = fileName))
                }.getOrNull()
            }
            .sortedBy { it.id }
    }.getOrDefault(listOf(Themeset.Default))

    private fun loadUserThemes(): List<Themeset> = runCatching {
        val raw = prefs.getString(KEY_USER_THEMES, null) ?: return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { Themeset.fromJson(it) }
        }
    }.getOrDefault(emptyList())

    private fun writeUserThemes() {
        val array = JSONArray()
        userThemes.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_USER_THEMES, array.toString()).apply()
    }

    private companion object {
        const val PREFS = "uncomplace.themes"
        const val KEY_SELECTED = "selectedTheme"
        const val KEY_USER_THEMES = "userThemes"
        const val THEMES_DIR = "themes"
    }
}

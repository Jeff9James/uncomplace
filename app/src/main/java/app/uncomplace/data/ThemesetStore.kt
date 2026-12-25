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
 * JSON, it is pasted in, [preview] reads it and says what it found, [commit] applies it, and
 * [undo] puts back the theme and the grid that were in force before. The same object comes back
 * out of [export] so it can be handed to a model again.
 */
class ThemesetStore(private val context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var builtIns by mutableStateOf(loadBuiltIns())
        private set

    var userThemes by mutableStateOf(loadUserThemes())
        private set

    var selectedId by mutableStateOf(prefs.getString(KEY_SELECTED, DEFAULT_THEME_ID) ?: DEFAULT_THEME_ID)
        private set

    init {
        // The instrument look is the app's look now, so a phone still sitting on the old default
        // moves to it once. A theme he picked himself is left alone.
        val migrated = prefs.getBoolean(KEY_INSTRUMENT_MIGRATED, false)
        if (!migrated) {
            if (prefs.getString(KEY_SELECTED, null) == "default") {
                prefs.edit().putString(KEY_SELECTED, DEFAULT_THEME_ID).apply()
                selectedId = DEFAULT_THEME_ID
            }
            prefs.edit().putBoolean(KEY_INSTRUMENT_MIGRATED, true).apply()
        }
    }

    /** True when [undo] would change something. */
    var canUndo by mutableStateOf(false)
        private set

    /** What [undo] takes back: the theme, the grid, and the theme the change created or removed. */
    private var undoPoint: UndoPoint? = null

    /** The themeset in force. Falls back to the built-in default rather than to nothing. */
    val current: Themeset
        get() = (builtIns + userThemes).firstOrNull { it.id == canonicalId(selectedId) }
            ?: builtIns.firstOrNull()
            ?: Themeset.Default

    /**
     * The id a stored selection means now.
     *
     * A phone that picked liquid glass before it was renamed holds `liquidGlass`, and a selection
     * that no longer resolves used to fall through to Default without saying anything: the theme
     * looked selected and the launcher drew the default one. The old ids are read as what they are.
     */
    private fun canonicalId(id: String): String = when (id) {
        Themeset.ID_LEGACY_GLASS, Themeset.ID_LEGACY_LIQUID_GLASS -> Themeset.ID_LIQUID_GLASS
        else -> id
    }

    fun all(): List<Themeset> = builtIns + userThemes

    /** The ids that ship with the app: a paste cannot create one, and cannot delete one. */
    fun builtInIds(): Set<String> = builtIns.map { it.id }.toSet()

    /**
     * Applies a themeset, and writes its grid into the launcher's own settings so the rows on the
     * settings page and the grid on the home screen say the same thing. The rows still win after
     * that: a theme is a starting point the user can then adjust.
     */
    fun select(id: String) {
        val wanted = canonicalId(id)
        if (wanted == selectedId) return
        val point = snapshot()
        applySelection(wanted)
        undoPoint = point
        canUndo = true
    }

    /**
     * Reads a pasted block without changing anything: what it would do, and what reading it found.
     * A refused block comes back with [ThemePaste.block] null and the reason in its report.
     */
    fun preview(text: String): ThemePaste = ThemeBlocks.read(text, builtInIds())

    /**
     * Does what [preview] read, and returns the theme it applied. A block with errors is refused
     * here too, so a caller that skips the preview cannot apply one by mistake.
     */
    fun commit(paste: ThemePaste): Result<Themeset> {
        val block = paste.block
        if (block == null || !paste.report.ok) {
            val reason = paste.report.errorLines().firstOrNull() ?: "the block was not read"
            return Result.failure(IllegalArgumentException(reason))
        }
        return when (block) {
            is ThemeBlock.Upsert -> {
                val known = userThemes.any { it.id == block.themeset.id }
                val point = snapshot().copy(createdId = if (known) null else block.themeset.id)
                userThemes = userThemes.filterNot { it.id == block.themeset.id } + block.themeset
                writeUserThemes()
                applySelection(block.themeset.id)
                undoPoint = point
                canUndo = true
                Result.success(block.themeset)
            }
            is ThemeBlock.Delete -> {
                val gone = userThemes.firstOrNull { it.id == block.id }
                    ?: return Result.failure(
                        IllegalArgumentException("\"${block.id}\" is not a theme in this app"),
                    )
                val point = snapshot().copy(deleted = gone)
                userThemes = userThemes.filterNot { it.id == block.id }
                writeUserThemes()
                if (selectedId == block.id) applySelection(DEFAULT_THEME_ID)
                undoPoint = point
                canUndo = true
                Result.success(gone)
            }
        }
    }

    /** Reads a pasted themeset and keeps it. The short form of [preview] then [commit]. */
    fun import(json: String): Result<Themeset> = commit(preview(json))

    /**
     * Puts back the theme, the grid and the library exactly as they were before the last change.
     * Returns false when there is nothing to take back.
     */
    fun undo(): Boolean {
        val point = undoPoint ?: return false
        undoPoint = null
        canUndo = false
        point.createdId?.let { created ->
            userThemes = userThemes.filterNot { it.id == created }
            writeUserThemes()
        }
        point.deleted?.let { restored ->
            userThemes = userThemes.filterNot { it.id == restored.id } + restored
            writeUserThemes()
        }
        selectedId = point.selectedId
        prefs.edit().putString(KEY_SELECTED, point.selectedId).apply()
        val settings = SettingsStore(context)
        settings.updateGridColumns(point.gridColumns)
        settings.updateIconSizeDp(point.iconSizeDp)
        settings.updateLabelLines(point.labelLines)
        settings.updateWallpaperBlur(point.wallpaperBlur)
        return true
    }

    fun delete(id: String): Boolean {
        if (builtIns.any { it.id == id }) return false
        val gone = userThemes.firstOrNull { it.id == id } ?: return false
        val point = snapshot().copy(deleted = gone)
        userThemes = userThemes.filterNot { it.id == id }
        writeUserThemes()
        if (selectedId == id) applySelection(DEFAULT_THEME_ID)
        undoPoint = point
        canUndo = true
        return true
    }

    /** One installed themeset as JSON, exactly the shape [import] reads. Null when there is none. */
    fun export(id: String): String? = all().firstOrNull { it.id == id }?.toJson()?.toString(2)

    /** The current themeset as JSON, exactly the shape [import] reads. */
    fun export(): String = current.toJson().toString(2)

    /** The schema, in words, for a model that is asked to write one. */
    fun schema(): String = ThemeBlocks.schema()

    private fun snapshot(): UndoPoint {
        val settings = SettingsStore(context)
        return UndoPoint(
            selectedId = selectedId,
            gridColumns = settings.gridColumns,
            iconSizeDp = settings.iconSizeDp,
            labelLines = settings.labelLines,
            wallpaperBlur = settings.wallpaperBlur,
        )
    }

    private fun applySelection(id: String) {
        selectedId = id
        prefs.edit().putString(KEY_SELECTED, id).apply()
        val theme = current
        val settings = SettingsStore(context)
        settings.updateGridColumns(theme.grid.columns)
        settings.updateIconSizeDp(theme.grid.iconSizeDp)
        settings.updateLabelLines(theme.grid.labelLines)
        settings.updateWallpaperBlur(theme.wallpaper.blur)
    }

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

    /** The state a change can be taken back to. */
    private data class UndoPoint(
        val selectedId: String,
        val gridColumns: Int,
        val iconSizeDp: Int,
        val labelLines: Int,
        val wallpaperBlur: Boolean,
        val createdId: String? = null,
        val deleted: Themeset? = null,
    )

    private companion object {
        const val PREFS = "uncomplace.themes"
        const val KEY_SELECTED = "selectedTheme"
        const val KEY_USER_THEMES = "userThemes"
        const val KEY_INSTRUMENT_MIGRATED = "instrumentMigrated"

        /** The look the app ships with: the instrument panel on black. */
        const val DEFAULT_THEME_ID = "instrument"
        const val THEMES_DIR = "themes"
    }
}

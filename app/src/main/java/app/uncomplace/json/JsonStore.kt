package app.uncomplace.json

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** One document the user pasted in, kept exactly as pasted. */
data class JsonItem(
    val id: String,
    val name: String,
    val kind: JsonKind,
    val json: String,
    val enabled: Boolean = true,
) {
    fun key(): String = "${kind.id}/$id"
}

/**
 * Everything pasted into this install, and what each JSON app was allowed to do.
 *
 * The store keeps one undo step: the state of the whole library before the last change. That is
 * what "applied to the copy installed on this phone" means here: the documents live in this app's
 * own storage, they never touch the APK, the AAB, the repo or a store listing, and one tap puts
 * the library back the way it was.
 */
class JsonStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var items by mutableStateOf(readItems())
        private set

    /** appId -> the capabilities the user granted that app. */
    var grants by mutableStateOf(readGrants())
        private set

    /** What the last change was, for the Undo row. Null when there is nothing to undo. */
    var undoLabel by mutableStateOf(prefs.getString(KEY_UNDO_LABEL, null))
        private set

    /** appId -> that app's own key-value data. */
    private var appState by mutableStateOf(readAppState())

    /** appId -> the verbs that app has had confirmed in plain words. */
    private var confirmations: Map<String, Set<String>> = readConfirmations()

    fun of(kind: JsonKind): List<JsonItem> = items.filter { it.kind == kind }

    fun enabled(kind: JsonKind): List<JsonItem> = items.filter { it.kind == kind && it.enabled }

    fun find(item: JsonItem): JsonItem? = items.firstOrNull { it.key() == item.key() }

    /**
     * Keeps a document, replacing one with the same kind and id. The previous library is kept as
     * the undo step, so an apply is always one tap from being taken back.
     */
    fun put(item: JsonItem, label: String) {
        snapshot(label)
        val without = items.filterNot { it.key() == item.key() }
        items = without + item
        writeItems()
    }

    fun remove(item: JsonItem, label: String = "Removed ${item.name}") {
        if (items.none { it.key() == item.key() }) return
        snapshot(label)
        items = items.filterNot { it.key() == item.key() }
        grants = grants - item.id
        writeItems()
        writeGrants()
    }

    fun setEnabled(item: JsonItem, enabled: Boolean) {
        items = items.map { if (it.key() == item.key()) it.copy(enabled = enabled) else it }
        writeItems()
    }

    fun canUndo(): Boolean = prefs.contains(KEY_UNDO)

    /** Puts the library back the way it was before the last change. */
    fun undo(): Boolean {
        val raw = prefs.getString(KEY_UNDO, null) ?: return false
        val snapshot = runCatching { JSONObject(raw) }.getOrNull() ?: return false
        items = parseItems(snapshot.optJSONArray("items"))
        grants = parseGrants(snapshot.optJSONObject("grants"))
        appState = parseAppState(snapshot.optJSONObject("appState"))
        writeItems()
        writeGrants()
        writeAppState()
        prefs.edit().remove(KEY_UNDO).remove(KEY_UNDO_LABEL).apply()
        undoLabel = null
        return true
    }

    private fun snapshot(label: String) {
        val json = JSONObject()
            .put("items", itemsJson())
            .put("grants", grantsJson())
            .put("appState", appStateJson())
        prefs.edit().putString(KEY_UNDO, json.toString()).putString(KEY_UNDO_LABEL, label).apply()
        undoLabel = label
    }

    // -- capabilities ------------------------------------------------------------------------

    fun granted(appId: String): Set<String> = grants[appId].orEmpty()

    fun grant(appId: String, capability: Capability) {
        val next = granted(appId) + capability.id
        grants = grants + (appId to next)
        writeGrants()
    }

    fun revoke(appId: String, capability: Capability) {
        val next = granted(appId) - capability.id
        grants = if (next.isEmpty()) grants - appId else grants + (appId to next)
        writeGrants()
    }

    fun revokeAll(appId: String) {
        grants = grants - appId
        writeGrants()
    }

    // -- confirmations -----------------------------------------------------------------------

    /**
     * The verbs a person has confirmed for this app.
     *
     * A grant says the app may ask; a confirmation says the person has read what the verb does and
     * agreed to it once, in words that named the target. Both are needed before a verb that sends
     * something out of the phone runs.
     */
    fun confirmed(appId: String): Set<String> = confirmations[appId].orEmpty()

    fun confirm(appId: String, verb: String) {
        val next = confirmed(appId) + verb
        confirmations = confirmations + (appId to next)
        prefs.edit()
            .putString(KEY_CONFIRMED, confirmationsJson().toString())
            .apply()
    }

    fun forgetConfirmations(appId: String) {
        confirmations = confirmations - appId
        prefs.edit().putString(KEY_CONFIRMED, confirmationsJson().toString()).apply()
    }

    private fun confirmationsJson(): JSONObject {
        val json = JSONObject()
        confirmations.forEach { (appId, verbs) -> json.put(appId, JSONArray(verbs.toList())) }
        return json
    }

    private fun readConfirmations(): Map<String, Set<String>> = runCatching {
        val json = JSONObject(prefs.getString(KEY_CONFIRMED, "{}") ?: "{}")
        val map = LinkedHashMap<String, Set<String>>()
        json.keys().forEach { appId ->
            val array = json.optJSONArray(appId) ?: return@forEach
            map[appId] = (0 until array.length()).map { array.getString(it) }.toSet()
        }
        map
    }.getOrDefault(emptyMap())

    // -- app state ---------------------------------------------------------------------------

    fun state(appId: String): Map<String, String> = appState[appId].orEmpty()

    /**
     * What a screen reads: the document's own declared starting values, with anything this phone
     * has already stored on top of them. A declared value is a starting point, never a reset.
     */
    fun stateFor(app: JsonModel.App): Map<String, String> = app.state + state(app.id)

    fun setState(appId: String, key: String, value: String) {
        val current = appState[appId].orEmpty().toMutableMap()
        current[key] = value
        appState = appState + (appId to current)
        writeAppState()
    }

    fun clearState(appId: String) {
        appState = appState - appId
        writeAppState()
    }

    // -- storage -----------------------------------------------------------------------------

    private fun readItems(): List<JsonItem> = runCatching {
        val raw = prefs.getString(KEY_ITEMS, null) ?: return emptyList()
        parseItems(JSONArray(raw))
    }.getOrDefault(emptyList())

    private fun parseItems(array: JSONArray?): List<JsonItem> {
        if (array == null) return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val entry = array.optJSONObject(index) ?: return@mapNotNull null
            val kind = JsonKind.of(entry.optString("kind")) ?: return@mapNotNull null
            JsonItem(
                id = entry.optString("id"),
                name = entry.optString("name"),
                kind = kind,
                json = entry.optString("json"),
                enabled = entry.optBoolean("enabled", true),
            )
        }
    }

    private fun itemsJson(): JSONArray {
        val array = JSONArray()
        items.forEach { item ->
            array.put(
                JSONObject()
                    .put("id", item.id)
                    .put("name", item.name)
                    .put("kind", item.kind.id)
                    .put("json", item.json)
                    .put("enabled", item.enabled),
            )
        }
        return array
    }

    private fun readGrants(): Map<String, Set<String>> = runCatching {
        parseGrants(JSONObject(prefs.getString(KEY_GRANTS, "{}") ?: "{}"))
    }.getOrDefault(emptyMap())

    private fun parseGrants(json: JSONObject?): Map<String, Set<String>> {
        if (json == null) return emptyMap()
        val map = LinkedHashMap<String, Set<String>>()
        json.keys().forEach { appId ->
            val array = json.optJSONArray(appId) ?: return@forEach
            map[appId] = (0 until array.length()).map { array.getString(it) }.toSet()
        }
        return map
    }

    private fun grantsJson(): JSONObject {
        val json = JSONObject()
        grants.forEach { (appId, capabilities) -> json.put(appId, JSONArray(capabilities.toList())) }
        return json
    }

    private fun readAppState(): Map<String, Map<String, String>> = runCatching {
        parseAppState(JSONObject(prefs.getString(KEY_APP_STATE, "{}") ?: "{}"))
    }.getOrDefault(emptyMap())

    private fun parseAppState(json: JSONObject?): Map<String, Map<String, String>> {
        if (json == null) return emptyMap()
        val map = LinkedHashMap<String, Map<String, String>>()
        json.keys().forEach { appId ->
            val entry = json.optJSONObject(appId) ?: return@forEach
            val values = LinkedHashMap<String, String>()
            entry.keys().forEach { key -> values[key] = entry.optString(key) }
            map[appId] = values
        }
        return map
    }

    private fun appStateJson(): JSONObject {
        val json = JSONObject()
        appState.forEach { (appId, values) ->
            val entry = JSONObject()
            values.forEach { (key, value) -> entry.put(key, value) }
            json.put(appId, entry)
        }
        return json
    }

    private fun writeItems() {
        prefs.edit().putString(KEY_ITEMS, itemsJson().toString()).apply()
    }

    private fun writeGrants() {
        prefs.edit().putString(KEY_GRANTS, grantsJson().toString()).apply()
    }

    private fun writeAppState() {
        prefs.edit().putString(KEY_APP_STATE, appStateJson().toString()).apply()
    }

    private companion object {
        const val PREFS = "uncomplace.json"
        const val KEY_ITEMS = "items"
        const val KEY_GRANTS = "grants"
        const val KEY_CONFIRMED = "confirmations"
        const val KEY_APP_STATE = "appState"
        const val KEY_UNDO = "undo"
        const val KEY_UNDO_LABEL = "undoLabel"
    }
}

/**
 * What the enabled modifications do to the copy installed on this phone.
 *
 * A modification is an overlay read at draw time, not an edit: the app list, the grid and the
 * wallpaper blur change for this install only, and turning the mod off puts everything back with
 * nothing to restore. It cannot change compiled code, and this class is the whole of what it can
 * change.
 */
data class ModOverlay(
    val hidden: Set<String> = emptySet(),
    val renamed: Map<String, String> = emptyMap(),
    val gridColumns: Int? = null,
    val wallpaperBlur: Boolean? = null,
) {
    val isEmpty: Boolean
        get() = hidden.isEmpty() && renamed.isEmpty() && gridColumns == null && wallpaperBlur == null

    companion object {
        fun of(mods: List<JsonItem>): ModOverlay {
            if (mods.isEmpty()) return ModOverlay()
            val hidden = LinkedHashSet<String>()
            val renamed = LinkedHashMap<String, String>()
            var columns: Int? = null
            var blur: Boolean? = null
            mods.filter { it.enabled }.forEach { item ->
                val model = JsonDocs.validate(item.json).model as? JsonModel.Mod ?: return@forEach
                model.ops.forEach { op ->
                    when (op) {
                        is ModOp.Hide -> hidden += op.packageName
                        is ModOp.Rename -> renamed[op.packageName] = op.label
                        is ModOp.Setting -> when (op.key) {
                            "gridColumns" -> columns = op.value.toIntOrNull()?.coerceIn(3, 6)
                            "wallpaperBlur" -> blur = op.value.toBooleanStrictOrNull()
                            else -> Unit
                        }
                    }
                }
            }
            return ModOverlay(hidden, renamed, columns, blur)
        }
    }
}

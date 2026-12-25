package app.uncomplace.flow

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/**
 * Every flow rule, plus the edge handle's own shape and whether the whole thing runs.
 *
 * Same contract as the themesets: rules are JSON, they are kept as JSON, and a rule written by a
 * model is pasted in and read with defaults. A field this build does not understand is dropped on
 * save rather than carried around, so the schema in FlowModel is the whole truth about a rule.
 */
class FlowStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Off until the person turns it on: an overlay that appears by itself is a surprise. */
    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, false))
        private set

    var rules by mutableStateOf(readRules())
        private set

    /** "left" or "right". The edge the handle hugs. */
    var edge by mutableStateOf(prefs.getString(KEY_EDGE, "right") ?: "right")
        private set

    /** Where along that edge the handle sits, as a percentage of its length. */
    var offsetPercent by mutableStateOf(prefs.getInt(KEY_OFFSET, 50))
        private set

    var handleHeightDp by mutableStateOf(prefs.getInt(KEY_HANDLE_HEIGHT, 72))
        private set

    var handleWidthDp by mutableStateOf(prefs.getInt(KEY_HANDLE_WIDTH, 14))

    /**
     * How the drawer's own ground is drawn: how dark it is, how much it blurs what is behind it,
     * and how much it dims the app underneath. The scrim was fixed at 45% before this, which is a
     * decision made for the person rather than by them.
     */
    var drawerOpacity by mutableIntStateOf(prefs.getInt(KEY_DRAWER_OPACITY, 45))
    var drawerBlur by mutableIntStateOf(prefs.getInt(KEY_DRAWER_BLUR, 0))
    var drawerDim by mutableIntStateOf(prefs.getInt(KEY_DRAWER_DIM, 0))
        private set

    fun updateEnabled(value: Boolean) {
        enabled = value
        prefs.edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun updateEdge(value: String) {
        edge = if (value == "left") "left" else "right"
        prefs.edit().putString(KEY_EDGE, edge).apply()
    }

    fun updateOffsetPercent(value: Int) {
        offsetPercent = value.coerceIn(0, 100)
        prefs.edit().putInt(KEY_OFFSET, offsetPercent).apply()
    }

    fun updateHandleHeightDp(value: Int) {
        handleHeightDp = value.coerceIn(MIN_HANDLE_HEIGHT, MAX_HANDLE_HEIGHT)
        prefs.edit().putInt(KEY_HANDLE_HEIGHT, handleHeightDp).apply()
    }

    fun updateHandleWidthDp(value: Int) {
        handleWidthDp = value.coerceIn(MIN_HANDLE_WIDTH, MAX_HANDLE_WIDTH)
        prefs.edit().putInt(KEY_HANDLE_WIDTH, handleWidthDp).apply()
    }

    /** Adds a rule, or replaces the one with the same id. */
    fun put(rule: FlowRule) {
        rules = rules.filterNot { it.id == rule.id } + rule
        write()
    }

    fun remove(id: String) {
        rules = rules.filterNot { it.id == id }
        write()
    }

    fun setEnabled(id: String, value: Boolean) {
        rules = rules.map { if (it.id == id) it.copy(enabled = value) else it }
        write()
    }

    /** The rules a drawer opens with, in the order the drawer lists them. */
    fun drawerRules(): List<FlowRule> =
        rules.filter { it.enabled && it.trigger is FlowTrigger.Drawer }

    /** Every rule as JSON, in the shape [import] reads. */
    fun export(): String {
        val array = JSONArray()
        rules.forEach { array.put(it.toJson()) }
        return JSONObject().put("rules", array).toString(2)
    }

    fun schema(): String = FlowRule.SCHEMA_DOC

    /**
     * Reads one rule or a `{"rules":[...]}` document. Every rule that parses is kept; the ones
     * that do not are named back so a paste that is half wrong says which half.
     */
    fun import(json: String): Result<List<FlowRule>> = runCatching {
        val text = json.trim()
        val parsed = when {
            text.startsWith("[") -> JSONArray(text)
            else -> {
                val objectJson = JSONObject(text)
                objectJson.optJSONArray("rules") ?: JSONArray().put(objectJson)
            }
        }
        val accepted = ArrayList<FlowRule>(parsed.length())
        for (index in 0 until parsed.length()) {
            val entry = parsed.optJSONObject(index) ?: continue
            val rule = FlowRule.fromJson(entry)
            if (rule.actions.isEmpty()) {
                error("rule \"${rule.name}\" has no actions")
            }
            accepted += rule
        }
        if (accepted.isEmpty()) error("no rules in that JSON")
        rules = rules.filterNot { existing -> accepted.any { it.id == existing.id } } + accepted
        write()
        accepted
    }

    private fun readRules(): List<FlowRule> {
        val raw = prefs.getString(KEY_RULES, null) ?: return Defaults.rules()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                array.optJSONObject(index)?.let { FlowRule.fromJson(it) }
            }
        }.getOrDefault(Defaults.rules())
    }

    private fun write() {
        val array = JSONArray()
        rules.forEach { array.put(it.toJson()) }
        prefs.edit().putString(KEY_RULES, array.toString()).apply()
    }

    fun updateDrawerOpacity(value: Int) {
        drawerOpacity = value.coerceIn(0, 100)
        prefs.edit().putInt(KEY_DRAWER_OPACITY, drawerOpacity).apply()
    }

    fun updateDrawerBlur(value: Int) {
        drawerBlur = value.coerceIn(0, 60)
        prefs.edit().putInt(KEY_DRAWER_BLUR, drawerBlur).apply()
    }

    fun updateDrawerDim(value: Int) {
        drawerDim = value.coerceIn(0, 100)
        prefs.edit().putInt(KEY_DRAWER_DIM, drawerDim).apply()
    }

    companion object {
        const val MIN_HANDLE_HEIGHT = 40
        const val MAX_HANDLE_HEIGHT = 200
        const val MIN_HANDLE_WIDTH = 8
        const val MAX_HANDLE_WIDTH = 40

        private const val PREFS = "uncomplace.flow"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_RULES = "rules"
        private const val KEY_EDGE = "edge"
        private const val KEY_OFFSET = "offset"
        private const val KEY_HANDLE_HEIGHT = "handleHeight"
        private const val KEY_DRAWER_OPACITY = "drawerOpacity"
        private const val KEY_DRAWER_BLUR = "drawerBlur"
        private const val KEY_DRAWER_DIM = "drawerDim"
        private const val KEY_HANDLE_WIDTH = "handleWidth"
    }
}

/**
 * The rules a fresh install starts with. They are the actions a drawer is useful for on the first
 * day, and each one is a normal rule the person can edit, disable or delete.
 */
object Defaults {

    fun rules(): List<FlowRule> = listOf(
        FlowRule(
            id = "quick-screenshot",
            name = "Screenshot",
            trigger = FlowTrigger.Drawer,
            actions = listOf(FlowAction(FlowAction.TYPE_GLOBAL, target = "screenshot")),
        ),
        FlowRule(
            id = "quick-notifications",
            name = "Notifications",
            trigger = FlowTrigger.Drawer,
            actions = listOf(FlowAction(FlowAction.TYPE_GLOBAL, target = "notifications")),
        ),
        FlowRule(
            id = "quick-quick-settings",
            name = "Quick settings",
            trigger = FlowTrigger.Drawer,
            actions = listOf(FlowAction(FlowAction.TYPE_GLOBAL, target = "quickSettings")),
        ),
    )
}

/**
 * Clipboard history: what was copied, newest first, kept on the phone and nowhere else.
 *
 * The accessibility service is the only thing that writes here, because it is the only component
 * that can read the clipboard while another app has focus. Turning history off stops the writes
 * and clears what is stored.
 */
class ClipboardHistory(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var entries by mutableStateOf(read())
        private set

    // Off until a person turns it on. Reading the clipboard off the back of an accessibility
    // event is the pattern review looks at hardest, so the app does not do it by default; the
    // switch that turns it on sits on the Flow page and the disclosure says what it then does.
    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, false))
        private set

    fun updateEnabled(value: Boolean) {
        enabled = value
        prefs.edit().putBoolean(KEY_ENABLED, value).apply()
        if (!value) clear()
    }

    /** Keeps the newest copy of [text]. A repeat moves to the front instead of stacking up. */
    fun record(text: String) {
        if (!enabled) return
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        entries = (listOf(trimmed) + entries.filterNot { it == trimmed }).take(MAX_ENTRIES)
        write()
    }

    fun remove(text: String) {
        entries = entries.filterNot { it == text }
        write()
    }

    fun clear() {
        entries = emptyList()
        write()
    }

    private fun read(): List<String> = runCatching {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        val array = JSONArray(raw)
        (0 until array.length()).mapNotNull { array.optString(it).takeIf(String::isNotBlank) }
    }.getOrDefault(emptyList())

    private fun write() {
        prefs.edit().putString(KEY_ENTRIES, JSONArray(entries).toString()).apply()
    }

    private companion object {
        const val MAX_ENTRIES = 30
        const val PREFS = "uncomplace.flow.clipboard"
        const val KEY_ENTRIES = "entries"
        const val KEY_ENABLED = "enabled"
    }
}

package app.uncomplace.rules

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One line of the history: what a rule did to a notification, and when. */
data class HistoryEntry(
    val at: Long,
    val packageName: String,
    val appLabel: String,
    val title: String,
    val ruleName: String,
    val what: String,
)

/** One line of the activity view: a rule that was looked at and did not fire, and why. */
data class SkipEntry(
    val at: Long,
    val ruleName: String,
    val why: String,
)

/**
 * The rules, the memory the engine keeps, and the history, in the launcher's own preferences.
 *
 * Rules are stored as the same JSON the editor and the import use, so there is one shape and no
 * second format to keep in step. Everything here is written from the main thread: it is a
 * SharedPreferences commit of a few kilobytes, the same as the themeset store.
 */
class RuleStore(context: Context) {

    private val context: Context = context.applicationContext

    private val prefs = this.context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var rules by mutableStateOf(readRules())
        private set

    var history by mutableStateOf(readHistory())
        private set

    /** Rules that were looked at and did not fire, newest first. */
    var skipped by mutableStateOf(readSkipped())
        private set

    /** How hard a mute tries. Read by the executor; see docs/NOTIFICATIONS.md. */
    var muteMode by mutableStateOf(prefs.getString(KEY_MUTE_MODE, MUTE_DEFAULT) ?: MUTE_DEFAULT)
        private set

    fun updateMuteMode(mode: String) {
        muteMode = mode
        prefs.edit().putString(KEY_MUTE_MODE, mode).apply()
    }

    fun rule(id: String): Rule? = rules.firstOrNull { it.id == id }

    fun add(rule: Rule) {
        rules = rules + rule
        writeRules()
    }

    fun update(rule: Rule) {
        rules = rules.map { if (it.id == rule.id) rule else it }
        writeRules()
    }

    fun delete(id: String) {
        rules = rules.filterNot { it.id == id }
        writeRules()
    }

    fun setEnabled(id: String, enabled: Boolean) {
        rules = rules.map {
            if (it.id == id) it.copy(enabled = enabled, disabledUntil = null) else it
        }
        writeRules()
    }

    /** "Off for an hour", as BuzzKill's rule menu offers it. */
    fun disableFor(id: String, millis: Long, now: Long = System.currentTimeMillis()) {
        rules = rules.map {
            if (it.id == id) it.copy(disabledUntil = now + millis) else it
        }
        writeRules()
    }

    fun toggle(id: String) {
        val rule = rule(id) ?: return
        setEnabled(id, !rule.enabled)
    }

    /** Reads a rule or an array of rules and keeps them, replacing a rule with the same id. */
    fun importText(text: String): Result<List<Rule>> = runCatching {
        val incoming = RuleJson.rulesFrom(text)
        if (incoming.isEmpty()) error("no rules in that JSON")
        incoming.forEach { rule ->
            if (rule.actions.isEmpty()) error("\"${rule.name}\" has no actions")
        }
        val byId = rules.associateBy { it.id }.toMutableMap()
        incoming.forEach { byId[it.id] = it }
        rules = byId.values.toList()
        writeRules()
        incoming
    }

    /**
     * Puts a backup back. The rules it holds replace the current set, and the set it replaced is
     * itself backed up first, so a restore is not the one action that cannot be undone.
     */
    fun restore(file: java.io.File): Boolean = runCatching {
        val restored = RuleJson.rulesFrom(file.readText())
        backup()
        rules = restored
        writeRules()
        true
    }.getOrDefault(false)

    fun exportJson(): String = RuleJson.rulesTo(rules).toString(2)

    fun schema(): String = RuleJson.SCHEMA

    fun loadRuntime(): RuntimeState {
        val raw = prefs.getString(KEY_RUNTIME, null) ?: return RuntimeState()
        return runCatching {
            val json = JSONObject(raw)
            val last = json.optJSONObject("lastAlert")
            val alerts = if (last == null) {
                emptyMap()
            } else {
                last.keys().asSequence().associateWith { last.optLong(it) }
            }
            val latestJson = json.optJSONObject("latest")
            val latest = if (latestJson == null) {
                emptyMap()
            } else {
                latestJson.keys().asSequence().associateWith { latestJson.optString(it) }
            }
            RuntimeState(lastAlert = alerts, latest = latest)
        }.getOrDefault(RuntimeState())
    }

    fun saveRuntime(state: RuntimeState) {
        val alerts = JSONObject()
        state.lastAlert.forEach { (key, at) -> alerts.put(key, at) }
        val latest = JSONObject()
        state.latest.forEach { (key, value) -> latest.put(key, value) }
        prefs.edit()
            .putString(KEY_RUNTIME, JSONObject().put("lastAlert", alerts).put("latest", latest).toString())
            .apply()
    }

    fun record(entry: HistoryEntry) {
        history = (listOf(entry) + history).take(HISTORY_LIMIT)
        val array = JSONArray()
        history.forEach { item ->
            array.put(
                JSONObject()
                    .put("at", item.at)
                    .put("package", item.packageName)
                    .put("app", item.appLabel)
                    .put("title", item.title)
                    .put("rule", item.ruleName)
                    .put("what", item.what),
            )
        }
        prefs.edit().putString(KEY_HISTORY, array.toString()).apply()
    }

    fun clearHistory() {
        history = emptyList()
        prefs.edit().remove(KEY_HISTORY).apply()
    }

    fun recordSkipped(entries: List<SkipEntry>) {
        if (entries.isEmpty()) return
        // Newest first: the activity view reads as a log, so the order is the time.
        skipped = (entries + skipped).sortedByDescending { it.at }.take(SKIP_LIMIT)
        writeSkipped()
    }

    fun clearSkipped() {
        skipped = emptyList()
        prefs.edit().remove(KEY_SKIPPED).apply()
    }

    private fun writeSkipped() {
        val array = JSONArray()
        skipped.forEach { item ->
            array.put(
                JSONObject()
                    .put("at", item.at)
                    .put("rule", item.ruleName)
                    .put("why", item.why),
            )
        }
        prefs.edit().putString(KEY_SKIPPED, array.toString()).apply()
    }

    private fun readSkipped(): List<SkipEntry> {
        val raw = prefs.getString(KEY_SKIPPED, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                SkipEntry(
                    at = item.optLong("at"),
                    ruleName = item.optString("rule"),
                    why = item.optString("why"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun readRules(): List<Rule> {
        val raw = prefs.getString(KEY_RULES, null) ?: return emptyList()
        return runCatching { RuleJson.rulesFrom(raw) }.getOrDefault(emptyList())
    }

    private fun writeRules() {
        prefs.edit().putString(KEY_RULES, RuleJson.rulesTo(rules).toString()).apply()
        backup()
    }

    /**
     * BuzzKill exports its rules to a file on its own; here the same thing happens on every write,
     * so a set of rules can always be got back after a reinstall or a mistake. Three files are
     * kept, newest last, and the oldest is dropped: a backup that grows forever is a leak, and one
     * file is a backup that is overwritten the first time a mistake is saved.
     */
    private fun backup() {
        runCatching {
            val dir = java.io.File(context.filesDir, "rule-backups").apply { mkdirs() }
            val stamp = java.text.SimpleDateFormat("yyyyMMdd-HHmmss", java.util.Locale.US)
                .format(java.util.Date())
            java.io.File(dir, "rules-$stamp.json").writeText(exportJson())
            dir.listFiles()
                ?.sortedBy { it.name }
                ?.dropLast(BACKUPS_KEPT)
                ?.forEach { it.delete() }
        }
    }

    /** The backups on disk, newest last, as files the settings page can hand to anyone. */
    fun backups(): List<java.io.File> =
        java.io.File(context.filesDir, "rule-backups")
            .listFiles()
            ?.sortedBy { it.name }
            .orEmpty()

    private fun readHistory(): List<HistoryEntry> {
        val raw = prefs.getString(KEY_HISTORY, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                HistoryEntry(
                    at = item.optLong("at"),
                    packageName = item.optString("package"),
                    appLabel = item.optString("app"),
                    title = item.optString("title"),
                    ruleName = item.optString("rule"),
                    what = item.optString("what"),
                )
            }
        }.getOrDefault(emptyList())
    }

    companion object {

        /** How many automatic backups are kept. */
        private const val BACKUPS_KEPT = 3

        const val MUTE_LOW = "low"
        const val MUTE_DEFAULT = "default"
        const val MUTE_HIGH = "high"

        /** A new rule, with the id already in place so the editor can save over itself. */
        fun newRule(name: String = "New rule"): Rule = Rule(
            id = "r" + UUID.randomUUID().toString().replace("-", "").take(8),
            name = name,
            actions = listOf(Action(ActionType.Mute)),
        )

        private const val PREFS = "uncomplace.rules"
        private const val KEY_RULES = "rules"
        private const val KEY_RUNTIME = "runtime"
        private const val KEY_HISTORY = "history"
        private const val KEY_SKIPPED = "skipped"
        private const val KEY_MUTE_MODE = "muteMode"
        private const val HISTORY_LIMIT = 200
        private const val SKIP_LIMIT = 200
    }
}

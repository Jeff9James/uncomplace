package app.uncomplace.rules

import org.json.JSONArray
import org.json.JSONObject

/**
 * A rule as JSON, in and out.
 *
 * Rules are JSON first: the editor writes the same object the import reads, and a model can write
 * one by hand. Every field is optional except an id, so a partial rule is accepted and takes its
 * defaults. Unknown fields are ignored rather than refused, which keeps an older build from
 * throwing away a newer rule's actions.
 */
object RuleJson {

    fun rulesFrom(text: String): List<Rule> {
        val trimmed = text.trim()
        if (trimmed.startsWith("[")) return rulesFrom(JSONArray(trimmed))
        return listOf(ruleFrom(JSONObject(trimmed)))
    }

    fun rulesFrom(array: JSONArray): List<Rule> =
        (0 until array.length()).mapNotNull { index ->
            array.optJSONObject(index)?.let { ruleFrom(it) }
        }

    fun rulesTo(rules: List<Rule>): JSONArray {
        val array = JSONArray()
        rules.forEach { array.put(ruleTo(it)) }
        return array
    }

    fun ruleFrom(json: JSONObject): Rule = Rule(
        id = json.optString("id").ifBlank { "rule" },
        name = json.optString("name").ifBlank { json.optString("id", "Rule") },
        enabled = json.optBoolean("enabled", true),
        folder = json.optString("folder", ""),
        priority = json.optInt("priority", 0),
        conditions = json.optJSONObject("conditions")?.let { conditionsFrom(it) } ?: Conditions(),
        actions = json.optJSONArray("actions")?.let { actions ->
            (0 until actions.length()).mapNotNull { index ->
                actions.optJSONObject(index)?.let { actionFrom(it) }
            }
        }.orEmpty(),
        disabledUntil = if (json.has("disabledUntil")) json.optLong("disabledUntil") else null,
        expiresAt = if (json.has("expiresAt")) json.optLong("expiresAt") else null,
    )

    fun ruleTo(rule: Rule): JSONObject = JSONObject()
        .put("id", rule.id)
        .put("name", rule.name)
        .put("enabled", rule.enabled)
        .put("folder", rule.folder)
        .put("priority", rule.priority)
        .put("conditions", conditionsTo(rule.conditions))
        .put("actions", JSONArray().apply { rule.actions.forEach { put(actionTo(it)) } })
        .apply { rule.disabledUntil?.let { put("disabledUntil", it) } }
        .apply { rule.expiresAt?.let { put("expiresAt", it) } }

    fun filterFrom(json: JSONObject): Filter? {
        val children = json.optJSONArray("children")
        if (children != null) {
            val list = (0 until children.length()).mapNotNull { index ->
                children.optJSONObject(index)?.let { filterFrom(it) }
            }
            if (list.isEmpty()) return null
            return Filter.Words(MatchOp.of(json.optString("op")), list)
        }
        val phrase = json.optString("phrase", "")
        if (phrase.isBlank()) return null
        return Filter.Text(phrase, json.optBoolean("caseSensitive", false))
    }

    fun filterTo(filter: Filter): JSONObject = when (filter) {
        is Filter.Text -> JSONObject()
            .put("phrase", filter.text)
            .put("caseSensitive", filter.caseSensitive)

        is Filter.Words -> JSONObject()
            .put("op", filter.op.json)
            .put("children", JSONArray().apply { filter.children.forEach { put(filterTo(it)) } })
    }

    fun conditionsFrom(json: JSONObject): Conditions = Conditions(
        packages = json.optJSONArray("packages").toStringList(),
        excludePackages = json.optJSONArray("excludePackages").toStringList(),
        filter = json.optJSONObject("filter")?.let { filterFrom(it) },
        fields = Field.setOf(json.optString("fields", "")),
        contacts = json.optJSONArray("contacts").toStringList(),
        schedule = json.optString("schedule", "").takeIf { it.isNotBlank() }?.let { TimeWindow.parse(it) },
        days = json.optJSONArray("days")?.let { array ->
            (0 until array.length()).mapNotNull { array.optInt(it, 0).takeIf { day -> day in 1..7 } }.toSet()
        }.orEmpty(),
        screenOn = json.optBooleanOrNull("screenOn"),
        dnd = json.optBooleanOrNull("dnd"),
        ringer = RingerMode.of(json.optString("ringer", "")),
        charging = json.optBooleanOrNull("charging"),
        batteryBelow = if (json.has("batteryBelow")) json.optInt("batteryBelow") else null,
        headphones = json.optBooleanOrNull("headphones"),
        wifi = json.optString("wifi", "").takeIf { it.isNotBlank() },
        wifiConnected = json.optBooleanOrNull("wifiConnected"),
        bluetooth = json.optString("bluetooth", "").takeIf { it.isNotBlank() },
        bluetoothConnected = json.optBooleanOrNull("bluetoothConnected"),
        place = json.optJSONObject("place")?.let { place ->
            Place(
                name = place.optString("name", ""),
                latitude = place.optDouble("latitude", 0.0),
                longitude = place.optDouble("longitude", 0.0),
                radiusMetres = place.optInt("radiusMetres", 150),
            )
        },
        mediaPlaying = json.optBooleanOrNull("mediaPlaying"),
        orientation = Orientation.of(json.optString("orientation", "")),
        category = json.optString("category", "").takeIf { it.isNotBlank() },
        ongoing = json.optBooleanOrNull("ongoing"),
        clearable = json.optBooleanOrNull("clearable"),
        groupSummary = json.optBooleanOrNull("groupSummary"),
        hasReply = json.optBooleanOrNull("hasReply"),
        onlyOnUpdate = json.optBooleanOrNull("onlyOnUpdate"),
        urgent = json.optBooleanOrNull("urgent"),
        timerBelowMs = json.optLongOrNull("timerBelowMs"),
        timerAboveMs = json.optLongOrNull("timerAboveMs"),
    )

    fun conditionsTo(conditions: Conditions): JSONObject = JSONObject().apply {
        if (conditions.packages.isNotEmpty()) put("packages", JSONArray(conditions.packages))
        if (conditions.excludePackages.isNotEmpty()) {
            put("excludePackages", JSONArray(conditions.excludePackages))
        }
        conditions.filter?.let { put("filter", filterTo(it)) }
        put("fields", conditions.fields.joinToString(",") { it.json })
        if (conditions.contacts.isNotEmpty()) put("contacts", JSONArray(conditions.contacts))
        conditions.schedule?.let { put("schedule", it.describe().replace(" to ", "-")) }
        if (conditions.days.isNotEmpty()) put("days", JSONArray(conditions.days.sorted()))
        conditions.screenOn?.let { put("screenOn", it) }
        conditions.dnd?.let { put("dnd", it) }
        conditions.ringer?.let { put("ringer", it.json) }
        conditions.charging?.let { put("charging", it) }
        conditions.batteryBelow?.let { put("batteryBelow", it) }
        conditions.headphones?.let { put("headphones", it) }
        conditions.wifi?.let { put("wifi", it) }
        conditions.wifiConnected?.let { put("wifiConnected", it) }
        conditions.bluetooth?.let { put("bluetooth", it) }
        conditions.bluetoothConnected?.let { put("bluetoothConnected", it) }
        conditions.place?.let { place ->
            put(
                "place",
                JSONObject().apply {
                    put("name", place.name)
                    put("latitude", place.latitude)
                    put("longitude", place.longitude)
                    put("radiusMetres", place.radiusMetres)
                },
            )
        }
        conditions.mediaPlaying?.let { put("mediaPlaying", it) }
        conditions.orientation?.let { put("orientation", it.json) }
        conditions.category?.let { put("category", it) }
        conditions.ongoing?.let { put("ongoing", it) }
        conditions.clearable?.let { put("clearable", it) }
        conditions.groupSummary?.let { put("groupSummary", it) }
        conditions.hasReply?.let { put("hasReply", it) }
        conditions.onlyOnUpdate?.let { put("onlyOnUpdate", it) }
        conditions.urgent?.let { put("urgent", it) }
        conditions.timerBelowMs?.let { put("timerBelowMs", it) }
        conditions.timerAboveMs?.let { put("timerAboveMs", it) }
    }

    fun actionFrom(json: JSONObject): Action? {
        val type = ActionType.of(json.optString("type")) ?: return null
        return Action(
            type = type,
            seconds = json.optInt("seconds", 0),
            repeatSeconds = json.optInt("repeatSeconds", 0),
            dismissToo = json.optBoolean("dismissToo", false),
            sameDescription = json.optBoolean("sameDescription", false),
            window = json.optString("window", "").takeIf { it.isNotBlank() }?.let { TimeWindow.parse(it) },
            everyMinutes = json.optInt("everyMinutes", 0),
            text = json.optString("text", ""),
            buttonIndex = json.optInt("buttonIndex", 0),
            sound = json.optBoolean("sound", true),
            vibrate = json.optBoolean("vibrate", true),
            pattern = json.optJSONArray("pattern")?.let { array ->
                (0 until array.length()).map { array.optLong(it) }
            }.orEmpty(),
            ringer = RingerMode.of(json.optString("ringer", "")),
            dnd = json.optBooleanOrNull("dnd"),
            ruleId = json.optString("ruleId", ""),
            keepAcrossReboot = json.optBoolean("keepAcrossReboot", true),
        )
    }

    fun actionTo(action: Action): JSONObject = JSONObject().put("type", action.type.json).apply {
        if (action.seconds != 0) put("seconds", action.seconds)
        if (action.repeatSeconds != 0) put("repeatSeconds", action.repeatSeconds)
        if (action.dismissToo) put("dismissToo", true)
        if (action.sameDescription) put("sameDescription", true)
        action.window?.let { put("window", it.describe().replace(" to ", "-")) }
        if (action.everyMinutes > 0) put("everyMinutes", action.everyMinutes)
        if (action.text.isNotEmpty()) put("text", action.text)
        if (action.buttonIndex != 0) put("buttonIndex", action.buttonIndex)
        if (!action.sound) put("sound", false)
        if (!action.vibrate) put("vibrate", false)
        if (action.pattern.isNotEmpty()) put("pattern", JSONArray(action.pattern))
        action.ringer?.let { put("ringer", it.json) }
        action.dnd?.let { put("dnd", it) }
        if (action.ruleId.isNotEmpty()) put("ruleId", action.ruleId)
        if (!action.keepAcrossReboot) put("keepAcrossReboot", false)
    }

    /** What a rule can say, in words, for the editor's schema sheet. */
    val SCHEMA: String = """
        {
          "id": "quiet-hours",
          "name": "Quiet hours",
          "enabled": true,
          "folder": "",
          "priority": 0,
          "conditions": {
            "packages": ["com.whatsapp"],
            "excludePackages": [],
            "fields": "title,text",
            "filter": {
              "op": "allOf",
              "children": [
                { "phrase": "urgent" },
                { "op": "noneOf", "children": [ { "phrase": "promo" } ] }
              ]
            },
            "contacts": ["Mum"],
            "schedule": "22:00-06:00",
            "days": [1, 2, 3, 4, 5],
            "screenOn": false,
            "dnd": false,
            "ringer": "silent",
            "charging": true,
            "batteryBelow": 20,
            "headphones": true,
            "mediaPlaying": false,
            "orientation": "landscape",
            "category": "msg",
            "ongoing": false,
            "clearable": true,
            "groupSummary": false,
            "hasReply": true,
            "onlyOnUpdate": false,
            "urgent": false,
            "timerBelowMs": 0,
            "timerAboveMs": 0
          },
          "actions": [
            { "type": "cooldown", "seconds": 600, "dismissToo": true },
            { "type": "batch", "window": "09:00-17:00", "everyMinutes": 30 },
            { "type": "reply", "text": "Driving, will reply soon", "seconds": 30 },
            { "type": "setRinger", "ringer": "silent", "dnd": true }
          ]
        }

        ops: allOf, anyOf, notAllOf, noneOf
        fields: title, text, subtext, app, people
        types: mute, cooldown, alarm, pocketCheck, remindMe, speak, unsilence, batch,
               snoozeButton, customAlert, flashlight, secret, sticky, summarize, shareButton,
               dismiss, undoDismiss, openNotification, pressButton, reply, copyCode,
               restoreAfterReboot, setRinger, triggerTasker, triggerMacroDroid, keepLatest,
               toggleRule, rejectCall
        ringer: sound, vibrate, silent
        days: 1 Monday to 7 Sunday. A schedule that ends before it starts runs past midnight.
        wifi, bluetooth: part of the connected network's or device's name. wifiConnected,
        bluetoothConnected: true or false for being on Wi-Fi or having a device connected.
        place: name, latitude, longitude, radiusMetres. A state that could not be read never matches.
    """.trimIndent()

    private fun JSONArray?.toStringList(): List<String> {
        if (this == null) return emptyList()
        return (0 until length()).mapNotNull { optString(it, "").takeIf { text -> text.isNotBlank() } }
    }

    private fun JSONObject.optBooleanOrNull(name: String): Boolean? =
        if (has(name)) optBoolean(name) else null

    private fun JSONObject.optLongOrNull(name: String): Long? =
        if (has(name) && !isNull(name)) optLong(name) else null
}

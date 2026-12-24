package app.uncomplace.flow

import org.json.JSONArray
import org.json.JSONObject

/**
 * A rule: one trigger, the conditions that must hold, and the actions that run in order.
 *
 * The whole rule is JSON in and JSON out, for the same reason a themeset is: a model can write
 * one, it is pasted in, it is read with defaults so a partial rule still means something, and the
 * same object comes back out to be handed to a model again. Nothing here touches Android, so the
 * matcher and the planner can be tested on the JVM.
 */
data class FlowRule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val trigger: FlowTrigger = FlowTrigger.Drawer,
    val conditions: List<FlowCondition> = emptyList(),
    val actions: List<FlowAction> = emptyList(),
    val vars: Map<String, String> = emptyMap(),
) {

    /** What the rule list says under the name: trigger, then how many actions follow it. */
    fun summary(): String {
        val count = actions.size
        val actionsText = if (count == 1) "1 action" else "$count actions"
        return "${trigger.label()} · $actionsText"
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id)
        .put("name", name)
        .put("enabled", enabled)
        .put("trigger", trigger.toJson())
        .put("conditions", JSONArray().also { array -> conditions.forEach { array.put(it.toJson()) } })
        .put("actions", JSONArray().also { array -> actions.forEach { array.put(it.toJson()) } })
        .put("vars", JSONObject(vars as Map<*, *>))

    companion object {

        fun fromJson(json: JSONObject): FlowRule {
            val actions = json.optJSONArray("actions").orEmpty().mapNotNull { entry ->
                FlowAction.fromJson(entry)
            }
            val conditions = json.optJSONArray("conditions").orEmpty().mapNotNull { entry ->
                FlowCondition.fromJson(entry)
            }
            return FlowRule(
                id = json.optString("id").ifBlank { "rule" },
                name = json.optString("name").ifBlank { "Untitled" },
                enabled = json.optBoolean("enabled", true),
                trigger = FlowTrigger.fromJson(json.optJSONObject("trigger")),
                conditions = conditions,
                actions = actions,
                vars = json.optJSONObject("vars").orEmpty().toStringMap(),
            )
        }

        /** The shape, in words, for a model that is asked to write a rule. */
        val SCHEMA_DOC: String = """
            A rule is one JSON object. Every field except id, name and actions may be left out.

            {
              "id": "shot",
              "name": "Screenshot",
              "enabled": true,
              "trigger": { "type": "drawer" },
              "conditions": [],
              "vars": { "who": "jeff" },
              "actions": [ { "type": "global", "name": "screenshot" } ]
            }

            TRIGGERS
              {"type":"drawer"}                         the edge handle opened the drawer
              {"type":"stroke","points":[[x,y],...]}    a drawn stroke, points in 0..1 of the pad
              {"type":"app","package":"com.foo"}        an app came to the front
              {"type":"screen","state":"off"}           state: on, off, unlock
              {"type":"boot"}                           the device finished booting

            CONDITIONS (all of them must hold)
              {"type":"app","package":"com.foo","negate":false}
              {"type":"var","name":"who","value":"jeff","negate":false}
              {"type":"time","from":"09:00","to":"17:00"}

            ACTIONS (run in order; a failing action stops the run unless "continue" is true)
              {"type":"launch","package":"com.foo"}
              {"type":"url","url":"https://example.com"}
              {"type":"global","name":"back|home|recents|notifications|quickSettings|powerDialog|lockScreen|screenshot"}
              {"type":"scroll","direction":"forward|backward"}
              {"type":"rotate","mode":"auto|portrait|landscape"}
              {"type":"appInfo","package":"com.foo"}
              {"type":"uninstall","package":"com.foo"}
              {"type":"copy","text":"any text, ${'$'}{vars} allowed"}
              {"type":"shell","command":"any shell command","requires":"shizuku"}
              {"type":"wait","ms":250}
              {"type":"set","name":"who","value":"jeff"}
              {"type":"flow","id":"another-rule-id"}

            Any string field may contain ${'$'}{var} and ${'$'}{foreground} placeholders.
        """.trimIndent()
    }
}

/** What starts a rule. */
sealed interface FlowTrigger {

    fun label(): String
    fun toJson(): JSONObject

    data object Drawer : FlowTrigger {
        override fun label() = "Edge handle"
        override fun toJson() = JSONObject().put("type", "drawer")
    }

    data class Stroke(val points: List<FlowPoint>) : FlowTrigger {
        override fun label() = "Drawn gesture"
        override fun toJson() = JSONObject()
            .put("type", "stroke")
            .put("points", JSONArray().also { array ->
                points.forEach { array.put(JSONArray().put(it.x.toDouble()).put(it.y.toDouble())) }
            })
    }

    /**
     * A press and hold on the drawer's pad. BuzzKill's gesture set has it and Flow Actions offers
     * it as a gesture type; it is a duration, so a rule can say "held for half a second" and a
     * shorter press does not fire it.
     */
    data class Hold(val millis: Int) : FlowTrigger {
        override fun label() = "Held for ${millis}ms"
        override fun toJson() = JSONObject().put("type", "hold").put("millis", millis)
    }

    /** A straight swipe on the pad, in one of the four directions. */
    data class Swipe(val direction: String) : FlowTrigger {
        override fun label() = "Swipe $direction"
        override fun toJson() = JSONObject().put("type", "swipe").put("direction", direction)
    }

    data class App(val packageName: String) : FlowTrigger {
        override fun label() = "When $packageName opens"
        override fun toJson() = JSONObject().put("type", "app").put("package", packageName)
    }

    data class Screen(val state: String) : FlowTrigger {
        override fun label() = "Screen ${state}"
        override fun toJson() = JSONObject().put("type", "screen").put("state", state)
    }

    data object Boot : FlowTrigger {
        override fun label() = "Device boot"
        override fun toJson() = JSONObject().put("type", "boot")
    }

    companion object {
        fun fromJson(json: JSONObject?): FlowTrigger {
            if (json == null) return Drawer
            return when (json.optString("type")) {
                "stroke" -> Stroke(
                    json.optJSONArray("points").orEmpty().mapNotNull { entry ->
                        val pair = entry as? JSONArray ?: return@mapNotNull null
                        FlowPoint(pair.optDouble(0, 0.0).toFloat(), pair.optDouble(1, 0.0).toFloat())
                    },
                )
                "hold" -> Hold(json.optInt("millis", 500))
                "swipe" -> Swipe(json.optString("direction", "up"))
                "app" -> App(json.optString("package"))
                "screen" -> Screen(json.optString("state", "off"))
                "boot" -> Boot
                else -> Drawer
            }
        }
    }
}

/** A point on a drawn stroke, in fractions of the pad, so it matches at any pad size. */
data class FlowPoint(val x: Float, val y: Float)

/** A condition that has to hold before the actions run. */
sealed interface FlowCondition {

    fun label(): String
    fun toJson(): JSONObject

    data class App(val packageName: String, val negate: Boolean = false) : FlowCondition {
        override fun label() = if (negate) "Not in $packageName" else "Only in $packageName"
        override fun toJson() = JSONObject()
            .put("type", "app")
            .put("package", packageName)
            .put("negate", negate)
    }

    data class Variable(val name: String, val value: String, val negate: Boolean = false) : FlowCondition {
        override fun label() = if (negate) "$name is not $value" else "$name is $value"
        override fun toJson() = JSONObject()
            .put("type", "var")
            .put("name", name)
            .put("value", value)
            .put("negate", negate)
    }

    data class TimeWindow(val from: String, val to: String) : FlowCondition {
        override fun label() = "Between $from and $to"
        override fun toJson() = JSONObject().put("type", "time").put("from", from).put("to", to)
    }

    companion object {
        fun fromJson(json: JSONObject): FlowCondition? = when (json.optString("type")) {
            "app" -> App(json.optString("package"), json.optBoolean("negate", false))
            "var" -> Variable(
                json.optString("name"),
                json.optString("value"),
                json.optBoolean("negate", false),
            )
            "time" -> TimeWindow(json.optString("from", "00:00"), json.optString("to", "23:59"))
            else -> null
        }
    }
}

/**
 * One step of a rule. The type decides which fields mean something; the rest stay empty, which
 * is what keeps the JSON flat enough for a model to write without a schema in front of it.
 */
data class FlowAction(
    val type: String,
    val target: String = "",
    val value: String = "",
    val ms: Int = 0,
    val negate: Boolean = false,
    val continueOnFailure: Boolean = false,
) {

    /** What the rule editor shows for this step. */
    fun label(): String = when (type) {
        TYPE_LAUNCH -> "Open ${target.ifBlank { "an app" }}"
        TYPE_URL -> "Open ${target.ifBlank { "a link" }}"
        TYPE_GLOBAL -> "System ${GLOBAL_LABELS[target] ?: target}"
        TYPE_SCROLL -> "Scroll ${target}"
        TYPE_ROTATE -> "Rotation ${target}"
        TYPE_APP_INFO -> "App info for $target"
        TYPE_UNINSTALL -> "Uninstall $target"
        TYPE_COPY -> "Copy to clipboard"
        TYPE_SHELL -> "Shell: $target"
        TYPE_WAIT -> "Wait $ms ms"
        TYPE_SET -> "Set $target"
        TYPE_FLOW -> "Run rule $target"
        else -> type
    }

    /** The permission this step needs, in words a person reads on the settings page. */
    fun requirement(): String = when (type) {
        TYPE_LAUNCH, TYPE_URL, TYPE_APP_INFO, TYPE_UNINSTALL, TYPE_COPY, TYPE_WAIT, TYPE_SET, TYPE_FLOW ->
            "None"
        TYPE_GLOBAL, TYPE_SCROLL -> "Accessibility service"
        TYPE_ROTATE -> "Modify system settings"
        TYPE_SHELL -> "Shizuku (separate app)"
        else -> "None"
    }

    fun toJson(): JSONObject {
        val json = JSONObject().put("type", type)
        when (type) {
            TYPE_LAUNCH, TYPE_APP_INFO, TYPE_UNINSTALL -> json.put("package", target)
            TYPE_URL -> json.put("url", target)
            TYPE_GLOBAL -> json.put("name", target)
            TYPE_SCROLL -> json.put("direction", target)
            TYPE_ROTATE -> json.put("mode", target)
            TYPE_COPY -> json.put("text", value)
            TYPE_SHELL -> json.put("command", target)
            TYPE_WAIT -> json.put("ms", ms)
            TYPE_SET -> json.put("name", target).put("value", value)
            TYPE_FLOW -> json.put("id", target)
        }
        if (continueOnFailure) json.put("continue", true)
        if (negate) json.put("negate", true)
        return json
    }

    companion object {

        const val TYPE_LAUNCH = "launch"
        const val TYPE_URL = "url"
        const val TYPE_GLOBAL = "global"
        const val TYPE_SCROLL = "scroll"
        const val TYPE_ROTATE = "rotate"
        const val TYPE_APP_INFO = "appInfo"
        const val TYPE_UNINSTALL = "uninstall"
        const val TYPE_COPY = "copy"
        const val TYPE_SHELL = "shell"
        const val TYPE_WAIT = "wait"
        const val TYPE_SET = "set"
        const val TYPE_FLOW = "flow"

        val GLOBAL_NAMES = listOf(
            "back",
            "home",
            "recents",
            "notifications",
            "quickSettings",
            "powerDialog",
            "lockScreen",
            "screenshot",
            "splitScreen",
        )

        val GLOBAL_LABELS = mapOf(
            "back" to "Back",
            "home" to "Home",
            "recents" to "Recents",
            "notifications" to "Notifications",
            "quickSettings" to "Quick settings",
            "powerDialog" to "Power menu",
            "lockScreen" to "Lock screen",
            "screenshot" to "Screenshot",
            "splitScreen" to "Split screen",
        )

        /** The actions a person can add without writing JSON, in the order the picker lists them. */
        val PICKABLE = listOf(
            TYPE_LAUNCH,
            TYPE_URL,
            TYPE_GLOBAL,
            TYPE_SCROLL,
            TYPE_ROTATE,
            TYPE_APP_INFO,
            TYPE_UNINSTALL,
            TYPE_COPY,
            TYPE_SHELL,
            TYPE_WAIT,
            TYPE_SET,
            TYPE_FLOW,
        )

        fun fromJson(json: JSONObject): FlowAction? {
            val type = json.optString("type")
            if (type.isBlank()) return null
            val action = when (type) {
                TYPE_LAUNCH, TYPE_APP_INFO, TYPE_UNINSTALL -> FlowAction(type, target = json.optString("package"))
                TYPE_URL -> FlowAction(type, target = json.optString("url"))
                TYPE_GLOBAL -> FlowAction(type, target = json.optString("name"))
                TYPE_SCROLL -> FlowAction(type, target = json.optString("direction", "forward"))
                TYPE_ROTATE -> FlowAction(type, target = json.optString("mode", "auto"))
                TYPE_COPY -> FlowAction(type, value = json.optString("text"))
                TYPE_SHELL -> FlowAction(type, target = json.optString("command"))
                TYPE_WAIT -> FlowAction(type, ms = json.optInt("ms", 0).coerceAtLeast(0))
                TYPE_SET -> FlowAction(type, target = json.optString("name"), value = json.optString("value"))
                TYPE_FLOW -> FlowAction(type, target = json.optString("id"))
                else -> return null
            }
            return action.copy(
                continueOnFailure = json.optBoolean("continue", false),
                negate = json.optBoolean("negate", false),
            )
        }
    }
}

/** A rule that matched, with its variables already substituted into every action. */
data class FlowRun(
    val rule: FlowRule,
    val actions: List<FlowAction>,
)

private fun JSONArray?.orEmpty(): List<JSONObject> {
    if (this == null) return emptyList()
    return (0 until length()).mapNotNull { optJSONObject(it) }
}

private fun JSONObject?.orEmpty(): JSONObject = this ?: JSONObject()

private fun JSONObject.toStringMap(): Map<String, String> {
    val keys = keys()
    val map = LinkedHashMap<String, String>(length())
    while (keys.hasNext()) {
        val key = keys.next()
        map[key] = optString(key)
    }
    return map
}

package app.uncomplace.rules

/**
 * A notification rule: what has to be true about a notification (the conditions) and what to do
 * with it (the actions). Plain Kotlin with no Android and no JSON in it, so the matching and the
 * decision can be tested on the JVM without a device.
 *
 * The shape follows BuzzKill (com.samruston.buzzkill): a rule is a list of phrases combined into
 * groups, plus the extras a notification carries (which app, what time, is the screen on), and a
 * list of actions. A rule may carry several actions; they all run.
 */

/** The four ways a group combines its phrases and subgroups. */
enum class MatchOp(val json: String) {
    AllOf("allOf"),
    AnyOf("anyOf"),
    NotAllOf("notAllOf"),
    NoneOf("noneOf"),
    ;

    companion object {
        fun of(json: String?): MatchOp = entries.firstOrNull { it.json == json } ?: AllOf
    }
}

/**
 * A phrase, or a group of phrases and groups. [Text] is one phrase; [Words] is a group.
 *
 * Matching is a plain substring test, case-insensitive unless the phrase says otherwise, which is
 * what BuzzKill does: "John" matches "John Smith" and "john".
 */
sealed interface Filter {

    data class Text(val text: String, val caseSensitive: Boolean = false) : Filter

    data class Words(val op: MatchOp, val children: List<Filter>) : Filter

    /** True when [haystack] satisfies this phrase or group. An empty group never matches. */
    fun matches(haystack: String): Boolean = when (this) {
        is Text -> if (text.isBlank()) false else {
            if (caseSensitive) haystack.contains(text) else haystack.contains(text, ignoreCase = true)
        }
        is Words -> if (children.isEmpty()) false else when (op) {
            MatchOp.AllOf -> children.all { it.matches(haystack) }
            MatchOp.AnyOf -> children.any { it.matches(haystack) }
            // "doesn't contain all of": any child missing is a match.
            MatchOp.NotAllOf -> children.any { !it.matches(haystack) }
            MatchOp.NoneOf -> children.none { it.matches(haystack) }
        }
    }
}

/** Which part of the notification a filter looks at. */
enum class Field(val json: String) {
    Title("title"),
    Text("text"),
    Subtext("subtext"),
    App("app"),
    People("people"),
    ;

    companion object {
        fun of(json: String?): Field? = entries.firstOrNull { it.json == json }
        fun setOf(json: String?): Set<Field> {
            if (json.isNullOrBlank()) return setOf(Title, Text)
            return json.split(',')
                .mapNotNull { of(it.trim()) }
                .toSet()
                .ifEmpty { setOf(Title, Text) }
        }
    }
}

enum class RingerMode(val json: String) {
    Sound("sound"),
    Vibrate("vibrate"),
    Silent("silent"),
    ;

    companion object {
        fun of(json: String?): RingerMode? = entries.firstOrNull { it.json == json }
    }
}

enum class Orientation(val json: String) {
    Portrait("portrait"),
    Landscape("landscape"),
    ;

    companion object {
        fun of(json: String?): Orientation? = entries.firstOrNull { it.json == json }
    }
}

/**
 * Minutes since midnight. A window whose end is before its start runs past midnight, which is how
 * quiet hours are written: 22:00 to 06:00 is start 1320, end 360.
 */
data class TimeWindow(val startMinute: Int, val endMinute: Int) {

    val wraps: Boolean get() = startMinute > endMinute

    fun contains(minuteOfDay: Int): Boolean =
        if (wraps) {
            minuteOfDay >= startMinute || minuteOfDay < endMinute
        } else {
            minuteOfDay >= startMinute && minuteOfDay < endMinute
        }

    fun describe(): String = "${hhmm(startMinute)} to ${hhmm(endMinute)}"

    companion object {
        fun hhmm(minute: Int): String {
            val m = ((minute % 1440) + 1440) % 1440
            return "%02d:%02d".format(m / 60, m % 60)
        }

        /** Reads "22:00" or "22:00-06:00". Null when it cannot be read. */
        fun parse(text: String): TimeWindow? {
            val parts = text.split('-').map { it.trim() }
            if (parts.size != 2) return null
            val start = parseMinute(parts[0]) ?: return null
            val end = parseMinute(parts[1]) ?: return null
            return TimeWindow(start, end)
        }

        fun parseMinute(text: String): Int? {
            val pieces = text.split(':')
            if (pieces.size != 2) return null
            val hour = pieces[0].toIntOrNull() ?: return null
            val minute = pieces[1].toIntOrNull() ?: return null
            if (hour !in 0..23 || minute !in 0..59) return null
            return hour * 60 + minute
        }
    }
}

/**
 * Everything about a rule except its actions. Every field is optional: a rule with no conditions
 * matches every notification, which is how "mute everything at night" is written.
 */
data class Conditions(
    /** Package names. Empty means any app. */
    val packages: List<String> = emptyList(),
    val excludePackages: List<String> = emptyList(),
    /** The phrase groups. Null means no text condition. */
    val filter: Filter? = null,
    val fields: Set<Field> = setOf(Field.Title, Field.Text),
    /** People the notification is from: a messaging notification's sender. Empty means anyone. */
    val contacts: List<String> = emptyList(),
    /** Quiet hours and schedules. */
    val schedule: TimeWindow? = null,
    /** ISO days, Monday is 1. Empty means every day. */
    val days: Set<Int> = emptySet(),
    val screenOn: Boolean? = null,
    val dnd: Boolean? = null,
    val ringer: RingerMode? = null,
    val charging: Boolean? = null,
    val batteryBelow: Int? = null,
    val headphones: Boolean? = null,
    val mediaPlaying: Boolean? = null,
    val orientation: Orientation? = null,
    /**
     * The Wi-Fi network the phone is on, by name: matched when the connected network's name
     * contains this text. Null means the rule does not care.
     */
    val wifi: String? = null,
    /** True or false for being on Wi-Fi at all, whatever the network is called. */
    val wifiConnected: Boolean? = null,
    /** A connected Bluetooth device, by name: matched when any connected device contains it. */
    val bluetooth: String? = null,
    /** True or false for having any Bluetooth device connected. */
    val bluetoothConnected: Boolean? = null,
    /** A place: matched when the phone's last known fix is inside the radius. */
    val place: Place? = null,
    val category: String? = null,
    val ongoing: Boolean? = null,
    val clearable: Boolean? = null,
    val groupSummary: Boolean? = null,
    val hasReply: Boolean? = null,
    /** True only when this notification replaced an earlier one with the same key. */
    val onlyOnUpdate: Boolean? = null,
    /**
     * BuzzKill's "is urgent": the app asked the system to treat this as important, which on
     * Android is a high or max importance notification. It is the app's own claim, read from the
     * notification, not a judgement made here.
     */
    val urgent: Boolean? = null,
    /**
     * A countdown the notification carries, in milliseconds remaining, when it carries one. The
     * timer extras BuzzKill offers read this: "a timer below a minute" is [timerBelowMs] = 60000.
     */
    val timerBelowMs: Long? = null,
    val timerAboveMs: Long? = null,
)

/** Every action BuzzKill offers, as its help pages list them. */
enum class ActionType(val json: String) {
    // Silence
    Mute("mute"),
    Cooldown("cooldown"),

    // Attention
    Alarm("alarm"),
    PocketCheck("pocketCheck"),
    RemindMe("remindMe"),
    Speak("speak"),
    Unsilence("unsilence"),

    // Delay
    Batch("batch"),
    SnoozeButton("snoozeButton"),

    // Change
    CustomAlert("customAlert"),
    Flashlight("flashlight"),
    Secret("secret"),
    Sticky("sticky"),
    Summarize("summarize"),
    ShareButton("shareButton"),

    // Dismiss
    Dismiss("dismiss"),
    UndoDismiss("undoDismiss"),

    // Automation
    OpenNotification("openNotification"),
    PressButton("pressButton"),
    Reply("reply"),
    CopyCode("copyCode"),

    // System
    RestoreAfterReboot("restoreAfterReboot"),
    SetRinger("setRinger"),
    TriggerTasker("triggerTasker"),
    TriggerMacroDroid("triggerMacroDroid"),

    // Advanced
    KeepLatest("keepLatest"),
    ToggleRule("toggleRule"),
    RejectCall("rejectCall"),
    ;

    companion object {
        fun of(json: String?): ActionType? = entries.firstOrNull { it.json == json }
    }
}

/**
 * One thing a rule does, with the parameters that action takes. Fields that do not apply to a
 * type are ignored rather than refused, so a hand-written rule can carry them harmlessly.
 */
data class Action(
    val type: ActionType,
    /** Delay before acting, or how long a cooldown or a snooze lasts. */
    val seconds: Int = 0,
    /** A repeat interval for a reminder, in seconds. */
    val repeatSeconds: Int = 0,
    /** Cooldown: dismiss the notification as well as muting it. */
    val dismissToo: Boolean = false,
    /** Cooldown: treat two notifications with the same text as the same one. */
    val sameDescription: Boolean = false,
    /** Batch: the window it holds notifications in. */
    val window: TimeWindow? = null,
    /**
     * Batch: how often the held notifications are let out, in minutes. Zero means at the end of
     * the window, which is the plain batch. BuzzKill's "batch every" is this number: the held
     * notifications come back on the next multiple of the interval rather than all at the end.
     */
    val everyMinutes: Int = 0,
    /** Reply text, the phrase to speak, the title a secret notification shows. */
    val text: String = "",
    /** Which action button to press, 0-based. */
    val buttonIndex: Int = 0,
    val sound: Boolean = true,
    val vibrate: Boolean = true,
    /** A vibration pattern in milliseconds. */
    val pattern: List<Long> = emptyList(),
    val ringer: RingerMode? = null,
    val dnd: Boolean? = null,
    /** Toggle rule: the rule this action switches. */
    val ruleId: String = "",
    /** Restore after reboot: whether the notification was already showing when the phone went down. */
    val keepAcrossReboot: Boolean = true,
)

data class Rule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val folder: String = "",
    /** Higher wins when two rules disagree about the same notification. */
    val priority: Int = 0,
    val conditions: Conditions = Conditions(),
    val actions: List<Action> = emptyList(),
    /** A rule paused until this time, in epoch millis: "off for an hour". */
    val disabledUntil: Long? = null,
    /**
     * A rule that switches itself off at this time, in epoch millis. This is what a quick rule
     * uses: mute this app for ten minutes, then stop, without anyone having to remember.
     */
    val expiresAt: Long? = null,
) {
    fun isOn(now: Long): Boolean =
        enabled &&
            (disabledUntil == null || disabledUntil <= now) &&
            (expiresAt == null || now < expiresAt)
}

/** A notification as the rules see it: no Android types, so it can be built in a test. */
data class NotificationEvent(
    val packageName: String,
    val appLabel: String,
    val id: Int,
    val tag: String? = null,
    val title: String = "",
    val text: String = "",
    val subtext: String = "",
    val people: List<String> = emptyList(),
    val category: String? = null,
    val ongoing: Boolean = false,
    val clearable: Boolean = true,
    val groupSummary: Boolean = false,
    val hasReply: Boolean = false,
    val actionCount: Int = 0,
    val postedAt: Long = 0L,
    /** True when this replaced an earlier notification with the same key. */
    val isUpdate: Boolean = false,
    /** The app asked for this to be treated as important: high or max importance. */
    val urgent: Boolean = false,
    /** Milliseconds left on a countdown this notification carries, when it carries one. */
    val timerMs: Long? = null,
    /** The app's own grouping key, which is what says two notifications belong together. */
    val groupKey: String = "",
) {
    /** What the text filters read, when the rule asks for [Field.People] too. */
    fun haystack(fields: Set<Field>): String = buildString {
        if (Field.Title in fields) append(title).append('\n')
        if (Field.Text in fields) append(text).append('\n')
        if (Field.Subtext in fields) append(subtext).append('\n')
        if (Field.App in fields) append(appLabel).append('\n')
        if (Field.People in fields) append(people.joinToString(" ")).append('\n')
    }

    /** Identifies the notification in the system, and in a cooldown's memory. */
    val key: String get() = if (tag.isNullOrEmpty()) "$packageName|$id" else "$packageName|$id|$tag"
}

/**
 * A point on the map with a radius. BuzzKill calls this a location condition; here it is written
 * out, so the rule carries the coordinates it was set with and nothing has to be looked up later.
 */
data class Place(
    val name: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMetres: Int = 150,
) {
    /** Metres between this point and a fix, on a sphere of the Earth's mean radius. */
    fun metresFrom(latitude: Double, longitude: Double): Double {
        val earth = 6_371_000.0
        val lat1 = Math.toRadians(this.latitude)
        val lat2 = Math.toRadians(latitude)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(longitude - this.longitude)
        val a = kotlin.math.sin(dLat / 2) * kotlin.math.sin(dLat / 2) +
            kotlin.math.cos(lat1) * kotlin.math.cos(lat2) *
            kotlin.math.sin(dLon / 2) * kotlin.math.sin(dLon / 2)
        return earth * 2 * kotlin.math.atan2(kotlin.math.sqrt(a), kotlin.math.sqrt(1 - a))
    }

    fun contains(latitude: Double, longitude: Double): Boolean =
        metresFrom(latitude, longitude) <= radiusMetres

    fun describe(): String {
        val label = if (name.isBlank()) "%s, %s".format(latitude, longitude) else name
        return "$label within ${radiusMetres} m"
    }
}

/** The phone's state when the notification arrived. Read by the conditions that ask about it. */
data class DeviceState(
    val screenOn: Boolean = true,
    val dnd: Boolean = false,
    val ringer: RingerMode = RingerMode.Sound,
    val charging: Boolean = false,
    val battery: Int = 100,
    val headphones: Boolean = false,
    val mediaPlaying: Boolean = false,
    val orientation: Orientation = Orientation.Portrait,
    /** The connected Wi-Fi network's name, or null when there is none or it cannot be read. */
    val wifiSsid: String? = null,
    /**
     * False when the phone's Wi-Fi state could not be read at all, which is not the same as not
     * being on Wi-Fi: a condition that asks about Wi-Fi must not match on a state nobody saw.
     */
    val wifiKnown: Boolean = true,
    /** Names of the Bluetooth devices connected at that moment. */
    val bluetoothNames: List<String> = emptyList(),
    val bluetoothKnown: Boolean = true,
    /** The last known fix, or null when there is none. A place condition does not match without one. */
    val latitude: Double? = null,
    val longitude: Double? = null,
)

/** The wall clock, in the pieces the conditions need. */
data class Clock(val now: Long, val minuteOfDay: Int, val dayOfWeek: Int)

package app.uncomplace.json

import app.uncomplace.patterns.Patterns

import org.json.JSONArray
import org.json.JSONObject

/**
 * The five things a model can write for this launcher, and nothing else.
 *
 * One document is one thing: a widget, a feature, a themeset, a modification, or a whole app. The
 * kind is a field in the JSON, not a screen the user has to pick first, so a paste never lands in
 * the wrong slot.
 */
enum class JsonKind(val id: String, val title: String) {
    WIDGET("widget", "Widget"),
    FEATURE("feature", "Feature"),
    THEME("theme", "Theme"),
    MOD("mod", "Modification"),
    APP("app", "App");

    companion object {
        fun of(value: String?): JsonKind? = entries.firstOrNull { it.id == value }
    }
}

enum class Severity { ERROR, WARNING }

/** One thing wrong (or worth saying) about a document, at the path it was found. */
data class JsonIssue(
    val path: String,
    val message: String,
    val severity: Severity = Severity.ERROR,
) {
    fun render(): String = if (path.isEmpty()) message else "$path: $message"
}

/**
 * Every value a widget or app may put on screen.
 *
 * This list is closed on purpose. A binding that is not here is a validation error, not a
 * placeholder: the rule is that every number on screen is real data read from this phone, so the
 * only way to draw a number is to name where it comes from.
 */
object Bindings {
    const val STATE_PREFIX = "state."

    /** Bindings available everywhere. */
    val ALL = listOf(
        "clock.time",
        "clock.date",
        "clock.dateShort",
        "clock.day",
        "battery.level",
        "battery.charging",
        "storage.freeGb",
        "storage.usedPercent",
        "network.type",
        "apps.count",
        "device.model",
        "device.android",
        "location.lat",
        "location.lon",
        "location.accuracy",
        "sensor.steps",
        "sensor.accel",
        "sensor.light",
        "calendar.next",
    )

    /** The bindings that read as a number, which is what a progress bar can take. */
    val NUMERIC = setOf(
        "battery.level",
        "storage.usedPercent",
        "storage.freeGb",
        "apps.count",
        "location.lat",
        "location.lon",
        "sensor.steps",
        "sensor.accel",
    )

    /**
     * The one arithmetic vocabulary: four readings over the document's own state keys.
     *
     * A prefix names a group of keys - "m." is every key that starts with "m." - and the four
     * readings are how many keys are in it, how many of them read "done", what share that is, and
     * their sum. That covers a [3/4] counter, a "done 5/9" and a percentage, and none of it is
     * about habits.
     */
    val AGGREGATES = listOf("count", "done", "percent", "sum")

    /** The value a key reads when the thing it stands for is finished. */
    const val DONE = "done"

    fun isAggregate(path: String): Boolean =
        AGGREGATES.any { path.startsWith("$it.") && path.length > it.length + 1 }

    fun isKnown(path: String, allowState: Boolean): Boolean =
        path in ALL ||
            (allowState && (isAggregate(path) ||
                (path.startsWith(STATE_PREFIX) && path.length > STATE_PREFIX.length)))
}

/**
 * A snapshot of what this phone actually reports, taken when the screen is drawn.
 *
 * Everything a JSON document can show comes from here, which is what keeps a document from
 * inventing a value: if it is not in this class, it cannot be drawn.
 */
data class Facts(
    val time: String = "--:--",
    val date: String = "",
    val dateShort: String = "",
    val day: String = "",
    val batteryLevel: Int = 0,
    val batteryCharging: Boolean = false,
    val storageFreeGb: Double = 0.0,
    val storageUsedPercent: Int = 0,
    val networkType: String = "Offline",
    val appsCount: Int = 0,
    val deviceModel: String = "",
    val androidApi: Int = 0,
    /** The last fix the phone already had, or null when the app was not granted location. */
    val latitude: Double? = null,
    val longitude: Double? = null,
    val locationAccuracyM: Float? = null,
    /** Steps since boot and the accelerometer's magnitude, or null when not granted. */
    val steps: Int? = null,
    val acceleration: Float? = null,
    val lightLux: Float? = null,
    val nextEvent: String? = null,
    val state: Map<String, String> = emptyMap(),
) {
    fun resolve(path: String): String? = when {
        path == "clock.time" -> time
        path == "clock.date" -> date
        path == "clock.dateShort" -> dateShort
        path == "clock.day" -> day
        path == "battery.level" -> batteryLevel.toString()
        path == "battery.charging" -> if (batteryCharging) "Charging" else "On battery"
        path == "storage.freeGb" -> String.format(java.util.Locale.US, "%.1f", storageFreeGb)
        path == "storage.usedPercent" -> storageUsedPercent.toString()
        path == "network.type" -> networkType
        path == "apps.count" -> appsCount.toString()
        path == "device.model" -> deviceModel
        path == "device.android" -> androidApi.toString()
        path == "location.lat" -> latitude?.let { String.format(java.util.Locale.US, "%.5f", it) }
        path == "location.lon" -> longitude?.let { String.format(java.util.Locale.US, "%.5f", it) }
        path == "location.accuracy" ->
            locationAccuracyM?.let { String.format(java.util.Locale.US, "%.0f m", it) }
        path == "sensor.steps" -> steps?.toString()
        path == "sensor.accel" ->
            acceleration?.let { String.format(java.util.Locale.US, "%.2f", it) }
        path == "sensor.light" ->
            lightLux?.let { String.format(java.util.Locale.US, "%.0f lx", it) }
        path == "calendar.next" -> nextEvent
        Bindings.isAggregate(path) -> aggregate(path)?.let {
            String.format(java.util.Locale.US, "%.0f", it)
        }
        path.startsWith(Bindings.STATE_PREFIX) -> state[path.removePrefix(Bindings.STATE_PREFIX)]
        else -> null
    }

    fun number(path: String): Float? = when (path) {
        "battery.level" -> batteryLevel.toFloat()
        "storage.usedPercent" -> storageUsedPercent.toFloat()
        "storage.freeGb" -> storageFreeGb.toFloat()
        "apps.count" -> appsCount.toFloat()
        "location.lat" -> latitude?.toFloat()
        "location.lon" -> longitude?.toFloat()
        "sensor.steps" -> steps?.toFloat()
        "sensor.accel" -> acceleration
        "sensor.light" -> lightLux
        else -> if (Bindings.isAggregate(path)) aggregate(path) else resolve(path)?.toFloatOrNull()
    }

    /**
     * One aggregate over the state keys that start with the path's prefix.
     *
     * Read as a number as well as printed, so a bar or a ring can take the same token a counter
     * prints and a condition can compare it.
     */
    fun aggregate(path: String): Float? {
        val dot = path.indexOf('.')
        if (dot <= 0) return null
        val fn = path.substring(0, dot)
        val prefix = path.substring(dot + 1)
        if (fn !in Bindings.AGGREGATES) return null
        val keys = state.keys.filter { it.startsWith(prefix) }
        val done = keys.count { state[it] == Bindings.DONE }
        return when (fn) {
            "count" -> keys.size.toFloat()
            "done" -> done.toFloat()
            "percent" -> if (keys.isEmpty()) 0f else Math.round(100f * done / keys.size).toFloat()
            "sum" -> keys.sumOf { (state[it]?.toFloatOrNull() ?: 0f).toDouble() }.toFloat()
            else -> null
        }
    }

    /**
     * Whether a node draws, from a condition like `state.h1=done` or `done.m.>=3`.
     *
     * A number on both sides compares as a number, anything else as text. A condition that does
     * not parse is refused at paste, so an unreadable one here is simply false.
     */
    fun holds(raw: String): Boolean {
        val condition = Conditions.parse(raw) ?: return false
        val left = resolve(condition.left)
        val leftNumber = number(condition.left)
        val rightNumber = condition.right.toFloatOrNull()
        if (leftNumber != null && rightNumber != null) {
            return when (condition.op) {
                "=" -> leftNumber == rightNumber
                "!=" -> leftNumber != rightNumber
                ">" -> leftNumber > rightNumber
                "<" -> leftNumber < rightNumber
                ">=" -> leftNumber >= rightNumber
                "<=" -> leftNumber <= rightNumber
                else -> false
            }
        }
        return when (condition.op) {
            "=" -> left == condition.right
            "!=" -> left != condition.right
            else -> false
        }
    }

    /** Fills `{binding}` tokens in a text node, leaving anything unknown visibly empty. */
    fun fill(template: String): String =
        TOKEN.replace(template) { match ->
            resolve(match.groupValues[1]) ?: ""
        }

    private companion object {
        val TOKEN = Patterns.TOKEN
    }
}

/** One comparison a node draws by: a token, an operator, and the value it is compared with. */
data class Condition(val left: String, val op: String, val right: String)

object Conditions {
    /** Longest first, so ">=" is never read as ">". */
    val OPS = listOf(">=", "<=", "!=", "=", ">", "<")

    fun parse(raw: String): Condition? {
        val text = raw.trim()
        if (text.isEmpty()) return null
        for (op in OPS) {
            val at = text.indexOf(op)
            if (at <= 0) continue
            val left = text.substring(0, at).trim()
            val right = text.substring(at + op.length).trim()
            if (left.isEmpty() || right.isEmpty()) return null
            return Condition(left, op, right)
        }
        return null
    }
}

/** The drawing vocabulary. A document composes these; it cannot draw anything else. */
sealed interface UiNode {
    data class Text(
        val text: String,
        val size: Int = 14,
        val bold: Boolean = false,
        val mono: Boolean = false,
        val color: String = "onSurface",
        val align: String = "start",
        val maxLines: Int = 2,
        val weight: Float = 0f,
    ) : UiNode

    data class Icon(
        val app: String,
        val size: Int = 28,
        val weight: Float = 0f,
    ) : UiNode

    data class Progress(
        val bind: String,
        val max: Int = 100,
        val height: Int = 6,
        val color: String = "primary",
        val weight: Float = 1f,
    ) : UiNode

    /**
     * A line of text read from the web at draw time: the one thing a JSON widget could not do
     * before, and the reason "widgets that fetch data from other apps" was only half true. It is
     * a GET, it is https only, and it shows text: no request body, no headers, no cookies, so a
     * pasted widget cannot post anything anywhere.
     */
    data class WebText(
        val url: String,
        val label: String = "",
        /** A dot path into a JSON answer: `main.temp` takes one value out of the response. */
        val path: String = "",
        val maxChars: Int = 120,
        val size: Int = 13,
        val color: String = "onSurfaceVariant",
        val weight: Float = 0f,
    ) : UiNode

    /**
     * A picture the person picked, or a button that opens the system photo picker.
     *
     * [stateKey] is where the picked picture's uri is kept, so the choice survives a redraw; a
     * photo node with nothing picked yet draws the label and opens the picker on a tap.
     */
    /**
     * A photo taken with the phone's own camera app.
     *
     * It hands off to the camera and shows what came back, which is the honest shape for a
     * pasted document: uncomplace never holds a camera session open, so nothing here can watch
     * through the lens, and the person sees the camera app they already trust.
     */
    /**
     * A live preview from the camera, drawn in the document and alive only while the strip is
     * showing: tapping it opens the session, Stop or leaving the page closes it.
     */
    data class Preview(
        val label: String = "Tap to see the camera",
        val height: Int = 180,
        val corner: Int = 12,
        val weight: Float = 0f,
    ) : UiNode

    data class Camera(
        val stateKey: String,
        val label: String = "Take a photo",
        val height: Int = 140,
        val corner: Int = 12,
        val weight: Float = 0f,
    ) : UiNode

    data class Photo(
        val stateKey: String,
        val label: String = "Choose a photo",
        val height: Int = 140,
        val corner: Int = 12,
        val weight: Float = 0f,
    ) : UiNode

    /** A small rounded label: a count, a tag, a state word. */
    data class Badge(val text: String, val tone: String = "muted") : UiNode

    /** A ring for one number, which is what a stats screen wants where a bar is too wide. */
    data class Ring(val bind: String, val size: Int = 64, val color: String = "primary") : UiNode

    /** A screen's title, an optional line under it, and an optional glyph action on the right. */
    data class Header(
        val title: String,
        val subtitle: String = "",
        val actionGlyph: String = "",
        val tap: List<JsonAction> = emptyList(),
    ) : UiNode

    /** Draws its child only when the condition holds, or only when it does not. */
    data class Gate(val condition: String, val negate: Boolean, val child: UiNode) : UiNode

    data class Divider(val color: String = "outline") : UiNode

    data class Spacer(val size: Int = 8) : UiNode

    data class Box(
        val children: List<UiNode>,
        val padding: Int = 0,
        val background: String = "none",
        val corner: Int = 0,
        val tap: List<JsonAction> = emptyList(),
        val weight: Float = 0f,
        /** A hairline around the panel, in the theme's outline colour unless told otherwise. */
        val border: Boolean = false,
        val borderColor: String = "outline",
        /** A raised panel's height in dp. Zero draws flat, which is what a terminal card is. */
        val shadow: Int = 0,
    ) : UiNode

    data class Row(
        val children: List<UiNode>,
        val gap: Int = 8,
        val align: String = "center",
        val tap: List<JsonAction> = emptyList(),
        val weight: Float = 0f,
        val padding: Int = 0,
        val background: String = "none",
        val corner: Int = 0,
    ) : UiNode

    data class Column(
        val children: List<UiNode>,
        val gap: Int = 4,
        val align: String = "start",
        val tap: List<JsonAction> = emptyList(),
        val weight: Float = 0f,
        val padding: Int = 0,
        val background: String = "none",
        val corner: Int = 0,
    ) : UiNode

    data class Grid(
        val columns: Int = 2,
        val children: List<UiNode>,
        val gap: Int = 6,
        val weight: Float = 0f,
    ) : UiNode
}

/** The action vocabulary. Every action here is something the launcher can really do. */
sealed interface JsonAction {
    data class Launch(val packageName: String) : JsonAction
    data class Open(val url: String) : JsonAction
    data class OpenSettings(val screen: String) : JsonAction
    data class ApplyTheme(val id: String) : JsonAction
    data class SetSetting(val key: String, val value: String) : JsonAction
    data class Toast(val text: String) : JsonAction
    data class Notify(val title: String, val body: String) : JsonAction
    data class Vibrate(val ms: Int) : JsonAction
    data class Flashlight(val on: Boolean) : JsonAction
    data class Copy(val text: String) : JsonAction
    data class Brightness(val percent: Int) : JsonAction
    data class Speak(val text: String) : JsonAction
    data class Share(val text: String) : JsonAction
    data class Alarm(val hour: Int, val minute: Int, val label: String) : JsonAction
    data class PickContact(val key: String) : JsonAction
    data class Post(val url: String, val body: String) : JsonAction
    data class Paste(val key: String) : JsonAction
    data object ClearNotifications : JsonAction
    data class Sms(val number: String, val text: String) : JsonAction
    data class RecordAudio(val on: Boolean) : JsonAction
    data class Listen(val key: String) : JsonAction
    data class Schedule(val label: String, val minutes: Int) : JsonAction
    data class Media(val transport: String) : JsonAction
    data class WatchLocation(val on: Boolean) : JsonAction
    data class ReadFile(val key: String) : JsonAction
    data class Biometric(val key: String) : JsonAction
    data class SetState(val key: String, val value: String) : JsonAction

    /** Sets a key to [on] when it does not already read [on], and to [off] when it does. */
    data class ToggleState(val key: String, val on: String, val off: String) : JsonAction
    data class Navigate(val screen: String) : JsonAction
    data object Close : JsonAction

    /** What this action needs to be allowed to run, if anything. */
    val capability: Capability?
        get() = when (this) {
            is Launch -> Capability.LAUNCH_APPS
            is Open -> Capability.LINKS
            is OpenSettings, is SetSetting -> Capability.LAUNCHER_SETTINGS
            is ApplyTheme -> Capability.LAUNCHER_THEMES
            is Notify -> Capability.NOTIFY
            is Vibrate -> Capability.VIBRATE
            is Flashlight -> Capability.FLASHLIGHT
            is Copy -> Capability.CLIPBOARD
            is Brightness -> Capability.BRIGHTNESS
            is Speak -> null
            is Share -> null
            is Alarm -> null
            is PickContact -> Capability.CONTACTS
            is Post -> Capability.NETWORK_POST
            is Paste -> Capability.CLIPBOARD_READ
            is ClearNotifications -> Capability.NOTIFICATIONS_CLEAR
            is Sms -> Capability.SMS
            is RecordAudio -> Capability.MICROPHONE
            is Listen -> Capability.SPEECH_IN
            is Schedule -> Capability.BACKGROUND_WORK
            is Media -> Capability.MEDIA
            is WatchLocation -> Capability.LOCATION
            is ReadFile -> Capability.FILES
            is Biometric -> Capability.BIOMETRICS
            is SetState, is ToggleState, is Navigate, Close -> Capability.APP_STATE
            is Toast -> null
        }
}

/**
 * A capability a JSON app can ask for.
 *
 * Two gates, in this order. The user grants the capability to this one app, and uncomplace must
 * itself hold it: for a plain capability that is simply true, and for one that needs an Android
 * runtime permission, uncomplace is the app that asks Android and the app that holds the grant.
 * A JSON app never holds an OS permission, because Android has no way to give one to JSON.
 */
enum class Capability(
    val id: String,
    val title: String,
    val detail: String,
    val osPermission: String? = null,
    /** For a capability that needs more than one Android permission. */
    val osPermissions: List<String> = emptyList(),
) {
    LAUNCH_APPS("apps.launch", "Open apps", "Open any app on this phone by package name."),
    LINKS("links.open", "Open links", "Send a link to the browser or the app that handles it."),
    LAUNCHER_SETTINGS(
        "launcher.settings",
        "Change launcher settings",
        "Change uncomplace's own settings, like the grid or the wallpaper blur.",
    ),
    LAUNCHER_THEMES("launcher.themes", "Change the theme", "Apply a themeset by id."),
    APP_STATE("app.state", "Keep its own data", "Store its own key-value data on this phone."),
    NOTIFY(
        "notifications.post",
        "Post notifications",
        "Show a notification. uncomplace asks Android for this once; the app never holds it.",
        osPermission = "android.permission.POST_NOTIFICATIONS",
    ),
    VIBRATE(
        "device.vibrate",
        "Vibrate",
        "Buzz the phone for a moment. uncomplace holds this permission already.",
        osPermission = "android.permission.VIBRATE",
    ),
    FLASHLIGHT(
        "device.flashlight",
        "Flashlight",
        "Switch the torch on or off. This needs no Android permission of its own.",
    ),
    BRIGHTNESS(
        "device.brightness",
        "Change screen brightness",
        "Set the screen brightness. Android grants this from the phone's settings, and uncomplace " +
            "asks for it before the first change.",
        osPermission = "android.permission.WRITE_SETTINGS",
    ),
    LOCATION(
        "device.location",
        "Location",
        "Show the phone's last known position on a screen. Android asks for location when the " +
            "app first uses it, and the position is only as fresh as the phone's last fix.",
        osPermissions = listOf(
            "android.permission.ACCESS_COARSE_LOCATION",
            "android.permission.ACCESS_FINE_LOCATION",
        ),
    ),
    SENSORS(
        "device.sensors",
        "Motion and steps",
        "Show the accelerometer and the phone's step count. Steps need Android's activity " +
            "recognition permission.",
        osPermissions = listOf("android.permission.ACTIVITY_RECOGNITION"),
    ),
    CAMERA(
        "device.camera",
        "Camera",
        "Take a photo with the phone's camera app and show it on a screen. uncomplace never holds " +
            "the camera open itself, so a pasted app cannot watch through it.",
        osPermission = "android.permission.CAMERA",
    ),
    CALENDAR(
        "device.calendar",
        "Calendar",
        "Show the next event on the phone's calendar.",
        osPermission = "android.permission.READ_CALENDAR",
    ),
    CONTACTS(
        "device.contacts",
        "Contacts",
        "Pick one contact and show their name and number.",
        osPermission = "android.permission.READ_CONTACTS",
    ),
    PHOTOS(
        "device.photos",
        "Pick a photo",
        "Open the system photo picker and show the picture the person chooses. The picker shows " +
            "only the photo the person picks, so the app never sees the rest of the gallery.",
    ),
    NETWORK_POST(
        "network.post",
        "Send data to a web address",
        "Send a request body to one https address. The address is shown before the first send.",
    ),
    CLIPBOARD_READ(
        "clipboard.read",
        "Read the clipboard",
        "Read what is on the clipboard. Android only gives it to the app in front.",
    ),
    NOTIFICATIONS_CLEAR(
        "notifications.clear",
        "Clear notifications",
        "Clear the notifications this launcher can see.",
    ),
    MEDIA(
        "media.transport",
        "Control what is playing",
        "Play, pause, skip or stop another app's playback, through the notification listener the " +
            "launcher already holds.",
    ),
    FILES(
        "files.read",
        "Read a file you pick",
        "Open the system file picker and read the text of the file you choose.",
    ),
    BIOMETRICS(
        "biometrics.prompt",
        "Ask for the phone's own unlock",
        "Show the phone's own unlock prompt and keep the result as a value.",
    ),
    MICROPHONE(
        "microphone.record",
        "Record audio",
        "Record from the microphone while a strip on the app's page says it is recording, with Stop " +
            "beside it.",
        osPermission = "android.permission.RECORD_AUDIO",
    ),
    SPEECH_IN(
        "speech.listen",
        "Listen for speech",
        "Listen once for what you say, with a strip on the page while it is listening.",
        osPermission = "android.permission.RECORD_AUDIO",
    ),
    BACKGROUND_WORK(
        "work.schedule",
        "Schedule a reminder",
        "Fire one reminder after the app is closed.",
    ),
    SMS(
        "sms.send",
        "Write a message",
        "Open your own messaging app with a text to the number you confirm already written, so you " +
            "press send there.",
    ),
    CLIPBOARD(
        "clipboard.write",
        "Copy text",
        "Put a piece of text on the clipboard, where it can be pasted in another app.",
    );

    companion object {
        fun of(id: String?): Capability? = entries.firstOrNull { it.id == id }
        val ALL_IDS: List<String> = entries.map { it.id }
    }
}

/** One operation a modification performs on the installed copy. */
sealed interface ModOp {
    data class Hide(val packageName: String) : ModOp
    data class Rename(val packageName: String, val label: String) : ModOp
    data class Setting(val key: String, val value: String) : ModOp
}

data class AppScreen(val id: String, val title: String, val content: UiNode)

/**
 * An app's own colours and shape.
 *
 * A JSON app used to inherit the launcher's palette, so every app drew in the themeset's colours
 * and a remake of a dark terminal app came out beige. These are the roles the renderer already
 * reads, set by the document instead of by the themeset.
 */
data class AppTheme(
    val background: String? = null,
    val surface: String? = null,
    val surfaceHigh: String? = null,
    val onSurface: String? = null,
    val muted: String? = null,
    val accent: String? = null,
    val onAccent: String? = null,
    val corner: Int = 12,
) {
    val isSet: Boolean
        get() = listOfNotNull(background, surface, surfaceHigh, onSurface, muted, accent, onAccent).isNotEmpty()
}

/** A validated document, in the shape the rest of the app uses. */
sealed interface JsonModel {
    val kind: JsonKind
    val id: String
    val name: String

    data class Widget(
        override val id: String,
        override val name: String,
        val content: UiNode,
    ) : JsonModel {
        override val kind = JsonKind.WIDGET
    }

    data class Feature(
        override val id: String,
        override val name: String,
        val label: String,
        val icon: String,
        val actions: List<JsonAction>,
    ) : JsonModel {
        override val kind = JsonKind.FEATURE
    }

    data class Theme(
        override val id: String,
        override val name: String,
        val json: JSONObject,
    ) : JsonModel {
        override val kind = JsonKind.THEME
    }

    data class Mod(
        override val id: String,
        override val name: String,
        val ops: List<ModOp>,
    ) : JsonModel {
        override val kind = JsonKind.MOD
    }

    data class App(
        override val id: String,
        override val name: String,
        val iconApp: String?,
        val capabilities: List<Capability>,
        val screens: List<AppScreen>,
        val start: String,
        val state: Map<String, String>,
        val theme: AppTheme = AppTheme(),
    ) : JsonModel {
        override val kind = JsonKind.APP
    }
}

data class JsonResult(
    val model: JsonModel?,
    val errors: List<JsonIssue>,
    val warnings: List<JsonIssue>,
) {
    val ok: Boolean get() = model != null && errors.isEmpty()
    /**
     * The count, and which kind it is counting.
     *
     * One undifferentiated "problem" told a person their document was bad without saying whether
     * it would land: a document whose only note is a missing name is valid, and reads as broken
     * when the word on the screen is "problem". Errors stop the document; warnings do not.
     */
    val summary: String
        get() = when {
            errors.isNotEmpty() ->
                "${errors.size} error${if (errors.size == 1) "" else "s"}."
            model == null -> "This is not a document."
            warnings.isNotEmpty() ->
                "${warnings.size} warning${if (warnings.size == 1) "" else "s"}."
            else -> "Valid."
        }
}

/**
 * Reads and checks a document. Every field has a default and every unknown key is reported rather
 * than fatal, because the writer is a model that was handed a schema and prose, and a document
 * that is merely incomplete is still a document that works.
 */
object JsonDocs {
    const val SCHEMA_VERSION = 1
    private const val MAX_NODES = 120
    /**
     * A widget is one drawn tree. An app is several screens of them, so it gets its own cap:
     * four screens' worth at the widget limit. A single tree inside a screen is still held to
     * MAX_NODES, so raising this cannot make one screen expensive to draw.
     */
    private const val MAX_APP_NODES = 480
    private const val MAX_DEPTH = 8
    private const val MAX_CHILDREN = 40

    val SETTINGS_SCREENS = listOf(
        "wifi", "bluetooth", "display", "sound", "apps", "home",
        "battery", "storage", "location", "nfc", "airplane", "developer",
    )
    val MEDIA_TRANSPORTS = listOf("play", "pause", "play-pause", "next", "previous", "stop")

    val SETTING_KEYS = listOf("wallpaperBlur", "widgetsOnHome", "gridColumns", "iconSizeDp", "labelLines")
    val TEXT_COLORS = listOf("onSurface", "muted", "accent", "primary", "onPrimary", "background")
    val THEME_KEYS = listOf(
        "background", "surface", "surfaceHigh", "onSurface", "muted", "accent", "onAccent", "corner",
    )
    val ALIGNS = listOf("start", "center", "end")
    val BACKGROUNDS = listOf(
        "none", "surface", "surfaceHigh", "primary", "outline", "card", "cardHigh", "accent",
    )

    fun validate(text: String): JsonResult {
        val root = runCatching { JSONObject(text) }
            .getOrElse { return fail("", "this is not a JSON object: ${it.message}") }
        val kindName = root.optString("kind")
        val kind = JsonKind.of(kindName)
            ?: return fail("kind", "kind must be one of " + JsonKind.entries.joinToString(", ") { it.id })

        val errors = ArrayList<JsonIssue>()
        val warnings = ArrayList<JsonIssue>()
        val version = root.optInt("schemaVersion", SCHEMA_VERSION)
        if (version != SCHEMA_VERSION) {
            warnings += JsonIssue(
                "schemaVersion",
                "this build reads schemaVersion $SCHEMA_VERSION; $version is read with defaults",
                Severity.WARNING,
            )
        }
        val id = root.optString("id").trim()
        if (id.isBlank()) errors += JsonIssue("id", "an id is required")
        else if (!ID.matches(id)) errors += JsonIssue("id", "use letters, digits, dot, dash or underscore")
        val name = root.optString("name").trim().ifBlank { id }
        if (root.optString("name").isBlank()) {
            warnings += JsonIssue("name", "no name; the id is shown instead", Severity.WARNING)
        }

        val model = when (kind) {
            JsonKind.WIDGET -> widget(root, id, name, errors, warnings)
            JsonKind.FEATURE -> feature(root, id, name, errors, warnings)
            JsonKind.THEME -> theme(root, id, name, errors, warnings)
            JsonKind.MOD -> mod(root, id, name, errors, warnings)
            JsonKind.APP -> app(root, id, name, errors, warnings)
        }
        return JsonResult(
            model = if (errors.isEmpty()) model else null,
            errors = errors,
            warnings = warnings,
        )
    }

    private fun widget(
        root: JSONObject,
        id: String,
        name: String,
        errors: MutableList<JsonIssue>,
        warnings: MutableList<JsonIssue>,
    ): JsonModel.Widget {
        val content = root.optJSONObject("content")
        if (content == null) {
            errors += JsonIssue("content", "a widget needs a content node")
            return JsonModel.Widget(id, name, UiNode.Spacer())
        }
        val counter = NodeCounter()
        val node = parseNode(content, "content", 0, counter, allowState = false, errors, warnings)
        if (counter.total > MAX_NODES) {
            errors += JsonIssue("content", "a widget is limited to $MAX_NODES nodes; this one has ${counter.total}")
        }
        return JsonModel.Widget(id, name, node)
    }

    private fun feature(
        root: JSONObject,
        id: String,
        name: String,
        errors: MutableList<JsonIssue>,
        warnings: MutableList<JsonIssue>,
    ): JsonModel.Feature {
        val actions = parseActions(root.optJSONArray("actions"), "actions", allowAppOnly = false, errors, warnings)
        if (actions.isEmpty()) errors += JsonIssue("actions", "a feature needs at least one action")
        val label = root.optString("label").trim().ifBlank { name }
        val icon = root.optString("icon").trim()
        if (icon.isBlank()) {
            warnings += JsonIssue("icon", "no icon package; the launcher's own mark is used", Severity.WARNING)
        }
        return JsonModel.Feature(id, name, label, icon, actions)
    }

    private fun theme(
        root: JSONObject,
        id: String,
        name: String,
        errors: MutableList<JsonIssue>,
        warnings: MutableList<JsonIssue>,
    ): JsonModel.Theme {
        // A themeset is validated by the code that already reads themesets, so there is one
        // reader for themes and no second opinion about what a theme is.
        val palette = root.optJSONObject("palette")
        if (palette == null) {
            errors += JsonIssue("palette", "a theme needs a palette")
        } else {
            listOf("background", "onSurface", "primary").forEach { key ->
                val hex = palette.optString(key)
                if (hex.isBlank()) {
                    errors += JsonIssue("palette.$key", "a colour is required")
                } else if (!HEX.matches(hex)) {
                    errors += JsonIssue("palette.$key", "colours are #RRGGBB or #AARRGGBB")
                }
            }
        }
        if (root.optJSONObject("grid") == null) {
            warnings += JsonIssue("grid", "no grid; the current grid is kept", Severity.WARNING)
        }
        return JsonModel.Theme(id, name, root)
    }

    private fun mod(
        root: JSONObject,
        id: String,
        name: String,
        errors: MutableList<JsonIssue>,
        warnings: MutableList<JsonIssue>,
    ): JsonModel.Mod {
        val array = root.optJSONArray("ops")
        if (array == null || array.length() == 0) {
            errors += JsonIssue("ops", "a modification needs at least one operation")
            return JsonModel.Mod(id, name, emptyList())
        }
        val ops = ArrayList<ModOp>()
        for (index in 0 until array.length()) {
            val path = "ops[$index]"
            val entry = array.optJSONObject(index)
            if (entry == null) {
                errors += JsonIssue(path, "an operation must be an object")
                continue
            }
            when (val op = entry.optString("op")) {
                "hide" -> {
                    val pkg = entry.optString("package").trim()
                    if (pkg.isBlank()) errors += JsonIssue("$path.package", "a package is required")
                    else ops += ModOp.Hide(pkg)
                }
                "rename" -> {
                    val pkg = entry.optString("package").trim()
                    val label = entry.optString("label").trim()
                    if (pkg.isBlank()) errors += JsonIssue("$path.package", "a package is required")
                    if (label.isBlank()) errors += JsonIssue("$path.label", "a label is required")
                    if (pkg.isNotBlank() && label.isNotBlank()) ops += ModOp.Rename(pkg, label)
                }
                "setting" -> {
                    val key = entry.optString("key").trim()
                    if (key !in SETTING_KEYS) {
                        errors += JsonIssue("$path.key", "key must be one of ${SETTING_KEYS.joinToString(", ")}")
                    } else {
                        ops += ModOp.Setting(key, entry.opt("value")?.toString().orEmpty())
                    }
                }
                else -> errors += JsonIssue("$path.op", "op must be hide, rename or setting")
            }
        }
        return JsonModel.Mod(id, name, ops)
    }

    private fun app(
        root: JSONObject,
        id: String,
        name: String,
        errors: MutableList<JsonIssue>,
        warnings: MutableList<JsonIssue>,
    ): JsonModel.App {
        val capabilities = ArrayList<Capability>()
        root.optJSONArray("capabilities")?.let { array ->
            for (index in 0 until array.length()) {
                val raw = array.optString(index)
                val capability = Capability.of(raw)
                if (capability == null) {
                    errors += JsonIssue("capabilities[$index]", "unknown capability \"$raw\"")
                } else if (capability !in capabilities) {
                    capabilities += capability
                }
            }
        }
        val screensArray = root.optJSONArray("screens")
        if (screensArray == null || screensArray.length() == 0) {
            errors += JsonIssue("screens", "an app needs at least one screen")
            return JsonModel.App(id, name, null, capabilities, emptyList(), "", emptyMap(), parseTheme(root, errors))
        }
        val screens = ArrayList<AppScreen>()
        val counter = NodeCounter()
        for (index in 0 until screensArray.length()) {
            val path = "screens[$index]"
            val entry = screensArray.optJSONObject(index)
            if (entry == null) {
                errors += JsonIssue(path, "a screen must be an object")
                continue
            }
            val screenId = entry.optString("id").trim()
            if (screenId.isBlank()) errors += JsonIssue("$path.id", "a screen needs an id")
            if (screens.any { it.id == screenId }) errors += JsonIssue("$path.id", "\"$screenId\" is used twice")
            val content = entry.optJSONObject("content")
            if (content == null) {
                errors += JsonIssue("$path.content", "a screen needs content")
                continue
            }
            val node = parseNode(content, "$path.content", 0, counter, allowState = true, errors, warnings)
            screens += AppScreen(screenId, entry.optString("title").ifBlank { name }, node)
        }
        if (counter.total > MAX_APP_NODES) {
            errors += JsonIssue("screens", "an app is limited to $MAX_APP_NODES nodes in total; this one has ${counter.total}")
        }
        val start = root.optString("start").trim().ifBlank { screens.firstOrNull()?.id.orEmpty() }
        if (screens.isNotEmpty() && screens.none { it.id == start }) {
            errors += JsonIssue("start", "start must name a screen")
        }
        val state = LinkedHashMap<String, String>()
        root.optJSONObject("state")?.let { json ->
            json.keys().forEach { key -> state[key] = json.optString(key) }
        }
        val iconApp = root.optString("iconApp").trim().takeIf { it.isNotBlank() }
        // Actions may only reach a screen that exists, and may only use what the app declared.
        // A node that reaches the phone needs its capability declared too, the same as an action:
        // a camera or photo node in a document that never asked for it is refused at paste.
        walk(screens) { node ->
            val nodeCapability = when (node) {
                is UiNode.Camera -> Capability.CAMERA
                is UiNode.Photo -> Capability.PHOTOS
                else -> null
            }
            if (nodeCapability != null && nodeCapability !in capabilities) {
                errors += JsonIssue(
                    "capabilities",
                    "a ${nodeCapability.title.lowercase()} node needs \"${nodeCapability.id}\" and " +
                        "the app did not declare it",
                )
            }
            node.tapActions().forEach { action ->
                if (action is JsonAction.Navigate && screens.none { it.id == action.screen }) {
                    errors += JsonIssue("screens", "a tap navigates to \"${action.screen}\", which is not a screen")
                }
                val needed = action.capability
                if (needed != null && needed !in capabilities) {
                    errors += JsonIssue(
                        "capabilities",
                        "an action needs \"${needed.id}\" and the app did not declare it",
                    )
                }
            }
        }
        return JsonModel.App(id, name, iconApp, capabilities, screens, start, state, parseTheme(root, errors))
    }

    /** The app's own colours, checked as hex so a bad value is an error and not a black screen. */
    private fun parseTheme(root: JSONObject, errors: MutableList<JsonIssue>): AppTheme {
        val json = root.optJSONObject("theme") ?: return AppTheme()
        fun hex(key: String): String? {
            val raw = json.optString(key).trim()
            if (raw.isEmpty()) return null
            if (!HEX.matches(raw)) {
                errors += JsonIssue("theme.$key", "use #RRGGBB or #AARRGGBB")
                return null
            }
            return raw
        }
        json.keys().forEach { key ->
            if (key !in THEME_KEYS) {
                errors += JsonIssue("theme.$key", "theme takes ${THEME_KEYS.joinToString(", ")}")
            }
        }
        return AppTheme(
            background = hex("background"),
            surface = hex("surface"),
            surfaceHigh = hex("surfaceHigh"),
            onSurface = hex("onSurface"),
            muted = hex("muted"),
            accent = hex("accent"),
            onAccent = hex("onAccent"),
            corner = json.optInt("corner", 12).coerceIn(0, 40),
        )
    }

    private fun walk(screens: List<AppScreen>, visit: (UiNode) -> Unit) {
        fun visitNode(node: UiNode) {
            visit(node)
            childrenOf(node).forEach(::visitNode)
        }
        screens.forEach { visitNode(it.content) }
    }

    /** The actions a node runs when it is tapped; only containers carry them. */
    fun UiNode.tapActions(): List<JsonAction> = when (this) {
        is UiNode.Box -> tap
        is UiNode.Row -> tap
        is UiNode.Column -> tap
        is UiNode.Header -> tap
        is UiNode.Gate -> child.tapActions()
        else -> emptyList()
    }

    fun childrenOf(node: UiNode): List<UiNode> = when (node) {
        is UiNode.Gate -> childrenOf(node.child)
        is UiNode.Box -> node.children
        is UiNode.Row -> node.children
        is UiNode.Column -> node.children
        is UiNode.Grid -> node.children
        else -> emptyList()
    }

    private class NodeCounter(var total: Int = 0)

    /**
     * A node, and the condition it draws by.
     *
     * A document that wants a tick only when a habit is done writes the tick with "when", and the
     * node is wrapped here rather than every node type carrying a condition of its own.
     */
    private fun parseNode(
        json: JSONObject,
        path: String,
        depth: Int,
        counter: NodeCounter,
        allowState: Boolean,
        errors: MutableList<JsonIssue>,
        warnings: MutableList<JsonIssue>,
    ): UiNode {
        val body = parseNodeBody(json, path, depth, counter, allowState, errors, warnings)
        val whenRaw = json.optString("when").trim()
        val whenNotRaw = json.optString("whenNot").trim()
        if (whenRaw.isEmpty() && whenNotRaw.isEmpty()) return body
        if (whenRaw.isNotEmpty() && whenNotRaw.isNotEmpty()) {
            errors += JsonIssue("$path.when", "use when or whenNot, not both")
            return body
        }
        val raw = whenRaw.ifEmpty { whenNotRaw }
        if (Conditions.parse(raw) == null) {
            errors += JsonIssue(
                "$path.when",
                "a condition is a value, one of ${Conditions.OPS.joinToString(" ")}, and what to " +
                    "compare it with, like state.h1=done",
            )
            return body
        }
        return UiNode.Gate(raw, whenRaw.isEmpty(), body)
    }

    private fun parseNodeBody(
        json: JSONObject,
        path: String,
        depth: Int,
        counter: NodeCounter,
        allowState: Boolean,
        errors: MutableList<JsonIssue>,
        warnings: MutableList<JsonIssue>,
    ): UiNode {
        counter.total += 1
        if (depth > MAX_DEPTH) {
            errors += JsonIssue(path, "nodes nest deeper than $MAX_DEPTH levels")
            return UiNode.Spacer()
        }
        val weight = json.optDouble("weight", 0.0).toFloat().coerceIn(0f, 4f)
        val type = json.optString("type")
        // A tap on something that cannot be tapped is a document that looks alive and does
        // nothing when pressed. Say so at the field rather than drawing a dead button.
        if (json.has("tap") && type !in setOf("box", "row", "column", "header")) {
            errors += JsonIssue("$path.tap", "$type cannot be tapped; put the tap on a column or a box")
        }
        // A key this node does not have is a key that would silently do nothing, which is the
        // worst outcome for a document written by a model: it looks right and draws wrong.
        NODE_KEYS[type]?.let { allowed ->
            json.keys().forEach { key ->
                if (key !in allowed && key != "when" && key != "whenNot") {
                    warnings += JsonIssue("$path.$key", "$type has no \"$key\"; it was ignored", Severity.WARNING)
                }
            }
        }
        return when (type) {
            "text" -> {
                val text = json.optString("text")
                if (text.isBlank()) errors += JsonIssue("$path.text", "a text node needs text")
                TOKEN.findAll(text).forEach { match ->
                    val binding = match.groupValues[1]
                    if (!Bindings.isKnown(binding, allowState)) {
                        errors += JsonIssue("$path.text", "\"$binding\" is not a value this launcher can read")
                    }
                }
                UiNode.Text(
                    text = text,
                    size = json.optInt("size", 14).coerceIn(8, 96),
                    bold = json.optBoolean("bold", false),
                    mono = json.optBoolean("mono", false),
                    color = json.optString("color", "onSurface").takeIf { it in TEXT_COLORS } ?: "onSurface",
                    align = json.optString("align", "start").takeIf { it in ALIGNS } ?: "start",
                    maxLines = json.optInt("maxLines", 2).coerceIn(1, 4),
                    weight = weight,
                )
            }
            "icon" -> {
                val app = json.optString("app").trim()
                if (app.isBlank()) errors += JsonIssue("$path.app", "an icon needs the package it shows")
                UiNode.Icon(app = app, size = json.optInt("size", 28).coerceIn(12, 96), weight = weight)
            }
            "progress" -> {
                val bind = json.optString("bind").trim()
                if (bind !in Bindings.NUMERIC && !Bindings.isAggregate(bind)) {
                    errors += JsonIssue(
                        "$path.bind",
                        "a progress bar needs one of ${Bindings.NUMERIC.joinToString(", ")} " +
                            "or an aggregate over its own state, like percent.m.",
                    )
                }
                UiNode.Progress(
                    bind = bind,
                    max = json.optInt("max", 100).coerceIn(1, 1000),
                    height = json.optInt("height", 6).coerceIn(2, 32),
                    color = json.optString("color", "primary").takeIf { it in TEXT_COLORS } ?: "primary",
                    weight = if (weight == 0f) 1f else weight,
                )
            }
            "web" -> {
                val url = json.optString("url").trim()
                if (!url.startsWith("https://")) {
                    errors += JsonIssue("$path.url", "a web node needs an https url")
                }
                UiNode.WebText(
                    url = url,
                    label = json.optString("label"),
                    path = json.optString("path").trim(),
                    maxChars = json.optInt("maxChars", 120).coerceIn(20, 400),
                    size = json.optInt("size", 13).coerceIn(8, 48),
                    color = json.optString("color", "onSurfaceVariant").takeIf { it in TEXT_COLORS }
                        ?: "onSurfaceVariant",
                    weight = weight,
                )
            }
            "preview" -> UiNode.Preview(
                label = json.optString("label", "Tap to see the camera"),
                height = json.optInt("height", 180).coerceIn(80, 400),
                corner = json.optInt("corner", 12).coerceIn(0, 48),
                weight = weight,
            )
            "camera" -> {
                val key = json.optString("stateKey").trim().ifBlank { "camera" }
                UiNode.Camera(
                    stateKey = key,
                    label = json.optString("label", "Take a photo"),
                    height = json.optInt("height", 140).coerceIn(60, 400),
                    corner = json.optInt("corner", 12).coerceIn(0, 48),
                    weight = weight,
                )
            }
            "photo" -> {
                val key = json.optString("stateKey").trim().ifBlank { "photo" }
                UiNode.Photo(
                    stateKey = key,
                    label = json.optString("label", "Choose a photo"),
                    height = json.optInt("height", 140).coerceIn(60, 400),
                    corner = json.optInt("corner", 12).coerceIn(0, 48),
                    weight = weight,
                )
            }
            "badge" -> UiNode.Badge(
                text = json.optString("text"),
                tone = json.optString("tone", "muted").takeIf { it in TEXT_COLORS } ?: "muted",
            )
            "ring" -> UiNode.Ring(
                bind = json.optString("bind", "battery.level")
                    .takeIf { it in Bindings.NUMERIC || Bindings.isAggregate(it) } ?: "battery.level",
                size = json.optInt("size", 64).coerceIn(24, 160),
                color = json.optString("color", "primary").takeIf { it in TEXT_COLORS } ?: "primary",
            )
            "header" -> UiNode.Header(
                title = json.optString("title"),
                subtitle = json.optString("subtitle"),
                actionGlyph = json.optString("actionGlyph"),
                tap = parseActions(json.optJSONArray("tap"), "$path.tap", allowState, errors, warnings),
            )
            "divider" -> UiNode.Divider(
                json.optString("color", "outline").takeIf { it in TEXT_COLORS } ?: "outline",
            )
            "spacer" -> UiNode.Spacer(json.optInt("size", 8).coerceIn(0, 64))
            "box", "row", "column", "grid" -> {
                val childrenJson = json.optJSONArray("children")
                if (childrenJson == null || childrenJson.length() == 0) {
                    errors += JsonIssue("$path.children", "a $type needs children")
                    return UiNode.Spacer()
                }
                if (childrenJson.length() > MAX_CHILDREN) {
                    errors += JsonIssue("$path.children", "at most $MAX_CHILDREN children; this one has ${childrenJson.length()}")
                }
                val children = (0 until childrenJson.length()).mapNotNull { index ->
                    childrenJson.optJSONObject(index)?.let { child ->
                        parseNode(child, "$path.children[$index]", depth + 1, counter, allowState, errors, warnings)
                    }
                }
                val tap = parseActions(json.optJSONArray("tap"), "$path.tap", allowState, errors, warnings)
                when (type) {
                    "box" -> UiNode.Box(
                        children = children,
                        padding = json.optInt("padding", 0).coerceIn(0, 32),
                        background = json.optString("background", "none").takeIf { it in BACKGROUNDS } ?: "none",
                        corner = json.optInt("corner", 0).coerceIn(0, 40),
                        tap = tap,
                        weight = weight,
                        border = json.optBoolean("border", false),
                        borderColor = json.optString("borderColor", "outline")
                            .takeIf { it in TEXT_COLORS || it == "outline" } ?: "outline",
                        shadow = json.optInt("shadow", 0).coerceIn(0, 24),
                    )
                    "row" -> UiNode.Row(
                        children = children,
                        gap = json.optInt("gap", 8).coerceIn(0, 32),
                        align = json.optString("align", "center").takeIf { it in ALIGNS } ?: "center",
                        tap = tap,
                        weight = weight,
                        padding = json.optInt("padding", 0).coerceIn(0, 32),
                        background = json.optString("background", "none").takeIf { it in BACKGROUNDS } ?: "none",
                        corner = json.optInt("corner", 0).coerceIn(0, 40),
                    )
                    "column" -> UiNode.Column(
                        children = children,
                        gap = json.optInt("gap", 4).coerceIn(0, 32),
                        align = json.optString("align", "start").takeIf { it in ALIGNS } ?: "start",
                        tap = tap,
                        weight = weight,
                        padding = json.optInt("padding", 0).coerceIn(0, 32),
                        background = json.optString("background", "none").takeIf { it in BACKGROUNDS } ?: "none",
                        corner = json.optInt("corner", 0).coerceIn(0, 40),
                    )
                    else -> UiNode.Grid(
                        columns = json.optInt("columns", 2).coerceIn(1, 6),
                        children = children,
                        gap = json.optInt("gap", 6).coerceIn(0, 24),
                        weight = weight,
                    )
                }
            }
            else -> {
                errors += JsonIssue(
                    "$path.type",
                    "type must be one of text, icon, progress, ring, badge, header, divider, spacer, box, row, column, grid",
                )
                UiNode.Spacer()
            }
        }
    }

    private fun parseActions(
        array: JSONArray?,
        path: String,
        allowAppOnly: Boolean,
        errors: MutableList<JsonIssue>,
        warnings: MutableList<JsonIssue>,
    ): List<JsonAction> {
        if (array == null) return emptyList()
        val actions = ArrayList<JsonAction>()
        for (index in 0 until array.length()) {
            val at = "$path[$index]"
            val entry = array.optJSONObject(index)
            if (entry == null) {
                errors += JsonIssue(at, "an action must be an object")
                continue
            }
            val action = parseAction(entry, at, allowAppOnly, errors)
            if (action != null) actions += action
        }
        return actions
    }

    private fun parseAction(
        entry: JSONObject,
        path: String,
        allowAppOnly: Boolean,
        errors: MutableList<JsonIssue>,
    ): JsonAction? = when (val type = entry.optString("type")) {
        "launch" -> {
            val pkg = entry.optString("package").trim()
            if (pkg.isBlank()) errors += JsonIssue("$path.package", "a package is required")
            pkg.takeIf { it.isNotBlank() }?.let { JsonAction.Launch(it) }
        }
        "open" -> {
            val url = entry.optString("url").trim()
            if (!URL.matches(url)) errors += JsonIssue("$path.url", "a url must start with a scheme, like https://")
            url.takeIf { URL.matches(it) }?.let { JsonAction.Open(it) }
        }
        "settings" -> {
            val screen = entry.optString("screen").trim()
            if (screen !in SETTINGS_SCREENS) {
                errors += JsonIssue("$path.screen", "screen must be one of ${SETTINGS_SCREENS.joinToString(", ")}")
            }
            screen.takeIf { it in SETTINGS_SCREENS }?.let { JsonAction.OpenSettings(it) }
        }
        "theme" -> {
            val id = entry.optString("id").trim()
            if (id.isBlank()) errors += JsonIssue("$path.id", "a themeset id is required")
            id.takeIf { it.isNotBlank() }?.let { JsonAction.ApplyTheme(it) }
        }
        "setting" -> {
            val key = entry.optString("key").trim()
            if (key !in SETTING_KEYS) {
                errors += JsonIssue("$path.key", "key must be one of ${SETTING_KEYS.joinToString(", ")}")
            }
            val value = entry.opt("value")?.toString().orEmpty()
            key.takeIf { it in SETTING_KEYS }?.let { JsonAction.SetSetting(it, value) }
        }
        "toast" -> {
            val text = entry.optString("text").trim()
            if (text.isBlank()) errors += JsonIssue("$path.text", "a toast needs text")
            text.takeIf { it.isNotBlank() }?.let { JsonAction.Toast(it) }
        }
        "notify" -> {
            val title = entry.optString("title").trim()
            if (title.isBlank()) errors += JsonIssue("$path.title", "a notification needs a title")
            title.takeIf { it.isNotBlank() }?.let {
                JsonAction.Notify(it, entry.optString("body"))
            }
        }
        "vibrate" -> {
            val ms = entry.optInt("ms", 200).coerceIn(20, 2000)
            JsonAction.Vibrate(ms)
        }
        "flashlight" -> {
            val raw = entry.optString("on", "on").trim()
            val on = when (raw) {
                "on", "true" -> true
                "off", "false" -> false
                else -> {
                    errors += JsonIssue("$path.on", "on must be on or off")
                    null
                }
            }
            on?.let { JsonAction.Flashlight(it) }
        }
        "brightness" -> {
            val percent = entry.optInt("percent", 50)
            if (percent !in 0..100) {
                errors += JsonIssue("$path.percent", "percent must be 0-100")
            }
            JsonAction.Brightness(percent.coerceIn(0, 100))
        }
        "copy" -> {
            val text = entry.optString("text").trim()
            if (text.isBlank()) errors += JsonIssue("$path.text", "copy needs text")
            text.takeIf { it.isNotBlank() }?.let { JsonAction.Copy(it) }
        }
        "speak" -> {
            val text = entry.optString("text").trim()
            if (text.isBlank()) errors += JsonIssue("$path.text", "speak needs text")
            text.takeIf { it.isNotBlank() }?.let { JsonAction.Speak(it) }
        }
        "share" -> {
            val text = entry.optString("text").trim()
            if (text.isBlank()) errors += JsonIssue("$path.text", "share needs text")
            text.takeIf { it.isNotBlank() }?.let { JsonAction.Share(it) }
        }
        "media" -> {
            val transport = entry.optString("do").trim().ifBlank { "play-pause" }
            if (transport !in MEDIA_TRANSPORTS) {
                errors += JsonIssue("$path.do", "do must be one of " + MEDIA_TRANSPORTS.joinToString(", "))
            }
            transport.takeIf { it in MEDIA_TRANSPORTS }?.let { JsonAction.Media(it) }
        }
        "watch" -> JsonAction.WatchLocation(entry.optBoolean("on", true))
        "file" -> {
            if (!allowAppOnly) {
                errors += JsonIssue(path, "file only exists inside an app")
                null
            } else {
                JsonAction.ReadFile(entry.optString("key").trim().ifBlank { "file" })
            }
        }
        "biometric" -> {
            if (!allowAppOnly) {
                errors += JsonIssue(path, "biometric only exists inside an app")
                null
            } else {
                JsonAction.Biometric(entry.optString("key").trim().ifBlank { "unlocked" })
            }
        }
        "record" -> JsonAction.RecordAudio(entry.optBoolean("on", true))
        "listen" -> {
            if (!allowAppOnly) {
                errors += JsonIssue(path, "listen only exists inside an app")
                null
            } else {
                JsonAction.Listen(entry.optString("key").trim().ifBlank { "heard" })
            }
        }
        "schedule" -> {
            val minutes = entry.optInt("minutes", 15)
            if (minutes !in 1..10080) errors += JsonIssue("$path.minutes", "minutes must be 1-10080")
            JsonAction.Schedule(
                entry.optString("label").trim().ifBlank { "Reminder" },
                minutes.coerceIn(1, 10080),
            )
        }
        "post" -> {
            val url = entry.optString("url").trim()
            if (!url.startsWith("https://")) errors += JsonIssue("$path.url", "a post needs an https url")
            val body = entry.optString("body")
            url.takeIf { it.startsWith("https://") }?.let { JsonAction.Post(it, body) }
        }
        "paste" -> {
            if (!allowAppOnly) {
                errors += JsonIssue(path, "paste only exists inside an app")
                null
            } else {
                JsonAction.Paste(entry.optString("key").trim().ifBlank { "clipboard" })
            }
        }
        "clear" -> JsonAction.ClearNotifications
        "sms" -> {
            val number = entry.optString("number").trim()
            val text = entry.optString("text")
            if (number.isBlank()) errors += JsonIssue("$path.number", "a message needs a number")
            number.takeIf { it.isNotBlank() }?.let { JsonAction.Sms(it, text) }
        }
        "contact" -> {
            if (!allowAppOnly) {
                errors += JsonIssue(path, "contact only exists inside an app")
                null
            } else {
                val key = entry.optString("key").trim().ifBlank { "contact" }
                JsonAction.PickContact(key)
            }
        }
        "alarm" -> {
            val hour = entry.optInt("hour", -1)
            val minute = entry.optInt("minute", -1)
            if (hour !in 0..23 || minute !in 0..59) {
                errors += JsonIssue(path, "an alarm needs an hour 0-23 and a minute 0-59")
            }
            if (hour in 0..23 && minute in 0..59) {
                JsonAction.Alarm(hour, minute, entry.optString("label"))
            } else {
                null
            }
        }
        "state" -> {
            if (!allowAppOnly) {
                errors += JsonIssue(path, "state only exists inside an app")
                null
            } else {
                val key = entry.optString("key").trim()
                if (key.isBlank()) errors += JsonIssue("$path.key", "a state key is required")
                val toggle = entry.optJSONArray("toggle")
                when {
                    toggle != null && toggle.length() == 2 -> key.takeIf { it.isNotBlank() }?.let {
                        JsonAction.ToggleState(it, toggle.optString(0), toggle.optString(1))
                    }
                    toggle != null -> {
                        errors += JsonIssue("$path.toggle", "toggle takes two values: on, then off")
                        null
                    }
                    else -> key.takeIf { it.isNotBlank() }?.let {
                        JsonAction.SetState(it, entry.opt("value")?.toString().orEmpty())
                    }
                }
            }
        }
        "nav" -> {
            if (!allowAppOnly) {
                errors += JsonIssue(path, "nav only exists inside an app")
                null
            } else {
                val screen = entry.optString("screen").trim()
                if (screen.isBlank()) errors += JsonIssue("$path.screen", "a screen id is required")
                screen.takeIf { it.isNotBlank() }?.let { JsonAction.Navigate(it) }
            }
        }
        "close" -> if (!allowAppOnly) {
            errors += JsonIssue(path, "close only exists inside an app")
            null
        } else {
            JsonAction.Close
        }
        else -> {
            errors += JsonIssue(
                "$path.type",
                "type must be one of launch, open, settings, theme, setting, toast, notify" +
                    if (allowAppOnly) ", state, nav, close" else "",
            )
            null
        }
    }

    private fun fail(path: String, message: String) = JsonResult(
        model = null,
        errors = listOf(JsonIssue(path, message)),
        warnings = emptyList(),
    )

    /** The keys each node type owns. Anything else on that node is reported and ignored. */
    private val NODE_KEYS: Map<String, Set<String>> = mapOf(
        "text" to setOf("type", "text", "size", "bold", "mono", "color", "align", "maxLines", "weight"),
        "icon" to setOf("type", "app", "size", "weight"),
        "progress" to setOf("type", "bind", "max", "height", "color", "weight"),
        "badge" to setOf("type", "text", "tone"),
        "ring" to setOf("type", "bind", "size", "color"),
        "header" to setOf("type", "title", "subtitle", "actionGlyph", "tap"),
        "divider" to setOf("type", "color"),
        "spacer" to setOf("type", "size"),
        "box" to setOf(
            "type", "children", "padding", "background", "corner", "tap", "weight",
            "border", "borderColor", "shadow",
        ),
        "row" to setOf("type", "children", "gap", "align", "tap", "weight", "padding", "background", "corner"),
        "column" to setOf("type", "children", "gap", "align", "tap", "weight", "padding", "background", "corner"),
        "grid" to setOf("type", "children", "columns", "gap", "weight"),
    )

    private val ID = Patterns.ID
    private val HEX = Patterns.HEX
    private val URL = Patterns.URL
    private val TOKEN = Patterns.TOKEN
}

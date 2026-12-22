package app.uncomplace.filter

import org.json.JSONArray
import org.json.JSONObject

/**
 * What a per-app rule does when that app is in the foreground.
 */
enum class RuleMode {
    /** The filter is lifted while this app is in front. */
    IGNORE,

    /** The filter is forced on while this app is in front, even outside a schedule. */
    FORCE,
}

/** How a schedule works out its two ends. */
enum class ScheduleKind {
    /** Fixed clock times. */
    CLOCK,

    /** Minutes relative to sunrise and sunset at the phone's last known position. */
    SUN,
}

/**
 * When the veil draws the time and date.
 *
 * Screen Veil's own setting is the third one: the clock appears when the black screen is tapped
 * and goes again a few seconds later. Drawing it continuously on an OLED panel is a burn-in risk,
 * which is why it is not the default here either.
 */
enum class VeilClock {
    /** Always on, while the veil is up. */
    ALWAYS,

    /** On a tap, for a few seconds. */
    TAP,

    /** Never. */
    OFF,
}

/** One app's exception to the filter. */
data class AppRule(
    val packageName: String,
    val mode: RuleMode,
    val dimPercent: Int = FilterConfig.DEFAULT_DIM,
    val temperatureK: Int = FilterConfig.MAX_KELVIN,
)

/**
 * One window in which the filter is on.
 *
 * [startMinute] and [endMinute] are minutes from local midnight for [ScheduleKind.CLOCK], and
 * offsets in minutes from sunrise and sunset for [ScheduleKind.SUN] (negative = before).
 * [days] is a seven-bit mask, bit 0 Monday to bit 6 Sunday, so a weekday-only schedule is 0x1F.
 */
data class FilterSchedule(
    val id: String,
    val kind: ScheduleKind = ScheduleKind.CLOCK,
    val startMinute: Int = 22 * 60,
    val endMinute: Int = 7 * 60,
    val days: Int = FilterConfig.EVERY_DAY,
    val enabled: Boolean = true,
)

/** The black-screen veil, as Screen Veil has it: a clock, a timer and a deliberate unlock. */
data class VeilConfig(
    /** Minutes until the veil comes on by itself. Zero means no timer. */
    val sleepTimerMinutes: Int = 0,
    /** When the time and date are drawn on the veil. */
    val clock: VeilClock = VeilClock.TAP,
    /** Require the device lock before the veil lifts. */
    val requireUnlock: Boolean = true,
    /** A small button that stays on screen and turns the veil on with one tap. */
    val floatingButton: Boolean = false,
    /** A swipe up on the veil is the way out, the way Screen Veil 1.2.0 has it. */
    val swipeToUnlock: Boolean = true,
)

/**
 * Everything the screen filter is configured to do. Immutable: the store hands out a new copy on
 * every change, so the service and the settings page can never read a half-updated config.
 */
data class FilterConfig(
    /** Master switch. Off means nothing is drawn, whatever the schedules say. */
    val enabled: Boolean = false,
    /** Opacity of the black dimming layer, in percent of full black. */
    val dimPercent: Int = DEFAULT_DIM,
    /** Colour temperature of the tint layer. 6500 K is no tint at all. */
    val temperatureK: Int = MAX_KELVIN,
    /** Red light mode: a pure red tint, which no colour temperature can express. */
    val redLight: Boolean = false,
    /**
     * Any colour at all, as 0xRRGGBB, or null to let the temperature decide.
     *
     * Screen Filter takes any tint colour, by picker or by hex; a temperature can only walk the
     * blackbody line, so this is a separate layer value rather than a wider temperature range.
     */
    val customTint: Int? = null,
    /** How strongly [customTint] is laid over the screen, 0 to 100. */
    val tintPercent: Int = DEFAULT_TINT,
    /** Write the system brightness while the filter is on. Needs the write-settings permission. */
    val applyBrightness: Boolean = false,
    /** The value written to Settings.System.SCREEN_BRIGHTNESS, 1 to 255. */
    val brightnessLevel: Int = 90,
    /** Turning the filter off by shaking the phone. */
    val shakeToDisable: Boolean = true,
    /** The veil comes on when the proximity sensor says the phone is in a pocket. */
    val pocketMode: Boolean = false,
    /**
     * Dim the status bar, the shade and the keyboard too. A normal overlay is drawn under the
     * shade; only an accessibility overlay is drawn above it, so this one asks for Flow's
     * accessibility service and does nothing at all without it.
     */
    val dimShade: Boolean = false,
    /**
     * Set when the user switched the filter on outside a schedule. It holds the filter on until
     * the next schedule boundary, which clears it.
     */
    val manualOverride: Boolean = false,
    val rules: List<AppRule> = emptyList(),
    val schedules: List<FilterSchedule> = emptyList(),
    val veil: VeilConfig = VeilConfig(),
) {

    fun withDim(percent: Int): FilterConfig = copy(dimPercent = percent.coerceIn(MIN_DIM, MAX_DIM))

    fun withTemperature(kelvin: Int): FilterConfig = copy(
        temperatureK = kelvin.coerceIn(MIN_KELVIN, MAX_KELVIN),
        redLight = false,
        customTint = null,
    )

    fun withCustomTint(color: Int?): FilterConfig = copy(
        customTint = color?.and(0xFFFFFF),
        redLight = false,
    )

    /** True when the dim layer is at full black, which is the state the escape notes describe. */
    fun isFullBlack(): Boolean = dimPercent >= MAX_DIM

    companion object {
        const val MIN_DIM = 0

        /**
         * Full black is allowed: Screen Filter reaches pitch black and keeps a way back. The
         * overlay never takes touches, so the shade, the notification's own buttons and the
         * shake still work with it at 100, which is what makes 100 safe to offer.
         */
        const val MAX_DIM = 100
        const val DEFAULT_DIM = 35
        const val MIN_KELVIN = 1900
        const val MAX_KELVIN = 6500
        const val EVERY_DAY = 0x7F
        const val WEEKDAYS = 0x1F
        const val MIN_BRIGHTNESS = 1
        const val MAX_BRIGHTNESS = 255
        const val MIN_SLEEP_TIMER = 1
        const val MAX_SLEEP_TIMER = 120
        const val MIN_TINT = 0
        const val MAX_TINT = 100
        const val DEFAULT_TINT = 45

        /** One press of a dim button moves this many percent, so the notification is fine-grained. */
        const val DIM_STEP = 1
        /** The big step the notification's outer buttons take. The small one is [DIM_STEP]. */
        const val DIM_STEP_BIG = 10

        /** The value that goes in the JSON when nothing has been saved yet. */
        val Default = FilterConfig()
    }
}

/**
 * The config as JSON, because a launcher that reads themes as JSON should not keep its own
 * settings in an opaque blob. Unknown keys are ignored and missing keys take their defaults, so a
 * config written by an older build still loads.
 */
object FilterConfigCodec {

    fun encode(config: FilterConfig): String {
        val json = JSONObject()
        json.put("enabled", config.enabled)
        json.put("dimPercent", config.dimPercent)
        json.put("temperatureK", config.temperatureK)
        json.put("redLight", config.redLight)
        config.customTint?.let { json.put("customTint", it and 0xFFFFFF) }
        json.put("tintPercent", config.tintPercent)
        json.put("applyBrightness", config.applyBrightness)
        json.put("brightnessLevel", config.brightnessLevel)
        json.put("shakeToDisable", config.shakeToDisable)
        json.put("pocketMode", config.pocketMode)
        json.put("dimShade", config.dimShade)
        json.put("manualOverride", config.manualOverride)

        val rules = JSONArray()
        config.rules.forEach { rule ->
            rules.put(
                JSONObject()
                    .put("package", rule.packageName)
                    .put("mode", rule.mode.name)
                    .put("dimPercent", rule.dimPercent)
                    .put("temperatureK", rule.temperatureK),
            )
        }
        json.put("rules", rules)

        val schedules = JSONArray()
        config.schedules.forEach { schedule ->
            schedules.put(
                JSONObject()
                    .put("id", schedule.id)
                    .put("kind", schedule.kind.name)
                    .put("startMinute", schedule.startMinute)
                    .put("endMinute", schedule.endMinute)
                    .put("days", schedule.days)
                    .put("enabled", schedule.enabled),
            )
        }
        json.put("schedules", schedules)

        json.put(
            "veil",
            JSONObject()
                .put("sleepTimerMinutes", config.veil.sleepTimerMinutes)
                .put("clock", config.veil.clock.name)
                // Written as well as "clock" so a build from before this key still reads the
                // clock's on/off state instead of falling back to its own default.
                .put("showClock", config.veil.clock == VeilClock.ALWAYS)
                .put("requireUnlock", config.veil.requireUnlock)
                .put("floatingButton", config.veil.floatingButton)
                .put("swipeToUnlock", config.veil.swipeToUnlock),
        )
        return json.toString()
    }

    fun decode(raw: String?): FilterConfig {
        if (raw.isNullOrBlank()) return FilterConfig.Default
        val json = runCatching { JSONObject(raw) }.getOrNull() ?: return FilterConfig.Default
        val fallback = FilterConfig.Default

        val rules = mutableListOf<AppRule>()
        json.optJSONArray("rules")?.let { array ->
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val packageName = item.optString("package").takeIf { it.isNotBlank() } ?: continue
                val mode = runCatching { RuleMode.valueOf(item.optString("mode")) }
                    .getOrDefault(RuleMode.IGNORE)
                rules += AppRule(
                    packageName = packageName,
                    mode = mode,
                    dimPercent = item.optInt("dimPercent", fallback.dimPercent)
                        .coerceIn(FilterConfig.MIN_DIM, FilterConfig.MAX_DIM),
                    temperatureK = item.optInt("temperatureK", fallback.temperatureK)
                        .coerceIn(FilterConfig.MIN_KELVIN, FilterConfig.MAX_KELVIN),
                )
            }
        }

        val schedules = mutableListOf<FilterSchedule>()
        json.optJSONArray("schedules")?.let { array ->
            for (index in 0 until array.length()) {
                val item = array.optJSONObject(index) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: "schedule-$index"
                val kind = runCatching { ScheduleKind.valueOf(item.optString("kind")) }
                    .getOrDefault(ScheduleKind.CLOCK)
                schedules += FilterSchedule(
                    id = id,
                    kind = kind,
                    startMinute = item.optInt("startMinute", 22 * 60),
                    endMinute = item.optInt("endMinute", 7 * 60),
                    days = item.optInt("days", FilterConfig.EVERY_DAY) and FilterConfig.EVERY_DAY,
                    enabled = item.optBoolean("enabled", true),
                )
            }
        }

        val veilJson = json.optJSONObject("veil")
        // A config written before the clock had three states carries only "showClock"; it meant
        // always-on when true, so that is what it still means.
        val clock = veilJson?.optString("clock")?.takeIf { it.isNotBlank() }
            ?.let { name -> runCatching { VeilClock.valueOf(name) }.getOrNull() }
            ?: if (veilJson?.optBoolean("showClock", true) == false) VeilClock.OFF else VeilClock.ALWAYS
        val veil = VeilConfig(
            sleepTimerMinutes = (veilJson?.optInt("sleepTimerMinutes", 0) ?: 0)
                .coerceIn(0, FilterConfig.MAX_SLEEP_TIMER),
            clock = clock,
            requireUnlock = veilJson?.optBoolean("requireUnlock", true) ?: true,
            floatingButton = veilJson?.optBoolean("floatingButton", false) ?: false,
            swipeToUnlock = veilJson?.optBoolean("swipeToUnlock", true) ?: true,
        )

        val customTint = if (json.has("customTint") && !json.isNull("customTint")) {
            json.optInt("customTint") and 0xFFFFFF
        } else {
            null
        }

        return FilterConfig(
            enabled = json.optBoolean("enabled", fallback.enabled),
            dimPercent = json.optInt("dimPercent", fallback.dimPercent)
                .coerceIn(FilterConfig.MIN_DIM, FilterConfig.MAX_DIM),
            temperatureK = json.optInt("temperatureK", fallback.temperatureK)
                .coerceIn(FilterConfig.MIN_KELVIN, FilterConfig.MAX_KELVIN),
            redLight = json.optBoolean("redLight", fallback.redLight),
            customTint = customTint,
            tintPercent = json.optInt("tintPercent", fallback.tintPercent)
                .coerceIn(FilterConfig.MIN_TINT, FilterConfig.MAX_TINT),
            applyBrightness = json.optBoolean("applyBrightness", fallback.applyBrightness),
            brightnessLevel = json.optInt("brightnessLevel", fallback.brightnessLevel)
                .coerceIn(FilterConfig.MIN_BRIGHTNESS, FilterConfig.MAX_BRIGHTNESS),
            shakeToDisable = json.optBoolean("shakeToDisable", fallback.shakeToDisable),
            pocketMode = json.optBoolean("pocketMode", fallback.pocketMode),
            dimShade = json.optBoolean("dimShade", fallback.dimShade),
            manualOverride = json.optBoolean("manualOverride", fallback.manualOverride),
            rules = rules,
            schedules = schedules,
            veil = veil,
        )
    }
}

/**
 * A tint colour typed as hex, which is how Screen Filter lets a colour be set exactly.
 *
 * Accepts what people actually type: "#3A7BD5", "3a7bd5", and the three-digit "#39F" form.
 */
object TintHex {

    /** The colour as 0xRRGGBB, or null when the text is not a colour. */
    fun parse(text: String): Int? {
        val cleaned = text.trim().removePrefix("#")
        if (cleaned.length != 6 && cleaned.length != 3) return null
        if (!cleaned.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        val expanded = if (cleaned.length == 3) {
            cleaned.map { "$it$it" }.joinToString("")
        } else {
            cleaned
        }
        return expanded.toIntOrNull(16)?.and(0xFFFFFF)
    }

    /** The colour the way the field shows it, "#RRGGBB". */
    fun format(color: Int): String = String.format(java.util.Locale.US, "#%06X", color and 0xFFFFFF)
}

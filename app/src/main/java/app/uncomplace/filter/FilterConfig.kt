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
    /** Draw the time and date on the veil, so the phone can still be used as a clock. */
    val showClock: Boolean = true,
    /** Require the device lock before the veil lifts. */
    val requireUnlock: Boolean = true,
    /** A small button that stays on screen and turns the veil on with one tap. */
    val floatingButton: Boolean = false,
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
    /** Write the system brightness while the filter is on. Needs the write-settings permission. */
    val applyBrightness: Boolean = false,
    /** The value written to Settings.System.SCREEN_BRIGHTNESS, 1 to 255. */
    val brightnessLevel: Int = 90,
    /** Turning the filter off by shaking the phone. */
    val shakeToDisable: Boolean = true,
    /** The veil comes on when the proximity sensor says the phone is in a pocket. */
    val pocketMode: Boolean = false,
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

    fun withTemperature(kelvin: Int): FilterConfig =
        copy(temperatureK = kelvin.coerceIn(MIN_KELVIN, MAX_KELVIN), redLight = false)

    /** The highest dim is deliberately not 100: a fully black overlay would hide the screen. */
    companion object {
        const val MIN_DIM = 0
        const val MAX_DIM = 90
        const val DEFAULT_DIM = 35
        const val MIN_KELVIN = 1900
        const val MAX_KELVIN = 6500
        const val EVERY_DAY = 0x7F
        const val WEEKDAYS = 0x1F
        const val MIN_BRIGHTNESS = 1
        const val MAX_BRIGHTNESS = 255
        const val MIN_SLEEP_TIMER = 1
        const val MAX_SLEEP_TIMER = 120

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
        json.put("applyBrightness", config.applyBrightness)
        json.put("brightnessLevel", config.brightnessLevel)
        json.put("shakeToDisable", config.shakeToDisable)
        json.put("pocketMode", config.pocketMode)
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
                .put("showClock", config.veil.showClock)
                .put("requireUnlock", config.veil.requireUnlock)
                .put("floatingButton", config.veil.floatingButton),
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
        val veil = VeilConfig(
            sleepTimerMinutes = (veilJson?.optInt("sleepTimerMinutes", 0) ?: 0)
                .coerceIn(0, FilterConfig.MAX_SLEEP_TIMER),
            showClock = veilJson?.optBoolean("showClock", true) ?: true,
            requireUnlock = veilJson?.optBoolean("requireUnlock", true) ?: true,
            floatingButton = veilJson?.optBoolean("floatingButton", false) ?: false,
        )

        return FilterConfig(
            enabled = json.optBoolean("enabled", fallback.enabled),
            dimPercent = json.optInt("dimPercent", fallback.dimPercent)
                .coerceIn(FilterConfig.MIN_DIM, FilterConfig.MAX_DIM),
            temperatureK = json.optInt("temperatureK", fallback.temperatureK)
                .coerceIn(FilterConfig.MIN_KELVIN, FilterConfig.MAX_KELVIN),
            redLight = json.optBoolean("redLight", fallback.redLight),
            applyBrightness = json.optBoolean("applyBrightness", fallback.applyBrightness),
            brightnessLevel = json.optInt("brightnessLevel", fallback.brightnessLevel)
                .coerceIn(FilterConfig.MIN_BRIGHTNESS, FilterConfig.MAX_BRIGHTNESS),
            shakeToDisable = json.optBoolean("shakeToDisable", fallback.shakeToDisable),
            pocketMode = json.optBoolean("pocketMode", fallback.pocketMode),
            manualOverride = json.optBoolean("manualOverride", fallback.manualOverride),
            rules = rules,
            schedules = schedules,
            veil = veil,
        )
    }
}

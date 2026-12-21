package app.uncomplace.filter

import java.time.DayOfWeek
import java.time.LocalDateTime

/**
 * Works out whether a schedule is inside its window right now.
 *
 * Everything here is a pure function of the schedule, the clock and the sun, so the whole rule
 * set can be tested at any hour of any day without touching a device.
 */
object ScheduleEngine {

    /** Where a schedule starts, in minutes from local midnight, or null when the sun is unknown. */
    fun startMinute(schedule: FilterSchedule, sun: SunTimes?): Int? =
        when (schedule.kind) {
            ScheduleKind.CLOCK -> normalize(schedule.startMinute)
            ScheduleKind.SUN -> sun?.sunriseMinute?.let { normalize(it + schedule.startMinute) }
        }

    /** Where a schedule ends, in minutes from local midnight, or null when the sun is unknown. */
    fun endMinute(schedule: FilterSchedule, sun: SunTimes?): Int? =
        when (schedule.kind) {
            ScheduleKind.CLOCK -> normalize(schedule.endMinute)
            ScheduleKind.SUN -> sun?.sunsetMinute?.let { normalize(it + schedule.endMinute) }
        }

    fun isActive(schedule: FilterSchedule, at: LocalDateTime, sun: SunTimes?): Boolean {
        if (!schedule.enabled) return false
        val start = startMinute(schedule, sun) ?: return false
        val end = endMinute(schedule, sun) ?: return false
        val now = at.hour * 60 + at.minute

        // A window whose two ends are the same minute covers the whole day.
        if (start == end) return dayEnabled(schedule.days, at.dayOfWeek)

        return if (start < end) {
            dayEnabled(schedule.days, at.dayOfWeek) && now >= start && now < end
        } else {
            // The window runs over midnight, so the early hours belong to the day it started.
            val startedToday = dayEnabled(schedule.days, at.dayOfWeek) && now >= start
            val startedYesterday =
                dayEnabled(schedule.days, at.dayOfWeek.minus(1)) && now < end
            startedToday || startedYesterday
        }
    }

    /** The first enabled schedule that is inside its window, or null when none is. */
    fun activeSchedule(
        schedules: List<FilterSchedule>,
        at: LocalDateTime,
        sun: SunTimes?,
    ): FilterSchedule? = schedules.firstOrNull { isActive(it, at, sun) }

    fun dayEnabled(days: Int, day: DayOfWeek): Boolean =
        (days shr (day.value - 1)) and 1 == 1

    /** True when at least one schedule is switched on, so schedules decide the filter's hours. */
    fun hasEnabledSchedule(schedules: List<FilterSchedule>): Boolean =
        schedules.any { it.enabled }

    private fun normalize(minute: Int): Int = ((minute % 1440) + 1440) % 1440
}

/** Why the filter is in the state it is in, so the UI can say something true. */
enum class FilterReason { OFF, MANUAL, SCHEDULE, APP_FORCE, APP_IGNORE }

/** What the overlay should be drawing right now. */
data class ActiveFilter(
    val active: Boolean,
    val dimPercent: Int,
    val temperatureK: Int,
    val redLight: Boolean,
    val reason: FilterReason,
) {
    companion object {
        val Off = ActiveFilter(false, 0, FilterConfig.MAX_KELVIN, false, FilterReason.OFF)
    }
}

/**
 * Resolves the config, the schedules, the foreground app and the clock into one answer: what the
 * overlay draws. Rules beat schedules, and the master switch beats both.
 */
object AppRuleEngine {

    fun effective(
        config: FilterConfig,
        foregroundPackage: String?,
        at: LocalDateTime,
        sun: SunTimes?,
    ): ActiveFilter {
        val rule = foregroundPackage?.let { packageName ->
            config.rules.firstOrNull { it.packageName == packageName }
        }

        when (rule?.mode) {
            RuleMode.IGNORE -> return ActiveFilter(
                active = false,
                dimPercent = 0,
                temperatureK = config.temperatureK,
                redLight = config.redLight,
                reason = FilterReason.APP_IGNORE,
            )

            RuleMode.FORCE -> return ActiveFilter(
                active = true,
                dimPercent = rule.dimPercent,
                temperatureK = rule.temperatureK,
                redLight = false,
                reason = FilterReason.APP_FORCE,
            )

            null -> Unit
        }

        if (!config.enabled) return ActiveFilter.Off

        val schedules = config.schedules.filter { it.enabled }
        val on = when {
            schedules.isEmpty() -> true
            ScheduleEngine.activeSchedule(schedules, at, sun) != null -> true
            config.manualOverride -> true
            else -> false
        }
        if (!on) return ActiveFilter.Off

        val reason = if (schedules.isEmpty() || config.manualOverride) {
            FilterReason.MANUAL
        } else {
            FilterReason.SCHEDULE
        }
        return ActiveFilter(
            active = config.dimPercent > 0 || ColorTemperature.tintAmount(config) > 0.0,
            dimPercent = config.dimPercent,
            temperatureK = config.temperatureK,
            redLight = config.redLight,
            reason = reason,
        )
    }
}

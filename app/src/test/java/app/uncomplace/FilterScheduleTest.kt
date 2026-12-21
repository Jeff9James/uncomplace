package app.uncomplace

import app.uncomplace.filter.AppRule
import app.uncomplace.filter.AppRuleEngine
import app.uncomplace.filter.FilterConfig
import app.uncomplace.filter.FilterConfigCodec
import app.uncomplace.filter.FilterReason
import app.uncomplace.filter.FilterSchedule
import app.uncomplace.filter.RuleMode
import app.uncomplace.filter.ScheduleEngine
import app.uncomplace.filter.ScheduleKind
import app.uncomplace.filter.SunTimes
import java.time.DayOfWeek
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The rules that decide whether the filter is on: a clock window, a sun window, the days each
 * one covers, and the per-app exceptions that beat both.
 */
class FilterScheduleTest {

    private val sun = SunTimes(sunriseMinute = 6 * 60, sunsetMinute = 18 * 60)

    @Test
    fun `a night window is inside itself after dark and outside it at noon`() {
        val schedule = FilterSchedule(id = "night", startMinute = 22 * 60, endMinute = 7 * 60)
        assertTrue(ScheduleEngine.isActive(schedule, at(23, 30), sun))
        assertTrue(ScheduleEngine.isActive(schedule, at(3, 0), sun))
        assertFalse(ScheduleEngine.isActive(schedule, at(12, 0), sun))
        assertFalse(ScheduleEngine.isActive(schedule, at(7, 0), sun))
    }

    @Test
    fun `a window that runs past midnight belongs to the day it started`() {
        // Friday only, 22:00 to 07:00: Saturday at 03:00 is still Friday night.
        val fridayOnly = FilterSchedule(
            id = "friday",
            startMinute = 22 * 60,
            endMinute = 7 * 60,
            days = 1 shl (DayOfWeek.FRIDAY.value - 1),
        )
        assertTrue(ScheduleEngine.isActive(fridayOnly, at(23, 0, DayOfWeek.FRIDAY), sun))
        assertTrue(ScheduleEngine.isActive(fridayOnly, at(3, 0, DayOfWeek.SATURDAY), sun))
        assertFalse(ScheduleEngine.isActive(fridayOnly, at(23, 0, DayOfWeek.SATURDAY), sun))
        assertFalse(ScheduleEngine.isActive(fridayOnly, at(3, 0, DayOfWeek.FRIDAY), sun))
    }

    @Test
    fun `a sun window follows sunrise and sunset`() {
        val dusk = FilterSchedule(
            id = "dusk",
            kind = ScheduleKind.SUN,
            startMinute = -30,
            endMinute = 120,
        )
        // 30 minutes before a 06:00 sunrise, to two hours after an 18:00 sunset.
        assertTrue(ScheduleEngine.isActive(dusk, at(5, 45), sun))
        assertFalse(ScheduleEngine.isActive(dusk, at(5, 0), sun))
        assertTrue(ScheduleEngine.isActive(dusk, at(19, 0), sun))
        assertFalse(ScheduleEngine.isActive(dusk, at(21, 0), sun))
    }

    @Test
    fun `a sun window cannot resolve without sun times`() {
        val dusk = FilterSchedule(id = "dusk", kind = ScheduleKind.SUN)
        assertNull(ScheduleEngine.startMinute(dusk, null))
        assertFalse(ScheduleEngine.isActive(dusk, at(20, 0), null))
    }

    @Test
    fun `a disabled schedule never runs`() {
        val schedule = FilterSchedule(id = "off", enabled = false, startMinute = 0, endMinute = 0)
        assertFalse(ScheduleEngine.isActive(schedule, at(12, 0), sun))
        assertFalse(ScheduleEngine.hasEnabledSchedule(listOf(schedule)))
    }

    @Test
    fun `the master switch beats everything`() {
        val config = FilterConfig(enabled = false, dimPercent = 40)
        val active = AppRuleEngine.effective(config, null, at(23, 0), sun)
        assertFalse(active.active)
        assertEquals(FilterReason.OFF, active.reason)
    }

    @Test
    fun `with no schedule the filter is on whenever it is enabled`() {
        val config = FilterConfig(enabled = true, dimPercent = 40)
        val active = AppRuleEngine.effective(config, null, at(12, 0), sun)
        assertTrue(active.active)
        assertEquals(FilterReason.MANUAL, active.reason)
        assertEquals(40, active.dimPercent)
    }

    @Test
    fun `a schedule holds the filter off outside its window`() {
        val config = FilterConfig(
            enabled = true,
            dimPercent = 40,
            schedules = listOf(FilterSchedule(id = "night", startMinute = 22 * 60, endMinute = 7 * 60)),
        )
        assertFalse(AppRuleEngine.effective(config, null, at(12, 0), sun).active)
        assertTrue(AppRuleEngine.effective(config, null, at(23, 0), sun).active)
        assertEquals(
            FilterReason.SCHEDULE,
            AppRuleEngine.effective(config, null, at(23, 0), sun).reason,
        )
    }

    @Test
    fun `a manual switch-on outside a schedule holds until the boundary`() {
        val config = FilterConfig(
            enabled = true,
            manualOverride = true,
            dimPercent = 40,
            schedules = listOf(FilterSchedule(id = "night", startMinute = 22 * 60, endMinute = 7 * 60)),
        )
        val active = AppRuleEngine.effective(config, null, at(12, 0), sun)
        assertTrue(active.active)
        assertEquals(FilterReason.MANUAL, active.reason)
    }

    @Test
    fun `an ignore rule lifts the filter for that app only`() {
        val config = FilterConfig(
            enabled = true,
            dimPercent = 40,
            rules = listOf(AppRule("com.example.camera", RuleMode.IGNORE)),
        )
        val inCamera = AppRuleEngine.effective(config, "com.example.camera", at(23, 0), sun)
        assertFalse(inCamera.active)
        assertEquals(FilterReason.APP_IGNORE, inCamera.reason)
        assertTrue(AppRuleEngine.effective(config, "com.example.other", at(23, 0), sun).active)
    }

    @Test
    fun `a force rule turns the filter on outside its schedule`() {
        val config = FilterConfig(
            enabled = true,
            dimPercent = 40,
            schedules = listOf(FilterSchedule(id = "night", startMinute = 22 * 60, endMinute = 7 * 60)),
            rules = listOf(AppRule("com.example.reader", RuleMode.FORCE, dimPercent = 20, temperatureK = 3000)),
        )
        val active = AppRuleEngine.effective(config, "com.example.reader", at(12, 0), sun)
        assertTrue(active.active)
        assertEquals(FilterReason.APP_FORCE, active.reason)
        assertEquals(20, active.dimPercent)
        assertEquals(3000, active.temperatureK)
    }

    private fun at(hour: Int, minute: Int, day: DayOfWeek = DayOfWeek.MONDAY): LocalDateTime =
        LocalDateTime.of(2026, 6, 15, hour, minute).let { date ->
            // 2026-06-15 is a Monday, so the weekday is shifted from it.
            date.plusDays((day.value - DayOfWeek.MONDAY.value).toLong())
        }
}

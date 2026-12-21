package app.uncomplace

import app.uncomplace.rules.ActionType
import app.uncomplace.rules.Clock
import app.uncomplace.rules.DeviceState
import app.uncomplace.rules.Engine
import app.uncomplace.rules.NotificationEvent
import app.uncomplace.rules.QuickRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The first rule anyone writes: mute one app for ten minutes. It has to be that app only, it has
 * to mute, and it has to switch itself off when the ten minutes are up rather than sitting there
 * muting that app forever.
 */
class QuickRulesTest {

    private val now = 1_700_000_000_000L
    private val clock = Clock(now = now, minuteOfDay = 12 * 60, dayOfWeek = 3)

    private fun event(packageName: String) = NotificationEvent(
        packageName = packageName,
        appLabel = "Some app",
        id = 1,
        title = "hello",
        text = "there",
    )

    @Test
    fun `it is on now and off after the window`() {
        val rule = QuickRules.muteApp("com.example.noisy", "Noisy", 10, now)
        assertTrue(rule.isOn(now))
        assertTrue(rule.isOn(now + 9 * 60_000L))
        assertFalse(rule.isOn(now + 10 * 60_000L))
        assertFalse(rule.isOn(now + 60 * 60_000L))
    }

    @Test
    fun `it names the app and the window from the values it was given`() {
        val rule = QuickRules.muteApp("com.example.noisy", "Noisy", 10, now)
        assertEquals("Mute Noisy for 10 minutes", rule.name)
        assertEquals(listOf("com.example.noisy"), rule.conditions.packages)
        assertEquals(listOf(ActionType.Mute), rule.actions.map { it.type })
    }

    @Test
    fun `it mutes that app and nothing else`() {
        val rule = QuickRules.muteApp("com.example.noisy", "Noisy", 10, now)
        val muted = Engine.evaluate(event("com.example.noisy"), listOf(rule), clock, DeviceState())
        assertEquals(ActionType.Mute, muted.decisions.single().action.type)

        val other = Engine.evaluate(event("com.example.quiet"), listOf(rule), clock, DeviceState())
        assertTrue(other.decisions.isEmpty())
    }

    @Test
    fun `the same app twice is one rule`() {
        val first = QuickRules.muteApp("com.example.noisy", "Noisy", 10, now)
        val second = QuickRules.muteApp("com.example.noisy", "Noisy", 10, now + 60_000L)
        assertEquals(first.id, second.id)
        assertTrue(second.expiresAt!! > first.expiresAt!!)
    }

    @Test
    fun `it stops firing when the window is over`() {
        val rule = QuickRules.muteApp("com.example.noisy", "Noisy", 10, now)
        val later = Clock(now + 11 * 60_000L, 12 * 60, 3)
        val result = Engine.evaluate(event("com.example.noisy"), listOf(rule), later, DeviceState())
        assertTrue(result.decisions.isEmpty())
        assertTrue(result.skipped.any { it.why.contains("off") })
    }
}

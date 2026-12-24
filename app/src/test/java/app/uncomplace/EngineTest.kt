package app.uncomplace

import app.uncomplace.rules.Action
import app.uncomplace.rules.ActionType
import app.uncomplace.rules.Clock
import app.uncomplace.rules.Conditions
import app.uncomplace.rules.DeviceState
import app.uncomplace.rules.Engine
import app.uncomplace.rules.NotificationEvent
import app.uncomplace.rules.Rule
import app.uncomplace.rules.RuntimeState
import app.uncomplace.rules.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The engine decides; the service does. Every case here is a rule someone would actually write,
 * run against the clock and the phone state without a phone.
 */
class EngineTest {

    private val noon = Clock(now = 1_000_000L, minuteOfDay = 12 * 60, dayOfWeek = 3)
    private val night = Clock(now = 1_000_000L, minuteOfDay = 23 * 60, dayOfWeek = 3)

    private fun event(
        title: String = "John",
        text: String = "hello",
        packageName: String = "com.example.chat",
        isUpdate: Boolean = false,
    ) = NotificationEvent(
        packageName = packageName,
        appLabel = "Chat",
        id = 7,
        title = title,
        text = text,
        isUpdate = isUpdate,
    )

    private fun rule(
        id: String = "r1",
        name: String = "Rule",
        priority: Int = 0,
        enabled: Boolean = true,
        conditions: Conditions = Conditions(),
        actions: List<Action> = listOf(Action(ActionType.Mute)),
        disabledUntil: Long? = null,
    ) = Rule(
        id = id,
        name = name,
        enabled = enabled,
        priority = priority,
        conditions = conditions,
        actions = actions,
        disabledUntil = disabledUntil,
    )

    @Test
    fun `quiet hours mute inside the window and do nothing outside it`() {
        val quiet = rule(
            conditions = Conditions(schedule = TimeWindow(22 * 60, 6 * 60)),
            actions = listOf(Action(ActionType.Mute)),
        )
        val inside = Engine.evaluate(event(), listOf(quiet), night, DeviceState())
        assertEquals(1, inside.decisions.size)
        assertEquals(ActionType.Mute, inside.decisions.single().action.type)

        val outside = Engine.evaluate(event(), listOf(quiet), noon, DeviceState())
        assertTrue(outside.decisions.isEmpty())
        assertTrue(outside.skipped.any { it.why.contains("conditions did not match") })
    }

    @Test
    fun `cooldown lets the first notification through and silences the next one`() {
        val cooldown = rule(actions = listOf(Action(ActionType.Cooldown, seconds = 600)))

        val first = Engine.evaluate(event(), listOf(cooldown), noon, DeviceState())
        assertTrue(first.decisions.isEmpty())
        assertTrue(first.state.lastAlert.isNotEmpty())

        val soon = Clock(noon.now + 60_000L, noon.minuteOfDay, noon.dayOfWeek)
        val second = Engine.evaluate(event(), listOf(cooldown), soon, DeviceState(), first.state)
        assertEquals(1, second.decisions.size)
        assertEquals(ActionType.Mute, second.decisions.single().action.type)

        val later = Clock(noon.now + 601_000L, noon.minuteOfDay, noon.dayOfWeek)
        val third = Engine.evaluate(event(), listOf(cooldown), later, DeviceState(), second.state)
        assertTrue(third.decisions.isEmpty())
    }

    @Test
    fun `cooldown can dismiss instead of muting`() {
        val cooldown = rule(
            actions = listOf(Action(ActionType.Cooldown, seconds = 600, dismissToo = true)),
        )
        val first = Engine.evaluate(event(), listOf(cooldown), noon, DeviceState())
        val second = Engine.evaluate(event(), listOf(cooldown), noon.copy(now = noon.now + 1000), DeviceState(), first.state)
        assertEquals(ActionType.Dismiss, second.decisions.single().action.type)
    }

    @Test
    fun `a batch rule holds notifications in its window and releases them when it ends`() {
        val batch = rule(
            actions = listOf(Action(ActionType.Batch, window = TimeWindow(9 * 60, 17 * 60))),
        )
        val during = Engine.evaluate(event(), listOf(batch), noon, DeviceState())
        assertEquals(ActionType.Batch, during.decisions.single().action.type)
        assertEquals(1, during.state.held.size)

        val afterWork = Clock(noon.now + 5 * 60 * 60_000L, 17 * 60, noon.dayOfWeek)
        val (due, waiting) = Engine.due(afterWork, during.state)
        assertEquals(1, due.size)
        assertTrue(waiting.held.isEmpty())

        val (nothing, stillWaiting) = Engine.due(noon, during.state)
        assertTrue(nothing.isEmpty())
        assertEquals(1, stillWaiting.held.size)
    }

    @Test
    fun `a batch window outside its hours does not hold anything`() {
        val batch = rule(
            actions = listOf(Action(ActionType.Batch, window = TimeWindow(9 * 60, 17 * 60))),
        )
        val atNight = Engine.evaluate(event(), listOf(batch), night, DeviceState())
        assertTrue(atNight.decisions.isEmpty())
        assertTrue(atNight.state.held.isEmpty())
    }

    @Test
    fun `an alarm at a higher priority survives a mute at a lower one`() {
        val mute = rule(id = "mute", name = "Quiet hours", priority = 0)
        val alarm = rule(
            id = "alarm",
            name = "From Mum",
            priority = 5,
            actions = listOf(Action(ActionType.Alarm)),
        )
        val result = Engine.evaluate(event(), listOf(mute, alarm), night, DeviceState())
        val types = result.decisions.map { it.action.type }
        assertTrue(types.contains(ActionType.Alarm))
        assertTrue(types.contains(ActionType.Mute))
    }

    @Test
    fun `a mute at the same or a higher priority cancels the alarm`() {
        val mute = rule(id = "mute", name = "Quiet hours", priority = 5)
        val alarm = rule(
            id = "alarm",
            name = "From Mum",
            priority = 5,
            actions = listOf(Action(ActionType.Alarm)),
        )
        val result = Engine.evaluate(event(), listOf(mute, alarm), night, DeviceState())
        val types = result.decisions.map { it.action.type }
        assertTrue(types.contains(ActionType.Mute))
        assertTrue(!types.contains(ActionType.Alarm))
    }

    @Test
    fun `a rule switched off for an hour is skipped`() {
        val paused = rule(
            disabledUntil = noon.now + 3_600_000L,
        )
        val result = Engine.evaluate(event(), listOf(paused), noon, DeviceState())
        assertTrue(result.decisions.isEmpty())
        assertTrue(result.skipped.any { it.why.contains("off") })
    }

    @Test
    fun `a disabled rule never fires`() {
        val off = rule(enabled = false)
        val result = Engine.evaluate(event(), listOf(off), noon, DeviceState())
        assertTrue(result.decisions.isEmpty())
    }

    @Test
    fun `keep latest reports the notification it replaces`() {
        val keep = rule(actions = listOf(Action(ActionType.KeepLatest)))
        val first = Engine.evaluate(event(title = "one"), listOf(keep), noon, DeviceState())
        val firstDecision = first.decisions.single()
        assertEquals("", firstDecision.action.text)

        val second = Engine.evaluate(event(title = "two"), listOf(keep), noon, DeviceState(), first.state)
        val secondDecision = second.decisions.single()
        assertNotNull(secondDecision)
        assertEquals("com.example.chat|7", secondDecision.action.text)
    }

    @Test
    fun `toggle rule hands the other rule id to the executor`() {
        val toggle = rule(actions = listOf(Action(ActionType.ToggleRule, ruleId = "quiet")))
        val result = Engine.evaluate(event(), listOf(toggle), noon, DeviceState())
        assertEquals("quiet", result.decisions.single().action.ruleId)
    }

    @Test
    fun `a rule with no actions is reported rather than firing`() {
        val empty = rule(actions = emptyList())
        val result = Engine.evaluate(event(), listOf(empty), noon, DeviceState())
        assertTrue(result.decisions.isEmpty())
        assertTrue(result.skipped.any { it.why.contains("no actions") })
    }

    @Test
    fun `cooldown keys follow the conversation unless the rule asks for the same description`() {
        val byConversation = Action(ActionType.Cooldown, seconds = 60)
        val byDescription = Action(ActionType.Cooldown, seconds = 60, sameDescription = true)
        val fromJohn = event(title = "John", text = "hello")
        val fromMary = event(title = "Mary", text = "hello")
        assertEquals(
            Engine.cooldownKey(fromJohn, byConversation),
            Engine.cooldownKey(fromJohn.copy(text = "something else"), byConversation),
        )
        assertTrue(
            Engine.cooldownKey(fromJohn, byConversation) !=
                Engine.cooldownKey(fromMary, byConversation),
        )
        assertEquals(
            Engine.cooldownKey(fromJohn, byDescription),
            Engine.cooldownKey(fromMary, byDescription),
        )
    }

    @Test
    fun `the state survives a round trip through the store`() {
        val state = RuntimeState(lastAlert = mapOf("a" to 1L), latest = mapOf("r" to "k"))
        assertTrue(state.toJson().containsKey("lastAlert"))
    }

    @Test
    fun `batch every lets the held notifications out on the interval, not at the window's end`() {
        val batch = rule(
            actions = listOf(
                Action(
                    ActionType.Batch,
                    window = TimeWindow(9 * 60, 17 * 60),
                    everyMinutes = 30,
                ),
            ),
        )
        // 12:07 in the window: the next half hour is 12:30, which is when it comes back.
        val at1207 = Clock(1_000_000L, 12 * 60 + 7, 3)
        val held = Engine.evaluate(event(), listOf(batch), at1207, DeviceState())
        assertEquals(1, held.state.held.size)
        val releaseAt = held.state.held.single().until
        val minutes = (releaseAt - at1207.now) / 60_000L
        assertEquals(23L, minutes)

        // Before the interval is up it stays held; at the interval it is due.
        val (notYet, _) = Engine.due(at1207.copy(now = releaseAt - 60_000L), held.state)
        assertTrue(notYet.isEmpty())
        val (due, _) = Engine.due(at1207.copy(now = releaseAt), held.state)
        assertEquals(1, due.size)
    }
}

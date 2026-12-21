package app.uncomplace

import app.uncomplace.rules.Action
import app.uncomplace.rules.ActionType
import app.uncomplace.rules.Clock
import app.uncomplace.rules.Conditions
import app.uncomplace.rules.DeviceState
import app.uncomplace.rules.Engine
import app.uncomplace.rules.Held
import app.uncomplace.rules.NotificationEvent
import app.uncomplace.rules.Rule
import app.uncomplace.rules.Summary
import app.uncomplace.rules.TimeWindow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The summary has to say only what was held: the count is the notifications, the lines are their
 * own titles, and a group is the app's own group. A summary that counts something it did not hold
 * is a number on screen that is not real data.
 */
class SummaryTest {

    private fun event(
        title: String,
        text: String = "",
        packageName: String = "com.example.news",
        appLabel: String = "News",
        groupKey: String = "",
    ) = NotificationEvent(
        packageName = packageName,
        appLabel = appLabel,
        id = title.hashCode(),
        title = title,
        text = text,
        groupKey = groupKey,
    )

    @Test
    fun `the title counts what was held and nothing else`() {
        assertEquals("News: 1 notification", Summary.title("News", 1))
        assertEquals("News: 4 notifications", Summary.title("News", 4))
    }

    @Test
    fun `the lines are the notifications' own titles`() {
        val lines = Summary.lines(listOf(event("Markets up"), event("Storm warning", "coastal")))
        assertEquals(listOf("Markets up", "Storm warning: coastal"), lines)
    }

    @Test
    fun `a long list stops at five and counts the rest`() {
        val events = (1..8).map { event("Story $it") }
        val lines = Summary.lines(events)
        assertEquals(Summary.MAX_LINES + 1, lines.size)
        assertEquals("3 more", lines.last())
        assertTrue(lines.first().contains("Story 1"))
    }

    @Test
    fun `an app group key keeps the app's own groups apart`() {
        val sameApp = Summary.groupKey("", "com.example.news")
        assertEquals("uncomplace.summary.com.example.news", sameApp)
        assertTrue(Summary.groupKey("chat:42", "com.example.news") != sameApp)
        assertEquals(
            Summary.groupKey("chat:42", "com.example.news"),
            Summary.groupKey("chat:42", "com.example.news"),
        )
    }

    @Test
    fun `groups split by rule and by the app's group key`() {
        val due = listOf(
            Held(event("a", groupKey = "one"), "r1", 0L, summary = true, groupKey = "one"),
            Held(event("b", groupKey = "one"), "r1", 0L, summary = true, groupKey = "one"),
            Held(event("c", groupKey = "two"), "r1", 0L, summary = true, groupKey = "two"),
            Held(event("d"), "r1", 0L, summary = false),
        )
        val groups = Summary.groups(due)
        assertEquals(2, groups.size)
        assertEquals(2, groups.first { it.groupKey.endsWith("one") }.count)
        assertFalse(groups.any { it.count == 1 && it.events.single().title == "d" })
    }

    @Test
    fun `a summarize rule holds now and is released when the window closes`() {
        val clock = Clock(now = 1_000_000L, minuteOfDay = 12 * 60, dayOfWeek = 3)
        val rule = Rule(
            id = "sum",
            name = "News later",
            conditions = Conditions(packages = listOf("com.example.news")),
            actions = listOf(Action(ActionType.Summarize, window = TimeWindow(9 * 60, 17 * 60))),
        )
        val held = Engine.evaluate(event("Markets up"), listOf(rule), clock, DeviceState())
        assertEquals(ActionType.Summarize, held.decisions.single().action.type)
        assertEquals(1, held.state.held.size)
        assertTrue(held.state.held.single().summary)

        // Nothing is released while the window is still open.
        val (early, stillHeld) = Engine.due(clock, held.state)
        assertTrue(early.isEmpty())
        assertEquals(1, stillHeld.held.size)

        val afterWork = Clock(clock.now + 5 * 60 * 60_000L, 17 * 60, 3)
        val (due, waiting) = Engine.due(afterWork, held.state)
        assertEquals(1, due.size)
        assertTrue(waiting.held.isEmpty())
        assertEquals(1, Summary.groups(due).single().count)
    }

    @Test
    fun `a summarize rule outside its window does nothing`() {
        val night = Clock(now = 1_000_000L, minuteOfDay = 23 * 60, dayOfWeek = 3)
        val rule = Rule(
            id = "sum",
            name = "News later",
            actions = listOf(Action(ActionType.Summarize, window = TimeWindow(9 * 60, 17 * 60))),
        )
        val result = Engine.evaluate(event("Markets up"), listOf(rule), night, DeviceState())
        assertTrue(result.decisions.isEmpty())
        assertTrue(result.state.held.isEmpty())
        assertTrue(result.skipped.any { it.why.contains("outside the summarize window") })
    }
}

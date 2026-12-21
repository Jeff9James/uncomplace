package app.uncomplace.flow

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FlowEngineTest {

    private val engine = FlowEngine()

    private fun rule(
        id: String = "r",
        trigger: FlowTrigger = FlowTrigger.Drawer,
        actions: List<FlowAction> = listOf(FlowAction(FlowAction.TYPE_GLOBAL, target = "back")),
        conditions: List<FlowCondition> = emptyList(),
        vars: Map<String, String> = emptyMap(),
        enabled: Boolean = true,
    ) = FlowRule(
        id = id,
        name = id,
        enabled = enabled,
        trigger = trigger,
        conditions = conditions,
        actions = actions,
        vars = vars,
    )

    @Test
    fun drawerEventStartsDrawerRule() {
        val runs = engine.plan(listOf(rule()), FlowEvent(FlowEvent.DRAWER), FlowContext())
        assertEquals(1, runs.size)
    }

    @Test
    fun disabledRuleNeverStarts() {
        val runs = engine.plan(listOf(rule(enabled = false)), FlowEvent(FlowEvent.DRAWER), FlowContext())
        assertTrue(runs.isEmpty())
    }

    @Test
    fun appTriggerMatchesOnlyItsOwnPackage() {
        val rules = listOf(rule(trigger = FlowTrigger.App("com.example.reader")))
        val other = engine.plan(
            rules,
            FlowEvent(FlowEvent.APP, packageName = "com.example.chat"),
            FlowContext(foregroundPackage = "com.example.chat"),
        )
        assertTrue(other.isEmpty())
        val match = engine.plan(
            rules,
            FlowEvent(FlowEvent.APP, packageName = "com.example.reader"),
            FlowContext(foregroundPackage = "com.example.reader"),
        )
        assertEquals(1, match.size)
    }

    @Test
    fun appConditionBlocksTheWrongApp() {
        val guarded = rule(
            conditions = listOf(FlowCondition.App("com.example.bank")),
        )
        val blocked = engine.plan(
            listOf(guarded),
            FlowEvent(FlowEvent.DRAWER),
            FlowContext(foregroundPackage = "com.example.chat"),
        )
        assertTrue(blocked.isEmpty())
        val allowed = engine.plan(
            listOf(guarded),
            FlowEvent(FlowEvent.DRAWER),
            FlowContext(foregroundPackage = "com.example.bank"),
        )
        assertEquals(1, allowed.size)
    }

    @Test
    fun negatedAppConditionIsTheInverse() {
        val everywhere = rule(conditions = listOf(FlowCondition.App("com.example.bank", negate = true)))
        val inBank = engine.plan(
            listOf(everywhere),
            FlowEvent(FlowEvent.DRAWER),
            FlowContext(foregroundPackage = "com.example.bank"),
        )
        assertTrue(inBank.isEmpty())
        val elsewhere = engine.plan(
            listOf(everywhere),
            FlowEvent(FlowEvent.DRAWER),
            FlowContext(foregroundPackage = "com.example.chat"),
        )
        assertEquals(1, elsewhere.size)
    }

    @Test
    fun timeWindowWrapsPastMidnight() {
        // 23:00 to 02:00 contains 00:30 and 23:30, not 12:00.
        assertTrue(engine.inWindow(30, "23:00", "02:00"))
        assertTrue(engine.inWindow(23 * 60 + 30, "23:00", "02:00"))
        assertFalse(engine.inWindow(12 * 60, "23:00", "02:00"))
        assertTrue(engine.inWindow(12 * 60, "09:00", "17:00"))
        assertFalse(engine.inWindow(8 * 60, "09:00", "17:00"))
    }

    @Test
    fun variablesAreSubstitutedIntoActionText() {
        val copy = rule(
            actions = listOf(FlowAction(FlowAction.TYPE_COPY, value = "hi ${'$'}{who} in ${'$'}{foreground}")),
            vars = mapOf("who" to "jeff"),
        )
        val runs = engine.plan(
            listOf(copy),
            FlowEvent(FlowEvent.DRAWER),
            FlowContext(foregroundPackage = "com.example.chat"),
        )
        assertEquals("hi jeff in com.example.chat", runs.single().actions.single().value)
    }

    @Test
    fun unknownVariableBecomesEmptyRatherThanItsOwnName() {
        assertEquals("hi ", engine.substitute("hi ${'$'}{missing}", emptyMap()))
    }

    @Test
    fun strokeTriggerNeedsTheSameShape() {
        val line = listOf(
            FlowPoint(0.1f, 0.5f),
            FlowPoint(0.5f, 0.5f),
            FlowPoint(0.9f, 0.5f),
        )
        val strokeRule = rule(trigger = FlowTrigger.Stroke(line))
        val sameLine = listOf(
            FlowPoint(0.2f, 0.4f),
            FlowPoint(0.5f, 0.4f),
            FlowPoint(0.8f, 0.4f),
        )
        val circle = listOf(
            FlowPoint(0.5f, 0.1f),
            FlowPoint(0.9f, 0.5f),
            FlowPoint(0.5f, 0.9f),
            FlowPoint(0.1f, 0.5f),
        )
        assertEquals(
            1,
            engine.plan(listOf(strokeRule), FlowEvent(FlowEvent.STROKE, stroke = sameLine), FlowContext()).size,
        )
        assertTrue(
            engine.plan(listOf(strokeRule), FlowEvent(FlowEvent.STROKE, stroke = circle), FlowContext()).isEmpty(),
        )
    }

    @Test
    fun aRecordedGestureFiresWhenTheSameShapeIsDrawnSmaller() {
        val recorded = listOf(
            FlowPoint(0.1f, 0.2f),
            FlowPoint(0.5f, 0.2f),
            FlowPoint(0.5f, 0.8f),
        )
        val gesture = FlowRule(
            id = "g",
            name = "g",
            trigger = FlowTrigger.Stroke(recorded),
            actions = listOf(FlowAction(FlowAction.TYPE_GLOBAL, target = "back")),
        )
        val drawn = recorded.map { FlowPoint(it.x * 0.5f + 0.2f, it.y * 0.5f + 0.1f) }
        assertEquals(
            1,
            engine.plan(listOf(gesture), FlowEvent(FlowEvent.STROKE, stroke = drawn), FlowContext()).size,
        )
    }

    @Test
    fun twoRulesOnTheSameEventBothRun() {
        val rules = listOf(rule(id = "a"), rule(id = "b"))
        assertEquals(2, engine.plan(rules, FlowEvent(FlowEvent.DRAWER), FlowContext()).size)
    }
}

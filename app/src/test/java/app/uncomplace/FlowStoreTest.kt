package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.flow.FlowAction
import app.uncomplace.flow.FlowCondition
import app.uncomplace.flow.FlowRule
import app.uncomplace.flow.FlowStore
import app.uncomplace.flow.FlowTrigger
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A rule is JSON in and JSON out. What has to hold is that the round trip loses nothing that
 * matters, that a partial rule is read with defaults instead of being thrown away, and that a
 * paste that is wrong is refused with the rule named rather than silently dropped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FlowStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aRuleSurvivesAJsonRoundTrip() {
        val rule = FlowRule(
            id = "night",
            name = "Night",
            enabled = false,
            trigger = FlowTrigger.App("com.example.reader"),
            conditions = listOf(FlowCondition.TimeWindow("22:00", "06:00")),
            actions = listOf(
                FlowAction(FlowAction.TYPE_GLOBAL, target = "quickSettings"),
                FlowAction(FlowAction.TYPE_COPY, value = "hi"),
            ),
            vars = mapOf("who" to "jeff"),
        )
        val restored = FlowRule.fromJson(rule.toJson())
        assertEquals(rule, restored)
    }

    @Test
    fun aPartialRuleTakesItsDefaults() {
        val json = JSONObject("""{"id":"x","name":"X","actions":[{"type":"global","name":"back"}]}""")
        val rule = FlowRule.fromJson(json)
        assertTrue(rule.enabled)
        assertEquals(FlowTrigger.Drawer, rule.trigger)
        assertTrue(rule.conditions.isEmpty())
        assertEquals(1, rule.actions.size)
    }

    @Test
    fun anUnknownActionIsDroppedNotGuessed() {
        val json = JSONObject("""{"id":"x","name":"X","actions":[{"type":"teleport"}]}""")
        assertTrue(FlowRule.fromJson(json).actions.isEmpty())
    }

    @Test
    fun importAcceptsOneRuleOrADocument() {
        val store = FlowStore(context)
        val single = store.import("""{"id":"one","name":"One","actions":[{"type":"global","name":"home"}]}""")
        assertTrue(single.isSuccess)
        assertEquals("one", single.getOrThrow().single().id)

        val document = store.import(
            """{"rules":[{"id":"two","name":"Two","actions":[{"type":"global","name":"back"}]},
               {"id":"three","name":"Three","actions":[{"type":"wait","ms":10}]}]}""",
        )
        assertEquals(2, document.getOrThrow().size)
        assertTrue(store.rules.any { it.id == "three" })
    }

    @Test
    fun aRuleWithNoActionsIsRefused() {
        val store = FlowStore(context)
        val result = store.import("""{"rules":[{"id":"empty","name":"Empty","actions":[]}]}""")
        assertTrue(result.isFailure)
        assertTrue(result.exceptionOrNull()?.message.orEmpty().contains("no actions"))
    }

    @Test
    fun importingTheSameIdReplacesRatherThanDuplicates() {
        val store = FlowStore(context)
        store.import("""{"id":"dup","name":"First","actions":[{"type":"global","name":"back"}]}""")
        store.import("""{"id":"dup","name":"Second","actions":[{"type":"global","name":"home"}]}""")
        val matching = store.rules.filter { it.id == "dup" }
        assertEquals(1, matching.size)
        assertEquals("Second", matching.single().name)
    }

    @Test
    fun exportIsTheShapeImportReads() {
        val store = FlowStore(context)
        val exported = store.export()
        val countBefore = store.rules.size
        val result = store.import(exported)
        assertTrue(result.isSuccess)
        assertEquals(countBefore, store.rules.size)
    }

    @Test
    fun aFreshStoreStartsWithTheDrawerRules() {
        val store = FlowStore(context)
        assertFalse(store.enabled)
        assertTrue(store.drawerRules().isNotEmpty())
    }

    @Test
    fun theSchemaNamesEveryActionType() {
        val schema = FlowStore(context).schema()
        FlowAction.PICKABLE.forEach { type ->
            assertTrue("schema is missing $type", schema.contains("\"$type\""))
        }
    }

    @Test
    fun aDisabledRuleIsNotOfferedByTheDrawer() {
        val store = FlowStore(context)
        val first = store.drawerRules().first()
        store.setEnabled(first.id, false)
        assertFalse(store.drawerRules().any { it.id == first.id })
    }
}

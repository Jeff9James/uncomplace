package app.uncomplace

import androidx.test.core.app.ApplicationProvider
import app.uncomplace.rules.ActionType
import app.uncomplace.rules.Field
import app.uncomplace.rules.Filter
import app.uncomplace.rules.MatchOp
import app.uncomplace.rules.RuleJson
import app.uncomplace.rules.RuleStore
import app.uncomplace.rules.TimeWindow
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Rules are JSON in and JSON out: the editor writes this shape, an import reads it, and a model
 * can write one by hand. A rule that comes back different from how it went in is a rule the user
 * silently loses, so the round trip is the test that matters.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RuleJsonTest {

    private val handWritten = """
        {
          "id": "urgent-mum",
          "name": "Alarm from Mum",
          "priority": 5,
          "conditions": {
            "packages": ["com.example.chat"],
            "fields": "title,text",
            "filter": {
              "op": "allOf",
              "children": [
                { "phrase": "urgent" },
                { "op": "anyOf", "children": [ { "phrase": "help" }, { "phrase": "emergency" } ] }
              ]
            },
            "contacts": ["Mum"],
            "schedule": "22:00-06:00",
            "days": [1, 2, 3, 4, 5]
          },
          "actions": [
            { "type": "alarm" },
            { "type": "speak", "text": "Message from Mum" }
          ]
        }
    """.trimIndent()

    @Test
    fun `a hand written rule reads the way it was written`() {
        val rule = RuleJson.rulesFrom(handWritten).single()
        assertEquals("urgent-mum", rule.id)
        assertEquals("Alarm from Mum", rule.name)
        assertEquals(5, rule.priority)
        assertEquals(listOf("com.example.chat"), rule.conditions.packages)
        assertEquals(setOf(Field.Title, Field.Text), rule.conditions.fields)
        assertEquals(listOf("Mum"), rule.conditions.contacts)
        assertEquals(TimeWindow(22 * 60, 6 * 60), rule.conditions.schedule)
        assertEquals(setOf(1, 2, 3, 4, 5), rule.conditions.days)
        assertEquals(listOf(ActionType.Alarm, ActionType.Speak), rule.actions.map { it.type })
        assertEquals("Message from Mum", rule.actions[1].text)

        val filter = rule.conditions.filter
        assertNotNull(filter)
        val all = filter as Filter.Words
        assertEquals(MatchOp.AllOf, all.op)
        assertTrue(all.matches("Mum: urgent, please help"))
    }

    @Test
    fun `a rule survives being written out and read back`() {
        val original = RuleJson.rulesFrom(handWritten).single()
        val round = RuleJson.rulesFrom(RuleJson.rulesTo(listOf(original)).toString()).single()
        assertEquals(original, round)
    }

    @Test
    fun `every action type is written and read back`() {
        ActionType.entries.forEach { type ->
            val json = JSONObject().put("type", type.json)
            val action = RuleJson.actionFrom(json)
            assertNotNull("${type.json} did not read back", action)
            assertEquals(type, action?.type)
            assertEquals(type, RuleJson.actionFrom(RuleJson.actionTo(action!!))?.type)
        }
    }

    @Test
    fun `an unknown action is dropped rather than crashing the rule`() {
        val json = JSONObject()
            .put("id", "x")
            .put("name", "x")
            .put(
                "actions",
                org.json.JSONArray()
                    .put(JSONObject().put("type", "fromTheFuture"))
                    .put(JSONObject().put("type", "mute")),
            )
        val rule = RuleJson.ruleFrom(json)
        assertEquals(listOf(ActionType.Mute), rule.actions.map { it.type })
    }

    @Test
    fun `the store imports an array, replaces by id, and exports it again`() {
        val store = RuleStore(ApplicationProvider.getApplicationContext())
        store.clearHistory()
        store.rules.forEach { store.delete(it.id) }

        val one = RuleJson.rulesFrom(handWritten).single()
        store.add(one)
        assertEquals(1, store.rules.size)

        val changed = one.copy(name = "Renamed")
        store.update(changed)
        assertEquals("Renamed", store.rules.single().name)

        val imported = store.importText(handWritten).getOrThrow()
        assertEquals(1, imported.size)
        assertEquals(1, store.rules.size)

        val exported = store.exportJson()
        assertEquals(1, RuleJson.rulesFrom(exported).size)
    }

    @Test
    fun `a rule with no actions is refused at import`() {
        val store = RuleStore(ApplicationProvider.getApplicationContext())
        val result = store.importText("""{"id":"empty","name":"Empty","actions":[]}""")
        assertTrue(result.isFailure)
    }
}

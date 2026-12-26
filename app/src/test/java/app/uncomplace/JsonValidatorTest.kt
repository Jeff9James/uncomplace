package app.uncomplace

import app.uncomplace.json.Bindings
import app.uncomplace.json.Facts
import app.uncomplace.json.JsonDocs
import app.uncomplace.json.JsonModel
import app.uncomplace.json.JsonResult
import app.uncomplace.json.Severity
import app.uncomplace.json.UiNode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The validator is the whole promise of a paste-in runtime: a document that was written by a model
 * has to be checked before it can change anything, and the check has to name the field that is
 * wrong. These tests are the check's own contract, one per way a document can be wrong.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JsonValidatorTest {

    private fun validate(json: String): JsonResult = JsonDocs.validate(json)

    private fun errors(json: String): List<String> =
        validate(json).errors.map { it.render() }

    private val goodWidget = """
        {"schemaVersion":1,"kind":"widget","id":"status","name":"Status","content":
          {"type":"column","gap":6,"children":[
            {"type":"text","text":"{clock.time}","size":34,"bold":true},
            {"type":"progress","bind":"battery.level","height":6},
            {"type":"text","text":"{battery.level}% · {battery.charging}","size":11,"color":"muted"}
          ]}}
    """.trimIndent()

    @Test
    fun aGoodWidgetValidatesAndKeepsItsNodes() {
        val result = validate(goodWidget)
        assertTrue(result.errors.map { it.render() }.toString(), result.ok)
        val model = result.model as JsonModel.Widget
        assertEquals("status", model.id)
        val column = model.content as UiNode.Column
        assertEquals(3, column.children.size)
        assertEquals(34, (column.children[0] as UiNode.Text).size)
    }

    @Test
    fun aBindingThatIsNotReadByThisPhoneIsAnErrorAtTheTextThatUsedIt() {
        val json = """
            {"kind":"widget","id":"bad","content":
              {"type":"text","text":"{weather.temperature}"}}
        """.trimIndent()
        val result = validate(json)
        assertFalse(result.ok)
        assertTrue(
            result.errors.toString(),
            result.errors.any { it.path == "content.text" && it.message.contains("weather.temperature") },
        )
    }

    @Test
    fun aNodeTypeOutsideTheVocabularyIsRefused() {
        val json = """{"kind":"widget","id":"bad","content":{"type":"canvas"}}"""
        val result = validate(json)
        assertFalse(result.ok)
        assertTrue(result.errors.toString(), result.errors.any { it.path == "content.type" })
    }

    @Test
    fun anActionOutsideTheVocabularyIsRefused() {
        val json = """
            {"kind":"feature","id":"f","actions":[{"type":"reboot"}]}
        """.trimIndent()
        val result = validate(json)
        assertFalse(result.ok)
        assertTrue(result.errors.toString(), result.errors.any { it.path == "actions[0].type" })
    }

    @Test
    fun aFeatureNeedsAtLeastOneAction() {
        val json = """{"kind":"feature","id":"f","name":"F"}"""
        assertTrue(errors(json).toString(), errors(json).any { it.startsWith("actions") })
    }

    @Test
    fun aDocumentThatIsNotJsonSaysSoInsteadOfCrashing() {
        val result = validate("not json at all")
        assertFalse(result.ok)
        assertEquals(1, result.errors.size)
        assertTrue(result.errors.first().message.contains("not a JSON object"))
    }

    @Test
    fun aKindOutsideTheFiveIsRefused() {
        val result = validate("""{"kind":"screensaver","id":"x"}""")
        assertFalse(result.ok)
        assertEquals("kind", result.errors.first().path)
    }

    @Test
    fun anIdIsRequiredAndIsChecked() {
        assertTrue(errors("""{"kind":"widget","id":"","content":{"type":"spacer"}}""").any { it.startsWith("id") })
        assertTrue(errors("""{"kind":"widget","id":"a b","content":{"type":"spacer"}}""").any { it.startsWith("id") })
    }

    @Test
    fun aWidgetDeeperThanTheLimitIsRefused() {
        // Nine nested columns is one more than the renderer will accept.
        var node = """{"type":"spacer"}"""
        repeat(9) { node = """{"type":"column","children":[$node]}""" }
        val result = validate("""{"kind":"widget","id":"deep","content":$node}""")
        assertFalse(result.ok)
        assertTrue(result.errors.toString(), result.errors.any { it.message.contains("deeper") })
    }

    @Test
    fun aWidgetWithMoreNodesThanTheLimitIsRefused() {
        val children = (0 until 121).joinToString(",") { """{"type":"spacer"}""" }
        val json = """{"kind":"widget","id":"big","content":{"type":"column","children":[$children]}}"""
        val result = validate(json)
        assertFalse(result.ok)
        assertTrue(result.errors.toString(), result.errors.any { it.message.contains("120") })
    }

    @Test
    fun aModificationOfTheInstalledCopyIsAccepted() {
        val json = """
            {"kind":"mod","id":"tidy","name":"Tidy","ops":[
              {"op":"hide","package":"com.example.news"},
              {"op":"rename","package":"com.example.bank","label":"Bank"},
              {"op":"setting","key":"wallpaperBlur","value":"false"}
            ]}
        """.trimIndent()
        val result = validate(json)
        assertTrue(result.errors.toString(), result.ok)
        assertEquals(3, (result.model as JsonModel.Mod).ops.size)
    }

    @Test
    fun aModificationOperationOutsideTheVocabularyIsRefused() {
        val json = """{"kind":"mod","id":"m","ops":[{"op":"delete","package":"com.x"}]}"""
        assertTrue(errors(json).toString(), errors(json).any { it.contains("hide, rename or setting") })
    }

    @Test
    fun aThemeWithoutAPaletteIsRefused() {
        val json = """{"kind":"theme","id":"t","name":"T"}"""
        assertTrue(errors(json).toString(), errors(json).any { it.startsWith("palette") })
    }

    @Test
    fun aThemeWithAMalformedColourIsRefused() {
        val json = """
            {"kind":"theme","id":"t","palette":{"background":"blue","onSurface":"#FFF","primary":"#123456"}}
        """.trimIndent()
        assertTrue(errors(json).toString(), errors(json).any { it.startsWith("palette.background") })
    }

    @Test
    fun anAppWhoseNavigationNamesAScreenThatDoesNotExistIsRefused() {
        val json = """
            {"kind":"app","id":"a","name":"A","capabilities":["app.state"],"start":"main",
             "screens":[{"id":"main","content":{"type":"column","tap":[
               {"type":"nav","screen":"nowhere"}],"children":[{"type":"text","text":"hi"}]}}]}
        """.trimIndent()
        val result = validate(json)
        assertFalse(result.ok)
        assertTrue(result.errors.toString(), result.errors.any { it.message.contains("nowhere") })
    }

    @Test
    fun anAppWhoseActionNeedsACapabilityItDidNotDeclareIsRefused() {
        val json = """
            {"kind":"app","id":"a","name":"A","capabilities":[],"start":"main",
             "screens":[{"id":"main","content":{"type":"column","tap":[
               {"type":"launch","package":"com.example"}],"children":[{"type":"text","text":"hi"}]}}]}
        """.trimIndent()
        val result = validate(json)
        assertFalse(result.ok)
        assertTrue(result.errors.toString(), result.errors.any { it.message.contains("apps.launch") })
    }

    @Test
    fun anAppThatDeclaresItsCapabilityIsAcceptedAndKeepsItsScreens() {
        val json = """
            {"kind":"app","id":"a","name":"A","capabilities":["apps.launch"],"start":"main",
             "state":{"count":"0"},
             "screens":[
               {"id":"main","title":"Main","content":{"type":"column","tap":[
                 {"type":"launch","package":"com.example"}],
                 "children":[{"type":"text","text":"{state.count}"}]}}
             ]}
        """.trimIndent()
        val result = validate(json)
        assertTrue(result.errors.toString(), result.ok)
        val model = result.model as JsonModel.App
        assertEquals("main", model.start)
        assertEquals("0", model.state["count"])
        assertEquals(1, model.capabilities.size)
    }

    @Test
    fun anUnknownCapabilityIsRefusedRatherThanIgnored() {
        val json = """
            {"kind":"app","id":"a","capabilities":["camera.raw"],"start":"main",
             "screens":[{"id":"main","content":{"type":"spacer"}}]}
        """.trimIndent()
        assertTrue(errors(json).toString(), errors(json).any { it.contains("camera.raw") })
    }

    @Test
    fun stateOnlyExistsInsideAnApp() {
        val json = """
            {"kind":"widget","id":"w","content":{"type":"column","tap":[
              {"type":"state","key":"k","value":"v"}],"children":[{"type":"text","text":"hi"}]}}
        """.trimIndent()
        assertTrue(errors(json).toString(), errors(json).any { it.contains("only exists inside an app") })
    }

    @Test
    fun aMissingFieldIsANoteNotAFailure() {
        val result = validate("""{"kind":"widget","id":"w","content":{"type":"spacer"}}""")
        assertTrue(result.errors.toString(), result.ok)
        assertTrue(result.warnings.any { it.path == "name" && it.severity == Severity.WARNING })
    }

    @Test
    fun everyBindingTheSchemaAdvertisesResolvesOnAFreshSnapshot() {
        val facts = Facts()
        // The live readings are empty until the document is granted them, which is the promise:
        // no grant, no value. Everything else must resolve on a bare snapshot.
        val liveOnly = setOf(
            "location.lat",
            "location.lon",
            "location.accuracy",
            "sensor.steps",
            "sensor.accel",
            "sensor.light",
            "calendar.next",
        )
        Bindings.ALL.filterNot { it in liveOnly }.forEach { binding ->
            assertNotNull("$binding did not resolve", facts.resolve(binding))
        }
        liveOnly.forEach { binding ->
            assertNull("$binding should be empty without its grant", facts.resolve(binding))
        }
    }

    @Test
    fun aWebNodeMustBeHttps() {
        val ok = validate(
            """
            {"kind":"widget","id":"w","name":"W","content":
              {"type":"web","url":"https://example.com/now","label":"reading"}}
            """.trimIndent(),
        )
        assertTrue(ok.errors.toString(), ok.ok)
        val node = (ok.model as JsonModel.Widget).content as UiNode.WebText
        assertEquals("https://example.com/now", node.url)
        assertEquals("reading", node.label)

        val bad = validate(
            """
            {"kind":"widget","id":"w","name":"W","content":
              {"type":"web","url":"http://example.com/now"}}
            """.trimIndent(),
        )
        assertFalse(bad.ok)
        assertTrue(bad.errors.toString(), bad.errors.any { it.message.contains("https") })
    }

    @Test
    fun theDeviceActionsEachAskForTheirCapability() {
        for ((action, capability) in listOf(
            """{"type":"vibrate","ms":120}""" to "device.vibrate",
            """{"type":"flashlight","on":"on"}""" to "device.flashlight",
            """{"type":"brightness","percent":40}""" to "device.brightness",
            """{"type":"copy","text":"hello"}""" to "clipboard.write",
        )) {
            val without = validate(
                """
                {"kind":"app","id":"a","name":"A","capabilities":[],"start":"main",
                 "screens":[{"id":"main","content":{"type":"column","tap":[$action],
                   "children":[{"type":"text","text":"hi"}]}}]}
                """.trimIndent(),
            )
            assertFalse(action, without.ok)
            assertTrue(
                action + " " + without.errors,
                without.errors.any { it.message.contains(capability) },
            )

            val with = validate(
                """
                {"kind":"app","id":"a","name":"A","capabilities":["$capability"],"start":"main",
                 "screens":[{"id":"main","content":{"type":"column","tap":[$action],
                   "children":[{"type":"text","text":"hi"}]}}]}
                """.trimIndent(),
            )
            assertTrue(action + " " + with.errors, with.ok)
        }
    }

    @Test
    fun aFlashlightThatSaysNeitherOnNorOffIsRefused() {
        val result = validate(
            """
            {"kind":"app","id":"a","name":"A","capabilities":["device.flashlight"],"start":"main",
             "screens":[{"id":"main","content":{"type":"column","tap":[
               {"type":"flashlight","on":"maybe"}],"children":[{"type":"text","text":"hi"}]}}]}
            """.trimIndent(),
        )
        assertFalse(result.ok)
        assertTrue(result.errors.toString(), result.errors.any { it.message.contains("on or off") })
    }

    @Test
    fun aCameraOrPhotoNodeMustDeclareItsCapability() {
        for ((node, capability) in listOf(
            """{"type":"camera","stateKey":"shot"}""" to "device.camera",
            """{"type":"photo","stateKey":"pick"}""" to "device.photos",
        )) {
            val without = validate(
                """
                {"kind":"app","id":"a","name":"A","capabilities":[],"start":"main",
                 "screens":[{"id":"main","content":{"type":"column","children":[$node]}}]}
                """.trimIndent(),
            )
            assertFalse(node, without.ok)
            assertTrue(node + " " + without.errors, without.errors.any { it.message.contains(capability) })

            val with = validate(
                """
                {"kind":"app","id":"a","name":"A","capabilities":["$capability"],"start":"main",
                 "screens":[{"id":"main","content":{"type":"column","children":[$node]}}]}
                """.trimIndent(),
            )
            assertTrue(node + " " + with.errors, with.ok)
        }
    }

    /**
     * A widget is one drawn tree, so 120 nodes is the right cap for it. An app is several screens
     * of them, and the old cap refused an app of three ordinary screens: the Habits remake this
     * came from used 111 nodes for one screen and would have been refused at the second.
     */
    @Test
    fun anAppMayHoldMoreNodesThanAWidgetButNotWithoutLimit() {
        fun appWithTexts(count: Int): String {
            val perColumn = 30
            val columns = (count + perColumn - 1) / perColumn
            val children = (0 until columns).joinToString(",") { c ->
                val texts = (0 until perColumn)
                    .map { t -> c * perColumn + t }
                    .filter { it < count }
                    .joinToString(",") { "{\"type\":\"text\",\"text\":\"row $it\"}" }
                "{\"type\":\"column\",\"children\":[$texts]}"
            }
            return """{"schemaVersion":1,"kind":"app","id":"big","name":"Big","capabilities":[],
                       "start":"main","screens":[{"id":"main","title":"Big","content":
                       {"type":"column","children":[$children]}}]}"""
        }

        val twoHundred = app.uncomplace.json.JsonDocs.validate(appWithTexts(200))
        assertTrue(
            "an app of 200 nodes was refused: " + twoHundred.errors.joinToString { it.render() },
            twoHundred.ok,
        )

        val tooBig = app.uncomplace.json.JsonDocs.validate(appWithTexts(520))
        assertTrue("an app of 520 nodes has to be refused", !tooBig.ok)
    }

    /**
     * An app's own palette. Before this an app inherited the themeset, so a remake of a dark
     * terminal app came out in whatever colours the launcher's theme carried.
     */
    @Test
    fun anAppMaySetItsOwnColoursAndItsCardsUseThem() {
        val result = app.uncomplace.json.JsonDocs.validate(
            """{"schemaVersion":1,"kind":"app","id":"terminal","name":"Terminal",
                "capabilities":[],"theme":{"background":"#1A1B27","surface":"#292E42",
                "onSurface":"#C0CAF5","muted":"#7AA2F7","accent":"#90D05A","corner":16},
                "start":"main","screens":[{"id":"main","title":"Terminal","content":
                  {"type":"box","background":"card","corner":16,"border":true,"shadow":0,
                   "children":[{"type":"text","text":"hello","color":"accent"}]}}]}""",
        )
        assertTrue(
            "a themed app was refused: " + result.errors.joinToString { it.render() },
            result.ok,
        )
        val app = result.model as app.uncomplace.json.JsonModel.App
        assertEquals("#1A1B27", app.theme.background)
        assertEquals("#292E42", app.theme.surface)
        assertEquals("#90D05A", app.theme.accent)
        assertEquals(16, app.theme.corner)
    }

    @Test
    fun aThemeColourThatIsNotHexIsRefused() {
        val result = app.uncomplace.json.JsonDocs.validate(
            """{"schemaVersion":1,"kind":"app","id":"bad","name":"Bad","capabilities":[],
                "theme":{"background":"dark grey"},"start":"main",
                "screens":[{"id":"main","title":"Bad","content":{"type":"text","text":"x"}}]}""",
        )
        assertTrue("a colour that is not hex has to be refused", !result.ok)
        assertTrue(
            "the error has to name the field",
            result.errors.any { it.path == "theme.background" },
        )
    }

    @Test
    fun aThemeKeyThatDoesNotExistIsRefused() {
        val result = app.uncomplace.json.JsonDocs.validate(
            """{"schemaVersion":1,"kind":"app","id":"bad2","name":"Bad","capabilities":[],
                "theme":{"backgroundColour":"#1A1B27"},"start":"main",
                "screens":[{"id":"main","title":"Bad","content":{"type":"text","text":"x"}}]}""",
        )
        assertTrue("an invented theme key has to be refused", !result.ok)
    }

    /**
     * The three nodes a screen needs to read as an app rather than a list: a title block, a count
     * that is not a sentence, and a ring for one number.
     */
    @Test
    fun anAppMayDrawAHeaderABadgeAndARing() {
        val result = app.uncomplace.json.JsonDocs.validate(
            """{"schemaVersion":1,"kind":"app","id":"chrome","name":"Chrome","capabilities":["app.state"],
                "theme":{"accent":"#90D05A"},"start":"main","screens":[{"id":"main","title":"Chrome",
                "content":{"type":"column","gap":8,"children":[
                  {"type":"header","title":"habits","subtitle":"$ daily","actionGlyph":"\u21ea",
                   "tap":[{"type":"nav","screen":"main"}]},
                  {"type":"badge","text":"[3/4]","tone":"accent"},
                  {"type":"ring","bind":"battery.level","size":72,"color":"accent"}
                ]}}]}""",
        )
        assertTrue(
            "a header, badge and ring were refused: " + result.errors.joinToString { it.render() },
            result.ok,
        )
    }

    /**
     * The arithmetic a tracker needs, over the document's own state: how many are done, out of how
     * many, as a share. One vocabulary, four readings, and no per-app words in it.
     */
    @Test
    fun countersReadTheDocumentsOwnState() {
        val facts = app.uncomplace.json.Facts(
            state = mapOf(
                "m.1" to "done", "m.2" to "done", "m.3" to "", "m.4" to "",
                "d.1" to "done", "d.2" to "", "d.3" to "",
            ),
        )
        assertEquals("2/4", facts.fill("{done.m.}/{count.m.}"))
        assertEquals("50", facts.fill("{percent.m.}"))
        assertEquals("1/3", facts.fill("{done.d.}/{count.d.}"))
        assertEquals("33", facts.fill("{percent.d.}"))
        assertEquals("0", facts.fill("{percent.nothing.}"))
    }

    @Test
    fun aConditionHoldsOnAValueOrOnACount() {
        val facts = app.uncomplace.json.Facts(
            state = mapOf("h.1" to "done", "h.2" to "", "h.3" to "done"),
        )
        assertTrue(facts.holds("state.h.1=done"))
        assertTrue(!facts.holds("state.h.2=done"))
        assertTrue(facts.holds("done.h.>=2"))
        assertTrue(!facts.holds("done.h.>2"))
        assertTrue(facts.holds("count.h.=3"))
        assertTrue(facts.holds("state.h.2!=done"))
    }

    @Test
    fun aNodeMayCarryAConditionAndATapMayToggle() {
        val result = app.uncomplace.json.JsonDocs.validate(
            """{"schemaVersion":1,"kind":"app","id":"ticks","name":"Ticks","capabilities":["app.state"],
                "state":{"h1":""},"start":"main","screens":[{"id":"main","title":"Ticks","content":
                {"type":"column","children":[
                  {"type":"row","tap":[{"type":"state","key":"h1","toggle":["done",""]}],"children":[
                    {"type":"text","text":"[x]","when":"state.h1=done"},
                    {"type":"text","text":"[ ]","whenNot":"state.h1=done"}
                  ]},
                  {"type":"badge","text":"{done.h.}/{count.h.}"},
                  {"type":"ring","bind":"percent.h.","size":48}
                ]}}]}""",
        )
        assertTrue(
            "a conditional tick was refused: " + result.errors.joinToString { it.render() },
            result.ok,
        )
    }

    @Test
    fun aConditionThatIsNotAConditionIsRefused() {
        val result = app.uncomplace.json.JsonDocs.validate(
            """{"schemaVersion":1,"kind":"app","id":"badc","name":"Bad","capabilities":[],
                "start":"main","screens":[{"id":"main","title":"Bad","content":
                {"type":"text","text":"x","when":"whenever I feel like it"}}]}""",
        )
        assertTrue("a condition with no operator has to be refused", !result.ok)
    }
}

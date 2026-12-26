package app.uncomplace

import app.uncomplace.json.Bindings
import app.uncomplace.json.JsonDocs
import app.uncomplace.json.JsonKind
import app.uncomplace.json.PromptBook
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The prompt is the half of the feature that lives outside the app, so it has to carry the same
 * vocabulary the validator enforces. A prompt that tells a model about a node the renderer does
 * not have is a prompt that produces documents this app refuses, which is the failure mode worth
 * testing: the schema and the check drifting apart.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JsonPromptTest {

    @Test
    fun everyPromptNamesItsKindAndAsksForOneJsonObject() {
        PromptBook.kinds.forEach { kind ->
            val prompt = PromptBook.prompt(kind, "a thing")
            assertTrue("$kind missing kind id", prompt.contains("\"kind\": \"${kind.id}\""))
            assertTrue("$kind missing the one-object rule", prompt.contains("Reply with one JSON object"))
        }
    }

    @Test
    fun theWidgetPromptCarriesEveryBindingTheValidatorAccepts() {
        val prompt = PromptBook.prompt(JsonKind.WIDGET, "")
        Bindings.ALL.forEach { binding ->
            assertTrue("$binding missing from the widget prompt", prompt.contains(binding))
        }
    }

    @Test
    fun theFeaturePromptCarriesEverySettingScreenAndKey() {
        val prompt = PromptBook.prompt(JsonKind.FEATURE, "")
        JsonDocs.SETTINGS_SCREENS.forEach { assertTrue("$it missing", prompt.contains(it)) }
        JsonDocs.SETTING_KEYS.forEach { assertTrue("$it missing", prompt.contains(it)) }
    }

    @Test
    fun theAppPromptCarriesEveryCapabilityId() {
        val prompt = PromptBook.prompt(JsonKind.APP, "")
        app.uncomplace.json.Capability.ALL_IDS.forEach {
            assertTrue("$it missing from the app prompt", prompt.contains(it))
        }
    }

    @Test
    fun theUsersOwnWordsArriveLastUnderTheirOwnHeading() {
        val prompt = PromptBook.prompt(JsonKind.FEATURE, "a tile that opens my bank")
        assertTrue(prompt.contains("WHAT I WANT"))
        assertTrue(prompt.contains("a tile that opens my bank"))
        assertTrue(
            prompt.indexOf("WHAT I WANT") > prompt.indexOf("VOCABULARY"),
        )
    }

    @Test
    fun anEmptyWishStillProducesAPromptWithASlot() {
        val prompt = PromptBook.prompt(JsonKind.THEME, "   ")
        assertTrue(prompt.contains("write what you want here"))
        assertFalse(prompt.isBlank())
    }

    @Test
    fun everyExampleInTheBookIsADocumentTheValidatorAccepts() {
        PromptBook.kinds.forEach { kind ->
            val example = PromptBook.example(kind)
            val result = JsonDocs.validate(example)
            assertTrue(
                "$kind example was refused: " + result.errors.joinToString { it.render() },
                result.ok,
            )
        }
    }

    /**
     * The app prompt used to say its nodes were "the same as a widget's" and then not show them,
     * so a model handed only that prompt had one example's vocabulary and guessed the rest. These
     * three tests are the vocabulary the app prompt has to carry, checked against the same tables
     * the validator reads.
     */
    @Test
    fun theAppPromptNamesEveryNodeTypeTheRendererDraws() {
        val prompt = PromptBook.prompt(JsonKind.APP, "")
        val widgetPrompt = PromptBook.prompt(JsonKind.WIDGET, "")
        listOf(
            "text", "web", "photo", "camera", "icon", "progress",
            "divider", "spacer", "row", "column", "box", "grid",
        ).forEach { node ->
            val named = "\"type\":\"$node\""
            assertTrue("the widget prompt lost $node", widgetPrompt.contains(named))
            assertTrue("the app prompt does not name $node", prompt.contains(named))
        }
    }

    @Test
    fun theAppPromptNamesEveryVerbTheValidatorAccepts() {
        val prompt = PromptBook.prompt(JsonKind.APP, "")
        app.uncomplace.json.JsonRegistry.buildableIds.forEach { verb ->
            assertTrue("$verb is missing from the app prompt", prompt.contains(verb))
        }
    }

    @Test
    fun theAppPromptNamesTheClockAndTheAppCount() {
        val prompt = PromptBook.prompt(JsonKind.APP, "")
        listOf("{clock.time}", "{clock.date}", "{clock.day}", "{apps.count}").forEach { token ->
            assertTrue("$token is missing from the app prompt", prompt.contains(token))
        }
    }

    /** An app that cannot be told to set its own colours cannot be made to look like anything. */
    @Test
    fun theAppPromptNamesTheAppThemeAndTheCardBackgrounds() {
        val prompt = PromptBook.prompt(JsonKind.APP, "")
        listOf(
            "\"theme\"", "background", "surface", "surfaceHigh", "onSurface", "muted",
            "accent", "onAccent", "corner", "\"card\"", "border", "shadow",
        ).forEach { key ->
            assertTrue("$key is missing from the app prompt", prompt.contains(key))
        }
    }

    /** The counters and conditions are useless if the prompt does not name them. */
    @Test
    fun theAppPromptNamesTheCountersTheConditionsAndTheToggle() {
        val prompt = PromptBook.prompt(JsonKind.APP, "")
        listOf("{count.", "{done.", "{percent.", "{sum.", "\"when\"", "whenNot", "toggle").forEach { key ->
            assertTrue("$key is missing from the app prompt", prompt.contains(key))
        }
    }
}

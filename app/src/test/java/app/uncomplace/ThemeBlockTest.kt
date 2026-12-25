package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.ThemeBlock
import app.uncomplace.data.ThemeBlocks
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The contract with a model that has never seen this code: it writes one JSON object from the
 * schema and pastes it. So these tests are about what the launcher does with that object: creates,
 * updates, deletes, refuses with the exact reason, says what it did instead of what was asked, and
 * takes it back.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemeBlockTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aBlockWithOnlyAnIdCreatesAThemeAndAppliesIt() {
        val store = ThemesetStore(context)
        val paste = store.preview("""{"id":"mine","name":"Mine"}""")
        assertTrue(paste.report.errorLines().toString(), paste.ok)
        val applied = store.commit(paste).getOrThrow()
        assertEquals("mine", applied.id)
        assertEquals("mine", store.current.id)
        assertEquals(Themeset.Default.icon.shape, store.current.icon.shape)
    }

    @Test
    fun theSameIdUpdatesInsteadOfDuplicating() {
        val store = ThemesetStore(context)
        store.import("""{"id":"mine","name":"Mine","grid":{"iconSizeDp":40}}""").getOrThrow()
        store.import("""{"id":"mine","name":"Mine again","grid":{"iconSizeDp":64}}""").getOrThrow()
        assertEquals(1, store.userThemes.count { it.id == "mine" })
        assertEquals("Mine again", store.current.name)
        assertEquals(64, store.current.grid.iconSizeDp)
    }

    @Test
    fun aDeleteBlockRemovesTheTheme() {
        val store = ThemesetStore(context)
        store.import("""{"id":"gone","name":"Gone"}""").getOrThrow()
        val paste = store.preview("""{"action":"delete","id":"gone"}""")
        assertTrue(paste.ok)
        assertTrue(paste.block is ThemeBlock.Delete)
        store.commit(paste).getOrThrow()
        assertTrue(store.userThemes.none { it.id == "gone" })
        assertEquals("instrument", store.current.id)
    }

    @Test
    fun aBuiltInCannotBeDeletedOrReplacedByAPaste() {
        val store = ThemesetStore(context)
        val deletion = store.preview("""{"action":"delete","id":"default"}""")
        assertFalse(deletion.ok)
        assertTrue(deletion.report.errorLines().first(), deletion.report.errorLines().first().contains("ships with the app"))
        val creation = store.preview("""{"id":"default","name":"Not the default"}""")
        assertFalse(creation.ok)
        assertNull(creation.block)
    }

    @Test
    fun brokenJsonIsRefusedWithTheReason() {
        val store = ThemesetStore(context)
        val paste = store.preview("{ not json")
        assertFalse(paste.ok)
        assertNull(paste.block)
        val reason = paste.report.errorLines().single()
        assertTrue(reason, reason.contains("could not be read"))
        assertTrue(reason, reason.length > "the JSON could not be read: ".length)
    }

    @Test
    fun theWrongKindOfJsonIsNamed() {
        val store = ThemesetStore(context)
        val list = store.preview("""[{"id":"mine"}]""")
        assertTrue(list.report.errorLines().single(), list.report.errorLines().single().contains("JSON array"))
        val text = store.preview(""""just a sentence"""")
        assertTrue(text.report.errorLines().single(), text.report.errorLines().single().contains("one JSON object"))
        val trailing = store.preview("""{"id":"mine"} {"id":"other"}""")
        assertTrue(trailing.report.errorLines().single(), trailing.report.errorLines().single().contains("more text after"))
        val missingId = store.preview("""{"name":"No id"}""")
        assertTrue(missingId.report.errorLines().single(), missingId.report.errorLines().single().contains("needs an \"id\""))
        val badId = store.preview("""{"id":"Not An Id!"}""")
        assertTrue(badId.report.errorLines().single(), badId.report.errorLines().single().contains("not an id this app can store"))
    }

    @Test
    fun aValueOutOfRangeIsReportedAndClamped() {
        val store = ThemesetStore(context)
        val paste = store.preview(
            """{"id":"loud","grid":{"iconSizeDp":400,"columns":2},"icon":{"shape":"teardrop"}}""",
        )
        assertTrue(paste.ok)
        val notes = paste.report.noteLines().joinToString("\n")
        assertTrue(notes, notes.contains("grid.iconSizeDp: 400 is outside 40 to 72; used 72"))
        assertTrue(notes, notes.contains("grid.columns: 2 is not 0 (automatic) or 3 to 6; used 3"))
        assertTrue(notes, notes.contains("icon.shape: \"teardrop\" is not one of"))
        val theme = store.commit(paste).getOrThrow()
        assertEquals(72, theme.grid.iconSizeDp)
        assertEquals(3, theme.grid.columns)
        assertEquals("squircle", theme.icon.shape)
    }

    @Test
    fun aFieldOfTheWrongTypeIsReportedRatherThanDropped() {
        val store = ThemesetStore(context)
        val paste = store.preview(
            """{"id":"wrong","grid":{"columns":"five","dots":"yes"},"palette":{"primary":"orange"}}""",
        )
        assertTrue(paste.ok)
        val notes = paste.report.noteLines().joinToString("\n")
        assertTrue(notes, notes.contains("grid.columns: must be a number"))
        assertTrue(notes, notes.contains("grid.dots: must be true or false"))
        assertTrue(notes, notes.contains("palette.primary: \"orange\" is not a colour"))
    }

    @Test
    fun anUnknownFieldIsReportedAndIgnored() {
        val paste = ThemeBlocks.read("""{"id":"mine","drawer":{"width":3}}""")
        assertTrue(paste.ok)
        assertTrue(paste.report.noteLines().joinToString().contains("unknown field \"drawer\" is ignored"))
    }

    @Test
    fun undoPutsBackTheThemeAndTheGrid() {
        val store = ThemesetStore(context)
        val before = store.current.id
        store.import("""{"id":"undo-me","name":"Undo me","grid":{"iconSizeDp":40,"columns":5}}""")
            .getOrThrow()
        assertEquals("undo-me", store.current.id)
        assertTrue(store.canUndo)
        assertTrue(store.undo())
        assertEquals(before, store.current.id)
        assertTrue("the theme the paste created is gone", store.userThemes.none { it.id == "undo-me" })
        assertFalse(store.canUndo)
        assertFalse(store.undo())
    }

    @Test
    fun undoOfADeleteBringsTheThemeBack() {
        val store = ThemesetStore(context)
        store.import("""{"id":"keep-me","name":"Keep me"}""").getOrThrow()
        assertTrue(store.delete("keep-me"))
        assertTrue(store.userThemes.none { it.id == "keep-me" })
        assertTrue(store.undo())
        assertTrue(store.userThemes.any { it.id == "keep-me" })
    }

    @Test
    fun anyInstalledThemeComesBackOutAsTheSameJson() {
        val store = ThemesetStore(context)
        val json = store.export("cyberpunk")
        assertTrue(json != null && json.contains("\"id\""))
        val again = Themeset.fromJson(json!!)
        assertEquals("cyberpunk", again.id)
        assertEquals(store.all().first { it.id == "cyberpunk" }.grid.iconSizeDp, again.grid.iconSizeDp)
        assertNull(store.export("no-such-theme"))
    }

    @Test
    fun theSchemaHandedToAModelCoversEveryBlock() {
        val schema = ThemesetStore(context).schema()
        assertTrue(schema.contains("schemaVersion"))
        assertTrue(schema.contains("\"action\":\"delete\""))
        assertTrue(schema.contains("Undo"))
    }
}

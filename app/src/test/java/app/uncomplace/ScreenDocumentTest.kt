package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.ScreenDocument
import app.uncomplace.data.ScreenDocuments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The screen documents: the file that decides what a page contains, and the reader that refuses
 * one this build cannot draw.
 *
 * The rule under test is the one the feature rests on: a document that is wrong never draws a
 * half-page. It is refused with a reason a model can act on, and the page goes back to the last
 * copy that worked.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScreenDocumentTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun thePickerShipsAsADocument() {
        val doc = ScreenDocuments.bundled(context, ScreenDocuments.THEMESET_PICKER)
        assertNotNull("the picker's document ships in the APK", doc)
        doc!!
        assertEquals("themeset-picker", doc.id)
        assertEquals(
            listOf("strip", "note", "value", "strip", "actions", "strip", "themes"),
            doc.blocks.map { it.type },
        )
        // The words a document may only borrow: the note is a translated string, not a copy of it.
        assertEquals("theme_current_note", doc.blocks[1].textKey)
        assertNull(doc.blocks[1].text)
        assertEquals(listOf("paste", "export", "schema"), doc.blocks[4].actions)
    }

    @Test
    fun aDocumentSurvivesTheRoundTrip() {
        val doc = ScreenDocuments.bundled(context, ScreenDocuments.THEMESET_PICKER)!!
        val again = ScreenDocuments.parse(doc.toJson()).getOrThrow()
        assertEquals(doc.blocks, again.blocks)
        assertEquals(doc.id, again.id)
    }

    @Test
    fun aBlockThisBuildCannotDrawIsRefusedByName() {
        val reason = ScreenDocuments.parse(
            """{"id":"x","blocks":[{"type":"carousel"}]}""",
        ).exceptionOrNull()?.message
        assertNotNull(reason)
        assertTrue("the reason names the block: $reason", reason!!.contains("carousel"))
    }

    @Test
    fun anActionNothingDoesIsRefused() {
        val reason = ScreenDocuments.parse(
            """{"id":"x","blocks":[{"type":"actions","actions":["publish"]}]}""",
        ).exceptionOrNull()?.message
        assertTrue("the reason names the action: $reason", reason!!.contains("publish"))
    }

    @Test
    fun aRowOfNoActionsIsRefused() {
        val reason = ScreenDocuments.parse(
            """{"id":"x","blocks":[{"type":"actions","actions":[]}]}""",
        ).exceptionOrNull()?.message
        assertTrue("an empty action row draws nothing: $reason", reason!!.contains("none"))
    }

    @Test
    fun aWordTheAppCannotSayIsRefused() {
        val reason = ScreenDocuments.parse(
            """{"id":"x","blocks":[{"type":"note","text_key":"theme_imaginary_note"}]}""",
        ).exceptionOrNull()?.message
        assertTrue("the reason names the key: $reason", reason!!.contains("theme_imaginary_note"))
    }

    @Test
    fun aColourThatIsNeitherATokenNorAHexIsRefused() {
        val reason = ScreenDocuments.parse(
            """{"id":"x","blocks":[{"type":"strip","text":"Themes","colour":"mauve"}]}""",
        ).exceptionOrNull()?.message
        assertTrue("the reason names the colour: $reason", reason!!.contains("mauve"))
    }

    @Test
    fun aTokenAndALiteralAreBothAccepted() {
        val doc = ScreenDocuments.parse(
            """{"id":"x","blocks":[
                {"type":"strip","text":"Themes","colour":"primary"},
                {"type":"strip","text":"More","colour":"#FF8800","size":18}
            ]}""",
        ).getOrThrow()
        assertEquals("primary", doc.blocks[0].colour)
        assertEquals("#FF8800", doc.blocks[1].colour)
        assertEquals(18f, doc.blocks[1].size)
    }

    @Test
    fun aStoredDocumentReplacesTheBundledOne() {
        val edited = """{"id":"themeset-picker","blocks":[{"type":"strip","text":"My themes"}]}"""
        ScreenDocuments.write(context, edited).getOrThrow()
        val loaded = ScreenDocuments.load(context, ScreenDocuments.THEMESET_PICKER)!!
        assertEquals(listOf("strip"), loaded.blocks.map { it.type })
        assertEquals("My themes", loaded.blocks[0].text)
    }

    @Test
    fun anUnreadableStoredDocumentFallsBackToTheLastGoodOne() {
        // A good copy first, then a broken one over the top of it: the page keeps what it had.
        ScreenDocuments.write(
            context,
            """{"id":"themeset-picker","blocks":[{"type":"strip","text":"Last good"}]}""",
        ).getOrThrow()
        val dir = java.io.File(context.filesDir, "screens").apply { mkdirs() }
        java.io.File(dir, "themeset-picker.json").writeText("""{"id":"themeset-picker","blocks":[{""")

        val loaded = ScreenDocuments.load(context, ScreenDocuments.THEMESET_PICKER)
        assertNotNull("the page still draws", loaded)
        assertEquals("Last good", loaded!!.blocks[0].text)
    }

    @Test
    fun writingADocumentTheReaderRefusesChangesNothing() {
        val before = ScreenDocuments.load(context, ScreenDocuments.THEMESET_PICKER)!!
        val refused = ScreenDocuments.write(
            context,
            """{"id":"themeset-picker","blocks":[{"type":"carousel"}]}""",
        )
        assertTrue(refused.isFailure)
        val after = ScreenDocuments.load(context, ScreenDocuments.THEMESET_PICKER)!!
        assertEquals(before.blocks, after.blocks)
    }

    @Test
    fun aScreenDocumentIsNotAThemeset() {
        // The two files are separate on disk as well as in code: a themeset id never loads as a
        // screen, and a screen document carries no theme fields.
        val themeAsScreen: ScreenDocument? = runCatching {
            ScreenDocuments.parse(
                """{"id":"liquid-glass","blocks":[{"type":"strip","text":"Themes"}]}""",
            ).getOrThrow()
        }.getOrNull()
        assertNotNull("a document with the theme's id is still only a document", themeAsScreen)
        val picker = ScreenDocuments.bundled(context, ScreenDocuments.THEMESET_PICKER)!!
        assertTrue(picker.toJson().contains("\"blocks\""))
        assertTrue(!picker.toJson().contains("\"glass\""))
    }
}

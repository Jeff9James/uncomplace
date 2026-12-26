package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.json.Capability
import app.uncomplace.json.JsonItem
import app.uncomplace.json.JsonKind
import app.uncomplace.json.JsonStore
import app.uncomplace.json.ModOverlay
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The library, its one undo step, and what a modification is allowed to change.
 *
 * The undo promise is the one that matters: a document that was pasted and applied has to be one
 * tap from being gone, and the grants an app was given have to go with it.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class JsonStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun widget(id: String = "w") = JsonItem(
        id = id,
        name = "Widget $id",
        kind = JsonKind.WIDGET,
        json = """{"kind":"widget","id":"$id","content":{"type":"spacer"}}""",
    )

    @Test
    fun anAppliedDocumentIsInTheLibrary() {
        val store = JsonStore(context)
        store.put(widget(), "Applied")
        assertEquals(1, store.of(JsonKind.WIDGET).size)
        assertEquals("w", store.of(JsonKind.WIDGET).first().id)
    }

    @Test
    fun applyingTheSameIdAgainReplacesItInsteadOfDuplicating() {
        val store = JsonStore(context)
        store.put(widget(), "Applied")
        store.put(widget().copy(name = "Renamed"), "Applied again")
        assertEquals(1, store.of(JsonKind.WIDGET).size)
        assertEquals("Renamed", store.of(JsonKind.WIDGET).first().name)
    }

    @Test
    fun undoPutsTheLibraryBackAndThenHasNothingToUndo() {
        val store = JsonStore(context)
        assertFalse(store.canUndo())
        store.put(widget(), "Applied Widget w")
        assertTrue(store.canUndo())
        assertEquals("Applied Widget w", store.undoLabel)
        assertTrue(store.undo())
        assertTrue(store.items.isEmpty())
        assertFalse(store.canUndo())
    }

    @Test
    fun undoAlsoRestoresTheGrantsThatWentWithAnApp() {
        val store = JsonStore(context)
        val app = JsonItem(
            id = "a",
            name = "A",
            kind = JsonKind.APP,
            json = """{"kind":"app","id":"a","capabilities":["apps.launch"],"start":"main",
                       "screens":[{"id":"main","content":{"type":"spacer"}}]}""",
        )
        store.put(app, "Applied A")
        store.grant("a", Capability.LAUNCH_APPS)
        assertEquals(setOf("apps.launch"), store.granted("a"))
        store.put(widget(), "Applied Widget w")
        assertTrue(store.undo())
        // One step back is the state before the widget: the app and its grant are still there.
        assertEquals(setOf("apps.launch"), store.granted("a"))
        assertNotNull(store.items.firstOrNull { it.kind == JsonKind.APP })
        // There is exactly one undo step, and it has been spent.
        assertFalse(store.undo())
        assertTrue(store.granted("a").isNotEmpty())
    }

    @Test
    fun removingADocumentRemovesItsGrant() {
        val store = JsonStore(context)
        val app = JsonItem(id = "a", name = "A", kind = JsonKind.APP, json = "{}")
        store.put(app, "Applied A")
        store.grant("a", Capability.NOTIFY)
        store.remove(app)
        assertTrue(store.granted("a").isEmpty())
        assertTrue(store.of(JsonKind.APP).isEmpty())
    }

    @Test
    fun anAppKeepsItsOwnDataAcrossReadsAndGetsItCleared() {
        val store = JsonStore(context)
        store.setState("a", "days", "12")
        assertEquals("12", store.state("a")["days"])
        store.clearState("a")
        assertTrue(store.state("a").isEmpty())
    }

    @Test
    fun aDisabledDocumentStaysInTheLibraryButOutOfTheEnabledList() {
        val store = JsonStore(context)
        val item = widget()
        store.put(item, "Applied")
        store.setEnabled(item, false)
        assertTrue(store.enabled(JsonKind.WIDGET).isEmpty())
        assertEquals(1, store.of(JsonKind.WIDGET).size)
    }

    @Test
    fun aModificationHidesRenamesAndReSetsWithoutTouchingAnythingElse() {
        val mod = JsonItem(
            id = "tidy",
            name = "Tidy",
            kind = JsonKind.MOD,
            json = """{"kind":"mod","id":"tidy","ops":[
                {"op":"hide","package":"com.example.news"},
                {"op":"rename","package":"com.example.bank","label":"Bank"},
                {"op":"setting","key":"wallpaperBlur","value":"false"},
                {"op":"setting","key":"gridColumns","value":"5"}
            ]}""",
        )
        val overlay = ModOverlay.of(listOf(mod))
        assertEquals(setOf("com.example.news"), overlay.hidden)
        assertEquals("Bank", overlay.renamed["com.example.bank"])
        assertEquals(false, overlay.wallpaperBlur)
        assertEquals(5, overlay.gridColumns)
    }

    @Test
    fun aDisabledModificationChangesNothing() {
        val mod = JsonItem(
            id = "tidy",
            name = "Tidy",
            kind = JsonKind.MOD,
            json = """{"kind":"mod","id":"tidy","ops":[{"op":"hide","package":"com.x"}]}""",
            enabled = false,
        )
        assertTrue(ModOverlay.of(listOf(mod)).isEmpty)
    }

    @Test
    fun aBrokenModificationIsIgnoredRatherThanCrashingTheHomeScreen() {
        val mod = JsonItem(id = "bad", name = "Bad", kind = JsonKind.MOD, json = "{not json")
        assertTrue(ModOverlay.of(listOf(mod)).isEmpty)
    }

    /**
     * A document's declared starting values are what its screen shows the first time it is opened.
     * Before this, the screen read only what had been stored, so every {state.*} token drew empty
     * on a fresh app: a habit showed no box at all until something had written one.
     */
    @Test
    fun anAppShowsItsDeclaredStartingStateUntilItWritesItsOwn() {
        val store = JsonStore(context)
        val app = app.uncomplace.json.JsonDocs.validate(
            """{"schemaVersion":1,"kind":"app","id":"habits","name":"Habits",
                "capabilities":["app.state"],"state":{"h1":"[ ]"},"start":"main",
                "screens":[{"id":"main","title":"habits","content":
                  {"type":"text","text":"{state.h1}"}}]}""",
        ).model as app.uncomplace.json.JsonModel.App

        assertEquals("[ ]", store.stateFor(app)["h1"])

        store.setState("habits", "h1", "[x]")

        assertEquals("[x]", store.stateFor(app)["h1"])
        assertEquals("a stored value must win over a declared one", "[x]", store.stateFor(app)["h1"])
    }
}

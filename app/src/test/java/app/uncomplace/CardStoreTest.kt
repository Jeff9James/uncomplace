package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.capsule.cards.CapsuleCard
import app.uncomplace.capsule.cards.CardStore
import app.uncomplace.capsule.cards.CardStyle
import app.uncomplace.capsule.cards.CardTargetType
import app.uncomplace.capsule.cards.CardWidth
import app.uncomplace.capsule.cards.ShortcutKind
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * What the card store promises: a card comes back after a restart, an edit replaces the card
 * instead of adding a second one, and a field this build does not recognise costs the field rather
 * than the card.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CardStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun card(id: String, title: String) = CapsuleCard(
        id = id,
        kind = ShortcutKind.id,
        title = title,
        note = "note",
        targetType = CardTargetType.App.id,
        target = "com.example.player",
        width = CardWidth.Wide,
        style = CardStyle.Filled,
    )

    @Test
    fun `a saved card is read back by a fresh store`() {
        val store = CardStore(context)
        store.add(card("one", "Music"))

        val reopened = CardStore(context)
        assertEquals(1, reopened.cards.size)
        val saved = reopened.find("one")
        assertEquals("Music", saved?.title)
        assertEquals("note", saved?.note)
        assertEquals("com.example.player", saved?.target)
        assertEquals(CardWidth.Wide, saved?.width)
        assertEquals(CardStyle.Filled, saved?.style)
    }

    @Test
    fun `an edit replaces the card rather than adding a second one`() {
        val store = CardStore(context)
        store.add(card("one", "Music"))
        store.replace(card("one", "Player"))

        assertEquals(1, store.cards.size)
        assertEquals("Player", store.find("one")?.title)
    }

    @Test
    fun `deleting a card takes only that one`() {
        val store = CardStore(context)
        store.add(card("one", "Music"))
        store.add(card("two", "Camera"))
        store.remove("one")

        assertEquals(listOf("two"), store.cards.map { it.id })
        assertNull(store.find("one"))
    }

    @Test
    fun `order survives a restart`() {
        val store = CardStore(context)
        store.add(card("one", "Music"))
        store.add(card("two", "Camera"))
        store.move("two", -1)

        assertEquals(listOf("two", "one"), CardStore(context).cards.map { it.id })
    }

    @Test
    fun `a card with a width this build does not know keeps everything else`() {
        val json = JSONObject()
            .put("id", "one")
            .put("kind", ShortcutKind.id)
            .put("title", "Music")
            .put("width", "enormous")
            .put("style", "polished")
        val card = CardStore.decode(json)

        assertEquals("Music", card.title)
        assertEquals(CardWidth.Compact, card.width)
        assertEquals(CardStyle.Tonal, card.style)
    }
}

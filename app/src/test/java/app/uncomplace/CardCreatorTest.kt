package app.uncomplace

import app.uncomplace.capsule.cards.CapsuleCard
import app.uncomplace.capsule.cards.CardDraft
import app.uncomplace.capsule.cards.CardKind
import app.uncomplace.capsule.cards.CardKinds
import app.uncomplace.capsule.cards.CardOrder
import app.uncomplace.capsule.cards.CardProblem
import app.uncomplace.capsule.cards.CardStyle
import app.uncomplace.capsule.cards.CardTargetEntry
import app.uncomplace.capsule.cards.CardTargetInput
import app.uncomplace.capsule.cards.CardTargetType
import app.uncomplace.capsule.cards.CardTargets
import app.uncomplace.capsule.cards.CardTemplates
import app.uncomplace.capsule.cards.CardWidth
import app.uncomplace.capsule.cards.ContactNumbers
import app.uncomplace.capsule.cards.CardKinds as Kinds
import app.uncomplace.capsule.cards.ShortcutKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The card creator's rules, without a device.
 *
 * Two things are being protected here. A card that cannot work must not be savable, because a card
 * in the capsule that does nothing when it is tapped is worse than no card at all. And the kind
 * list is the extension point the barcode and slider cards arrive through, so an unregistered kind
 * has to be refused rather than drawn as an empty card.
 */
class CardCreatorTest {

    private fun card(id: String, title: String = "Music") = CapsuleCard(
        id = id,
        kind = ShortcutKind.id,
        title = title,
        targetType = CardTargetType.App.id,
        target = "com.example.player",
    )

    @Test
    fun `a shortcut needs an app before it can be saved`() {
        val draft = CardDraft(title = "Music")
        assertEquals(CardProblem.Builtin.NoApp, draft.problem())
        assertNull(draft.copy(target = "com.example.player").problem())
    }

    @Test
    fun `a card with no name is refused`() {
        val draft = CardDraft(title = "   ", target = "com.example.player")
        assertEquals(CardProblem.Builtin.NoTitle, draft.problem())
    }

    @Test
    fun `a website needs an address that is one`() {
        val draft = CardDraft(
            title = "Site",
            targetType = CardTargetType.Web,
            target = "not a website",
        )
        assertEquals(CardProblem.Builtin.BadWebsite, draft.problem())
        assertNull(draft.copy(target = "example.com").problem())
    }

    @Test
    fun `a bare domain gets https and a full address is left alone`() {
        assertEquals("https://example.com", CardTargets.normaliseUrl("example.com"))
        assertEquals("https://example.com/a/b", CardTargets.normaliseUrl("https://example.com/a/b"))
        assertEquals("http://example.com", CardTargets.normaliseUrl("  http://example.com  "))
    }

    @Test
    fun `an address with no host is not an address`() {
        assertNull(CardTargets.normaliseUrl(""))
        assertNull(CardTargets.normaliseUrl("   "))
        assertNull(CardTargets.normaliseUrl("localhost"))
        assertNull(CardTargets.normaliseUrl("https://"))
        assertNull(CardTargets.normaliseUrl("ftp://example.com"))
        assertNull(CardTargets.normaliseUrl(".com"))
    }

    @Test
    fun `saving tidies the address the person typed`() {
        val draft = CardDraft(
            title = "Site",
            targetType = CardTargetType.Web,
            target = " example.com/page ",
        )
        val card = draft.toCard("new")
        assertEquals("https://example.com/page", card.target)
        assertEquals("web", card.targetType)
        assertEquals("new", card.id)
    }

    @Test
    fun `an edited card keeps its id and a new card takes the one it is given`() {
        val edited = CardDraft(id = "kept", title = "Music", target = "com.example.player")
        assertEquals("kept", edited.toCard("ignored").id)
        val fresh = CardDraft(title = "Music", target = "com.example.player")
        assertEquals("given", fresh.toCard("given").id)
    }

    @Test
    fun `a kind this install does not have cannot be saved`() {
        val draft = CardDraft(kind = "barcode", title = "Loyalty")
        assertEquals(CardProblem.Builtin.UnknownKind, draft.problem())
    }

    @Test
    fun `a registered kind appears in the creator`() {
        val probe = object : CardKind {
            override val id: String = "probe"
            override val label: String = "Probe"
            override val blurb: String = "A kind that arrives from somewhere else."
            override val needsTarget: Boolean = false
            override val run: ((android.content.Context, CapsuleCard) -> Boolean)? = null
        }
        CardKinds.register(probe)
        assertTrue(CardKinds.all().any { it.id == "probe" })
        assertNull(CardDraft(kind = "probe", title = "Anything").problem())
    }

    @Test
    fun `a registered kind explains its own rule in its own words`() {
        val digitsOnly = object : CardKind {
            override val id: String = "digits"
            override val label: String = "Digits"
            override val blurb: String = "A kind with a rule of its own."
            override val needsTarget: Boolean = true
            override val targetEntry: CardTargetEntry = CardTargetEntry.Field(
                label = "Number",
                hint = "The number under the bars",
                input = CardTargetInput.Number,
            )
            override fun targetProblem(draft: CardDraft): CardProblem? = when {
                draft.target.isBlank() -> CardProblem.Builtin.NoTarget
                draft.target.any { !it.isDigit() } -> CardProblem.Custom("Digits only.")
                else -> null
            }
        }
        CardKinds.register(digitsOnly)

        assertEquals(
            CardProblem.Custom("Digits only."),
            CardDraft(kind = "digits", title = "Loyalty", target = "12a").problem(),
        )
        assertNull(CardDraft(kind = "digits", title = "Loyalty", target = "1234").problem())
    }

    @Test
    fun `a kind that says nothing gets the plain target rule`() {
        val plain = object : CardKind {
            override val id: String = "plain"
            override val label: String = "Plain"
            override val blurb: String = "A kind with no opinion."
            override val needsTarget: Boolean = true
        }
        CardKinds.register(plain)

        assertEquals(
            CardProblem.Builtin.NoTarget,
            CardDraft(kind = "plain", title = "Anything").problem(),
        )
        assertEquals(64, plain.cardHeightDp)
        assertNull(plain.face)
        assertNull(plain.run)
    }

    @Test
    fun `a contact card dials what a phone can dial`() {
        assertEquals("tel:+919819552985", ContactNumbers.telUri("+91 98195 52985"))
        assertEquals("tel:1234", ContactNumbers.telUri("(1234)"))
        assertEquals("tel:112", ContactNumbers.telUri("112"))
        assertNull(ContactNumbers.telUri(""))
        assertNull(ContactNumbers.telUri("Sam"))
        assertNull(ContactNumbers.telUri("12"))
    }

    @Test
    fun `a contact card refuses a target that is not a number`() {
        val draft = CardDraft(kind = "contact", title = "Sam", target = "Sam")
        assertEquals(
            CardProblem.Custom("That is not a number a phone can dial."),
            draft.problem(),
        )
        assertNull(draft.copy(target = "+91 98195 52985").problem())
    }

    @Test
    fun `a contact card with nothing picked says what to do`() {
        val draft = CardDraft(kind = "contact", title = "Sam")
        assertEquals(
            CardProblem.Custom("Pick a contact, or type a number."),
            draft.problem(),
        )
    }

    @Test
    fun `a widget card needs a widget picked`() {
        assertEquals(
            CardProblem.Custom("Pick a widget to show."),
            CardDraft(kind = "widget", title = "Weather").problem(),
        )
        assertNull(CardDraft(kind = "widget", title = "Weather", target = "42").problem())
    }

    @Test
    fun `the creator offers a shortcut, a contact and a widget`() {
        val ids = Kinds.all().map { it.id }
        assertTrue(ids.contains("shortcut"))
        assertTrue(ids.contains("contact"))
        assertTrue(ids.contains("widget"))
    }

    @Test
    fun `a widget card asks for its own height and draws itself`() {
        val widget = Kinds.find("widget")
        assertEquals(140, widget?.cardHeightDp)
        assertNotNull(widget?.face)
        assertNull(widget?.run)
    }

    @Test
    fun `a shortcut card draws the app it opens`() {
        val shortcut = Kinds.find("shortcut")
        assertNotNull(shortcut?.face)
        assertNotNull(shortcut?.run)
    }

    @Test
    fun `moving a card keeps it inside the strip`() {
        val cards = listOf(card("a"), card("b"), card("c"))
        assertEquals(listOf("b", "a", "c"), CardOrder.move(cards, "a", 1).map { it.id })
        assertEquals(listOf("a", "b", "c"), CardOrder.move(cards, "a", -1).map { it.id })
        assertEquals(listOf("a", "c", "b"), CardOrder.move(cards, "b", 5).map { it.id })
        assertEquals(listOf("a", "b", "c"), CardOrder.move(cards, "missing", 1).map { it.id })
    }

    @Test
    fun `every template offered can be saved once it is pointed at something`() {
        val templates = CardTemplates.available()
        assertTrue(templates.isNotEmpty())
        templates.forEach { template ->
            assertNotNull(CardKinds.find(template.kind))
            val draft = CardDraft.of(template)
            val target = when (draft.targetType) {
                CardTargetType.App -> "com.example.player"
                CardTargetType.Web -> "example.com"
            }
            assertNull(template.name, draft.copy(target = target).problem())
        }
    }

    @Test
    fun `a template is a draft that already looks finished`() {
        val wide = CardTemplates.ready.first { it.id == "wide-shortcut" }
        val draft = CardDraft.of(wide)
        assertEquals(CardWidth.Wide, draft.width)
        assertEquals(CardStyle.Filled, draft.style)
        assertNull(draft.id)
    }
}

package app.uncomplace.capsule.cards

import android.content.Context

/**
 * A kind of card the creator can make.
 *
 * This is the one extension point in the feature. The creator, the store and the strip know a
 * card by its [id] and nothing else, so a kind that arrives later - a barcode card, a slider card -
 * is one `CardKinds.register(...)` call and no edit to any file here. A kind that only draws
 * itself (a barcode is read, not tapped) leaves [run] null and the strip draws it without a click
 * action; a kind that does something supplies [run].
 */
interface CardKind {

    /** Stored with the card. Never change an id once it has shipped. */
    val id: String

    /** What the creator calls this kind. */
    val label: String

    /** One line under the label in the creator. */
    val blurb: String

    /** Whether the creator has to point the card at something before it can be saved. */
    val needsTarget: Boolean

    /** What tapping the card runs, or null for a kind that only draws itself. */
    val run: ((Context, CapsuleCard) -> Boolean)?
}

/** Every kind this install knows, in the order the creator offers them. */
object CardKinds {

    private val registered = LinkedHashMap<String, CardKind>()

    init {
        register(ShortcutKind)
    }

    fun register(kind: CardKind) {
        registered[kind.id] = kind
    }

    fun find(id: String?): CardKind? = if (id == null) null else registered[id]

    fun isRegistered(id: String?): Boolean = id != null && registered.containsKey(id)

    fun all(): List<CardKind> = registered.values.toList()
}

/** The kind the creator itself makes: a card that opens one app or one website. */
object ShortcutKind : CardKind {

    override val id: String = "shortcut"
    override val label: String = "Shortcut"
    override val blurb: String = "Opens one app, or one website, in a single tap."
    override val needsTarget: Boolean = true
    override val run: ((Context, CapsuleCard) -> Boolean)? =
        { context, card -> CardRunner.openShortcut(context, card) }
}

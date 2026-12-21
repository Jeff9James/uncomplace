package app.uncomplace.capsule.cards

/**
 * One card the person made for the capsule: a shortcut they use every day, a template they
 * dropped in, or a kind another part of the app registers.
 *
 * This is plain data, and everything that decides whether a card is valid is a pure function in
 * this file, so the rules are tested on the JVM instead of on a phone. The capsule draws these;
 * [CardStore] keeps them; [CardKinds] says which kinds this install knows.
 */
data class CapsuleCard(
    val id: String,
    val kind: String,
    val title: String,
    val note: String = "",
    val targetType: String = "",
    val target: String = "",
    val width: CardWidth = CardWidth.Compact,
    val style: CardStyle = CardStyle.Tonal,
) {
    /** Whether this card is one the creator itself makes, as opposed to a registered kind. */
    val isShortcut: Boolean get() = kind == ShortcutKind.id
}

/** How wide a card is drawn inside the capsule's expanded card. */
enum class CardWidth(val id: String, val label: String, val widthDp: Int) {
    Compact("compact", "Compact", 148),
    Wide("wide", "Wide", 300),
    ;

    companion object {
        fun fromId(id: String?): CardWidth = entries.firstOrNull { it.id == id } ?: Compact
    }
}

/** How a card is drawn. This is the whole difference between most templates. */
enum class CardStyle(val id: String, val label: String) {
    Tonal("tonal", "Tonal"),
    Filled("filled", "Filled"),
    Outlined("outlined", "Outlined"),
    ;

    companion object {
        fun fromId(id: String?): CardStyle = entries.firstOrNull { it.id == id } ?: Tonal
    }
}

/** What a shortcut points at. */
enum class CardTargetType(val id: String, val label: String) {
    App("app", "An app"),
    Web("web", "A website"),
    ;

    companion object {
        fun fromId(id: String?): CardTargetType = entries.firstOrNull { it.id == id } ?: App
    }
}

/**
 * Why a draft cannot be saved yet. The message is what the creator shows under the fields.
 *
 * [Builtin] is the vocabulary the creator itself has. [Custom] is how a kind that arrives later
 * says its own rule in its own words, which a closed enum could not do: a barcode that refuses
 * letters has to be able to say so.
 */
sealed interface CardProblem {

    val message: String

    enum class Builtin(override val message: String) : CardProblem {
        UnknownKind("This install does not have that kind of card."),
        NoTitle("Give the card a name."),
        NoTarget("Point the card at something."),
        NoApp("Pick an app for the card to open."),
        NoWebsite("Type the website's address."),
        BadWebsite("That is not an address. Use a full one, like https://example.com."),
    }

    data class Custom(override val message: String) : CardProblem
}

/**
 * How the creator asks for what a card points at. A kind declares this rather than being special
 * cased in the editor, so the editor never has to know which kind it is drawing a form for.
 */
sealed interface CardTargetEntry {

    /** One text field: the label above it, the hint in it, and the keyboard it wants. */
    data class Field(
        val label: String,
        val hint: String = "",
        val input: CardTargetInput = CardTargetInput.Text,
    ) : CardTargetEntry

    /** The shortcut kind's own: the app picker, or a website address. */
    data object AppOrWeb : CardTargetEntry

    /** A contact card's own: pick someone from the phone's contacts, or type the number. */
    data object Contact : CardTargetEntry

    /** A widget card's own: the system's list of widgets, bound to the capsule's own host. */
    data object Widget : CardTargetEntry
}

/**
 * What a phone can actually dial. A contact picked from the address book arrives with spaces,
 * brackets and dashes in it; a card that stored those would still work, but a card whose number
 * came from a hand would not, so the number is reduced to what a dialler accepts.
 */
object ContactNumbers {

    /** The tel: URI for a number a phone can dial, or null when it is not one. */
    fun telUri(raw: String): String? {
        val kept = raw.filter { it.isDigit() || it == '+' || it == '*' || it == '#' }
        if (kept.count { it.isDigit() } < 3) return null
        return "tel:$kept"
    }
}

/** What a target field is asking for, in words the model can use without naming a UI toolkit. */
enum class CardTargetInput(val label: String) {
    Text("text"),
    Number("number"),
    Phone("phone"),
}

/** A website address, tidied, or null when it is not one. */
object CardTargets {

    /**
     * A bare domain gets https:// put in front of it; anything without a host and a dot in that
     * host is refused. The check is on the address the person typed, not on whether the site
     * answers: a launcher cannot promise a page is up, only that the intent it fires is one.
     */
    fun normaliseUrl(raw: String): String? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return null
        val withScheme = when {
            trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            trimmed.startsWith("http://", ignoreCase = true) -> trimmed
            else -> "https://$trimmed"
        }
        val rest = withScheme.substringAfter("://", "")
        if (rest.isEmpty()) return null
        val host = rest.substringBefore('/').substringBefore('?').substringBefore('#')
        if (host.length < 3) return null
        if (!host.contains('.')) return null
        if (host.startsWith('.') || host.endsWith('.')) return null
        if (host.any { it.isWhitespace() }) return null
        return withScheme
    }
}

/**
 * The creator's state before it is a card. A card is saved only when [problem] answers null, so
 * there is one place that decides what a usable card is.
 */
data class CardDraft(
    val id: String? = null,
    val kind: String = ShortcutKind.id,
    val title: String = "",
    val note: String = "",
    val targetType: CardTargetType = CardTargetType.App,
    val target: String = "",
    val width: CardWidth = CardWidth.Compact,
    val style: CardStyle = CardStyle.Tonal,
) {

    /**
     * Null when the draft can be saved, otherwise the one thing that stops it. The name and the
     * kind are the creator's own business; what counts as a usable target belongs to the kind, so
     * it is asked rather than assumed.
     */
    fun problem(): CardProblem? {
        val spec = CardKinds.find(kind) ?: return CardProblem.Builtin.UnknownKind
        if (title.isBlank()) return CardProblem.Builtin.NoTitle
        if (!spec.needsTarget) return null
        return spec.targetProblem(this)
    }

    /** The card this draft saves to. A new card takes [newId]; an edited one keeps its own. */
    fun toCard(newId: String): CapsuleCard {
        val needsTarget = CardKinds.find(kind)?.needsTarget == true
        return CapsuleCard(
            id = id ?: newId,
            kind = kind,
            title = title.trim(),
            note = note.trim(),
            targetType = if (needsTarget) targetType.id else "",
            target = if (needsTarget && targetType == CardTargetType.Web) {
                CardTargets.normaliseUrl(target) ?: ""
            } else {
                target.trim()
            },
            width = width,
            style = style,
        )
    }

    companion object {

        fun of(card: CapsuleCard): CardDraft = CardDraft(
            id = card.id,
            kind = card.kind,
            title = card.title,
            note = card.note,
            targetType = CardTargetType.fromId(card.targetType.ifBlank { null }),
            target = card.target,
            width = card.width,
            style = card.style,
        )

        fun of(template: CardTemplate): CardDraft = CardDraft(
            kind = template.kind,
            title = template.title,
            note = template.note,
            targetType = template.targetType,
            width = template.width,
            style = template.style,
        )
    }
}

/** Moving a card along the strip. */
object CardOrder {

    /** [cards] with the card [id] moved by [delta] places, kept inside the ends. */
    fun move(cards: List<CapsuleCard>, id: String, delta: Int): List<CapsuleCard> {
        val index = cards.indexOfFirst { it.id == id }
        if (index < 0) return cards
        val target = (index + delta).coerceIn(0, cards.lastIndex)
        if (target == index) return cards
        val mutable = cards.toMutableList()
        val card = mutable.removeAt(index)
        mutable.add(target, card)
        return mutable
    }
}

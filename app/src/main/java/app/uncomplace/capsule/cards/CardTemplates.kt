package app.uncomplace.capsule.cards

/**
 * A ready-made card. A template is a card that is already designed - its look, its width and the
 * words on it - and the person only points it at an app or a website.
 *
 * The templates are data, not code: [CardTemplates.available] drops the ones whose kind this
 * install does not have, so a template never appears as a card that cannot be made.
 */
data class CardTemplate(
    val id: String,
    val name: String,
    val blurb: String,
    val kind: String = ShortcutKind.id,
    val title: String,
    val note: String = "",
    val targetType: CardTargetType = CardTargetType.App,
    val width: CardWidth = CardWidth.Compact,
    val style: CardStyle = CardStyle.Tonal,
)

object CardTemplates {

    val ready: List<CardTemplate> = listOf(
        CardTemplate(
            id = "music",
            name = "Music",
            blurb = "A filled card for the player you actually use.",
            title = "Music",
            note = "Play something",
            style = CardStyle.Filled,
        ),
        CardTemplate(
            id = "camera",
            name = "Camera",
            blurb = "One tap to the camera, before the moment goes.",
            title = "Camera",
            note = "Point and shoot",
            style = CardStyle.Tonal,
        ),
        CardTemplate(
            id = "notes",
            name = "Notes",
            blurb = "An outlined card that stays out of the way.",
            title = "Notes",
            note = "Write it down",
            style = CardStyle.Outlined,
        ),
        CardTemplate(
            id = "maps",
            name = "Maps",
            blurb = "Getting somewhere, one tap from the capsule.",
            title = "Maps",
            note = "Where to",
            style = CardStyle.Tonal,
        ),
        CardTemplate(
            id = "website",
            name = "Website",
            blurb = "A wide card that opens a page instead of an app.",
            title = "Website",
            note = "",
            targetType = CardTargetType.Web,
            width = CardWidth.Wide,
            style = CardStyle.Outlined,
        ),
        CardTemplate(
            id = "wide-shortcut",
            name = "Wide shortcut",
            blurb = "The wide card, for a name worth reading at a glance.",
            title = "Shortcut",
            note = "",
            width = CardWidth.Wide,
            style = CardStyle.Filled,
        ),
    )

    fun find(id: String): CardTemplate? = ready.firstOrNull { it.id == id }

    /** The templates this install can actually make, in the order they are offered. */
    fun available(): List<CardTemplate> = ready.filter { CardKinds.isRegistered(it.kind) }
}

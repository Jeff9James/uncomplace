package app.uncomplace.capsule.cards

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * A kind of card the creator can make.
 *
 * This is the one extension point in the feature. The creator, the store and the strip know a
 * card by its [id] and ask the kind for everything else: how its target is asked for, how tall it
 * is drawn, what it draws, what tapping it runs, and what is wrong with what the person typed.
 * A kind that arrives later is one `CardKinds.register(...)` call and no edit to any file here.
 *
 * Every member past [needsTarget] has a default, so a kind states only what it actually has an
 * opinion about. A kind that only draws itself (a barcode is read, not tapped) leaves [run] null
 * and the strip draws it without a tap action.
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

    /** How the creator asks for that something: a field of the kind's own, or the app/website pair. */
    val targetEntry: CardTargetEntry get() = CardTargetEntry.Field("Target")

    /** How tall the card is drawn. A barcode that has to be scanned needs more than a shortcut. */
    val cardHeightDp: Int get() = 64

    /** What the card draws inside its tile, or null for the plain name and line under it. */
    val face: (@Composable (CapsuleCard, Modifier) -> Unit)? get() = null

    /** What tapping the card runs, or null for a kind that only draws itself. */
    val run: ((Context, CapsuleCard) -> Boolean)? get() = null

    /**
     * What is wrong with the draft's target, in this kind's own words. The default refuses an
     * empty one; a kind with a rule of its own answers with [CardProblem.Custom] so it can say
     * what the rule is instead of borrowing a sentence about apps.
     */
    fun targetProblem(draft: CardDraft): CardProblem? =
        if (draft.target.isBlank()) CardProblem.Builtin.NoTarget else null
}

/** Every kind this install knows, in the order the creator offers them. */
object CardKinds {

    private val registered = LinkedHashMap<String, CardKind>()

    init {
        register(ShortcutKind)
        register(ContactKind)
        register(WidgetKind)
        register(TogglesKind)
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
    override val targetEntry: CardTargetEntry = CardTargetEntry.AppOrWeb
    override val face: (@Composable (CapsuleCard, Modifier) -> Unit)? =
        { card, modifier -> ShortcutFace(card, modifier) }
    override val run: ((Context, CapsuleCard) -> Boolean)? =
        { context, card -> CardRunner.openShortcut(context, card) }

    /** The two ways a shortcut points somewhere, each with the reason it can be refused. */
    override fun targetProblem(draft: CardDraft): CardProblem? = when (draft.targetType) {
        CardTargetType.App -> if (draft.target.isBlank()) CardProblem.Builtin.NoApp else null
        CardTargetType.Web -> when {
            draft.target.isBlank() -> CardProblem.Builtin.NoWebsite
            CardTargets.normaliseUrl(draft.target) == null -> CardProblem.Builtin.BadWebsite
            else -> null
        }
    }
}

/**
 * The contact card: one person, one tap, and the dialler opens with their number already in it.
 *
 * It dials rather than calls. Placing the call itself needs the call permission and takes the
 * phone away from the person; the dialler puts the number in front of them and lets them decide,
 * which is what a card on a home screen should do.
 */
object ContactKind : CardKind {

    override val id: String = "contact"
    override val label: String = "Contact"
    override val blurb: String = "One person: the dialler opens with their number in it."
    override val needsTarget: Boolean = true
    override val targetEntry: CardTargetEntry = CardTargetEntry.Contact
    override val face: (@Composable (CapsuleCard, Modifier) -> Unit)? =
        { card, modifier -> ContactFace(card, modifier) }
    override val run: ((Context, CapsuleCard) -> Boolean)? =
        { context, card -> CardRunner.dial(context, card.target) }

    override fun targetProblem(draft: CardDraft): CardProblem? = when {
        draft.target.isBlank() -> CardProblem.Custom("Pick a contact, or type a number.")
        ContactNumbers.telUri(draft.target) == null ->
            CardProblem.Custom("That is not a number a phone can dial.")
        else -> null
    }
}

/**
 * The widget card: a real home-screen widget, drawn inside the capsule.
 *
 * It is the capsule's own widget, bound to the capsule's own host (see [CapsuleWidgets]), not a
 * second view of one on the home screen. Tapping is the widget's own business, so the card has no
 * run of its own; whether a provider will draw inside a window that is not an activity's is the
 * provider's answer, and the ones that refuse draw their own error.
 */
object WidgetKind : CardKind {

    override val id: String = "widget"
    override val label: String = "Widget"
    override val blurb: String = "A real home-screen widget, drawn inside the capsule."
    override val needsTarget: Boolean = true
    override val targetEntry: CardTargetEntry = CardTargetEntry.Widget
    override val cardHeightDp: Int = 140
    override val face: (@Composable (CapsuleCard, Modifier) -> Unit)? =
        { card, modifier -> WidgetFace(card, modifier) }

    override fun targetProblem(draft: CardDraft): CardProblem? =
        if (draft.target.toIntOrNull() == null) {
            CardProblem.Custom("Pick a widget to show.")
        } else {
            null
        }
}

/**
 * The toggles card: the phone's quick settings, in the capsule.
 *
 * Sensu's row asked for quick settings as a capsule card, and the capsule had shortcut, contact
 * and widget cards but no way to reach a toggle from it. Each toggle here runs the one-handed
 * mode's own action, so there is no second implementation of "turn the flashlight on" anywhere in
 * the app, and a toggle that needs a grant says which one instead of doing nothing.
 *
 * The card has no target: a toggles card is the same six switches on every phone.
 */
object TogglesKind : CardKind {

    override val id: String = "toggles"
    override val label: String = "Toggles"
    override val blurb: String = "Six switches: flashlight, Do Not Disturb, Bluetooth, Wi-Fi, " +
        "airplane mode and auto-rotate."
    override val needsTarget: Boolean = false
    override val cardHeightDp: Int = 96
    override val face: (@Composable (CapsuleCard, Modifier) -> Unit)? =
        { card, modifier -> TogglesFace(card, modifier) }
    override val run: ((Context, CapsuleCard) -> Boolean)? = null

    override fun targetProblem(draft: CardDraft): CardProblem? = null
}

/** The six toggles, in the order the card draws them, each one an action that already exists. */
val CapsuleToggles: List<Pair<String, app.uncomplace.data.OneHandedAction>> = listOf(
    "Flashlight" to app.uncomplace.data.OneHandedAction.FLASHLIGHT,
    "Do Not Disturb" to app.uncomplace.data.OneHandedAction.DO_NOT_DISTURB,
    "Bluetooth" to app.uncomplace.data.OneHandedAction.BLUETOOTH,
    "Wi-Fi" to app.uncomplace.data.OneHandedAction.WIFI,
    "Airplane" to app.uncomplace.data.OneHandedAction.AIRPLANE,
    "Rotate" to app.uncomplace.data.OneHandedAction.AUTO_ROTATE,
)

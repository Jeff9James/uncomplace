package app.uncomplace.capsule.cards

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * The cards this install has, in the order they are drawn.
 *
 * They are kept as JSON in the app's own preferences rather than in the theme or the widget store:
 * a card belongs to the capsule, not to a look, and it survives a theme change and a reboot
 * without either of them having to know about it. [cards] is Compose state, so the overlay redraws
 * the moment the creator page saves a card.
 */
class CardStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var cards by mutableStateOf(read())
        private set

    fun add(card: CapsuleCard) {
        cards = cards + card
        write()
    }

    /** Replace the card with the same id. A card that is not there is left alone. */
    fun replace(card: CapsuleCard) {
        cards = cards.map { existing -> if (existing.id == card.id) card else existing }
        write()
    }

    fun remove(id: String) {
        cards = cards.filterNot { it.id == id }
        write()
    }

    fun move(id: String, delta: Int) {
        cards = CardOrder.move(cards, id, delta)
        write()
    }

    fun find(id: String): CapsuleCard? = cards.firstOrNull { it.id == id }

    /** A short id, only ever compared, never parsed. */
    fun newId(): String = UUID.randomUUID().toString().replace("-", "").take(10)

    private fun read(): List<CapsuleCard> {
        val raw = prefs.getString(KEY_CARDS, null) ?: return emptyList()
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        return (0 until array.length()).mapNotNull { index ->
            val entry = array.optJSONObject(index) ?: return@mapNotNull null
            decode(entry)
        }
    }

    private fun write() {
        val array = JSONArray()
        cards.forEach { card -> array.put(encode(card)) }
        prefs.edit().putString(KEY_CARDS, array.toString()).apply()
    }

    companion object {

        private const val PREFS = "uncomplace.capsule.cards"
        private const val KEY_CARDS = "cards"

        fun encode(card: CapsuleCard): JSONObject = JSONObject()
            .put("id", card.id)
            .put("kind", card.kind)
            .put("title", card.title)
            .put("note", card.note)
            .put("targetType", card.targetType)
            .put("target", card.target)
            .put("width", card.width.id)
            .put("style", card.style.id)

        /**
         * A card read back from storage. A field this build does not recognise falls back to the
         * default rather than dropping the card: a card whose width was renamed should still be
         * there after the update.
         */
        fun decode(json: JSONObject): CapsuleCard = CapsuleCard(
            id = json.optString("id"),
            kind = json.optString("kind"),
            title = json.optString("title"),
            note = json.optString("note"),
            targetType = json.optString("targetType"),
            target = json.optString("target"),
            width = CardWidth.fromId(json.optString("width")),
            style = CardStyle.fromId(json.optString("style")),
        )
    }
}

/**
 * One store per process. The overlay is drawn by a service and the creator is an activity, and
 * they are the same app, so they have to be looking at the same list - otherwise a card saved in
 * the creator would not appear in the capsule until the next restart.
 */
object CardRuntime {

    @Volatile
    private var shared: CardStore? = null

    fun store(context: Context): CardStore =
        shared ?: CardStore(context.applicationContext).also { shared = it }
}

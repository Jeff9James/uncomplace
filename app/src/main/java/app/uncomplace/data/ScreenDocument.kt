package app.uncomplace.data

import android.content.Context
import android.util.Log
import org.json.JSONObject

/**
 * A screen, written down as a document instead of as code.
 *
 * The point is that a screen's shape - what is on it, in what order, in whose words - is data the
 * app reads, so a model can rewrite one screen by rewriting one document, with no build and no
 * release. The renderer knows a fixed set of block types; a document that asks for a type the
 * renderer cannot draw is not a good document, and it is refused rather than drawn as a gap.
 *
 * A screen document is not a themeset. A themeset says what the app looks like everywhere; a
 * screen document says what one page of it contains. They are separate files, read by separate
 * code, and editing one never touches the other.
 */
data class ScreenDocument(
    val id: String,
    val version: Int,
    val blocks: List<ScreenBlock>,
) {
    /** The document as it is stored: the same shape [ScreenDocuments.parse] reads. */
    fun toJson(): String = JSONObject().apply {
        put("id", id)
        put("version", version)
        put("blocks", org.json.JSONArray().apply {
            blocks.forEach { block ->
                put(JSONObject().apply {
                    put("type", block.type)
                    block.text?.let { put("text", it) }
                    block.textKey?.let { put("text_key", it) }
                    block.source?.let { put("source", it) }
                    if (block.actions.isNotEmpty()) put("actions", org.json.JSONArray(block.actions))
                    block.colour?.let { put("colour", it) }
                    block.size?.let { put("size", it) }
                    if (!block.preview) put("preview", false)
                })
            }
        })
    }.toString(2)
}

/**
 * One entry on a screen.
 *
 * [text] is what the block says. [source] is what it reads when it shows a value rather than
 * words - `current.name` is the themeset in force. [actions] names the buttons a row of actions
 * carries, so a document can drop one without the code changing. [colour] and [size] are the
 * block's own overrides: a colour token the theme defines, or a `#RRGGBB` literal, and a text size
 * in sp.
 */
data class ScreenBlock(
    val type: String,
    val text: String? = null,
    /**
     * A word the app already says, by key, so a translated page stays translated when its document
     * is rewritten. A document carries literal [text] only for words that are not translated
     * anywhere else yet, which is how the section headers already work.
     */
    val textKey: String? = null,
    val source: String? = null,
    val actions: List<String> = emptyList(),
    val colour: String? = null,
    val size: Float? = null,
    val preview: Boolean = true,
)

object ScreenDocuments {

    private const val TAG = "uncomplace"

    /** The themeset picker. The first screen to be described this way, because it is the proof. */
    const val THEMESET_PICKER = "themeset-picker"

    /** Every block type the renderer draws. A document naming anything else is refused. */
    val BLOCK_TYPES = setOf("strip", "note", "value", "actions", "themes")

    /** Every action a document may name, so a button with nothing behind it cannot be written. */
    val ACTIONS = setOf("paste", "export", "schema")

    /** Every word a document may ask for by key, so it cannot ask for one the app cannot say. */
    val TEXT_KEYS = setOf("theme_current_note")

    /** The colours a block may name: the theme's own tokens, or a literal. */
    val COLOURS = setOf("primary", "onSurface", "onSurfaceVariant")

    private const val DIR = "screens"

    /**
     * Read a document, or say why it could not be read.
     *
     * The reasons are the point: a model that edits a document has to be told what it got wrong,
     * and "invalid JSON" on its own is not enough to fix it.
     */
    fun parse(json: String): Result<ScreenDocument> = runCatching {
        val root = JSONObject(json)
        val id = root.optString("id").takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("no id")
        val version = if (root.has("version")) root.getInt("version") else 1
        val array = root.optJSONArray("blocks")
            ?: throw IllegalArgumentException("no blocks")
        if (array.length() == 0) throw IllegalArgumentException("blocks is empty")
        val blocks = (0 until array.length()).map { index ->
            val entry = array.optJSONObject(index)
                ?: throw IllegalArgumentException("block $index is not an object")
            val type = entry.optString("type").takeIf { it.isNotBlank() }
                ?: throw IllegalArgumentException("block $index has no type")
            if (type !in BLOCK_TYPES) {
                throw IllegalArgumentException("block $index is a \"$type\", which this build cannot draw")
            }
            val actions = entry.optJSONArray("actions")?.let { list ->
                (0 until list.length()).map { list.getString(it) }
            }.orEmpty()
            actions.firstOrNull { it !in ACTIONS }?.let {
                throw IllegalArgumentException("block $index asks for the action \"$it\", which nothing here does")
            }
            if (type == "actions" && actions.isEmpty()) {
                throw IllegalArgumentException("block $index is a row of actions with none named")
            }
            val textKey = entry.optString("text_key").takeIf { it.isNotBlank() }
            textKey?.let {
                if (it !in TEXT_KEYS) {
                    throw IllegalArgumentException("block $index asks for the words \"$it\", which this build has none of")
                }
            }
            val colour = entry.optString("colour").takeIf { it.isNotBlank() }
            colour?.let {
                if (it !in COLOURS && !it.startsWith("#")) {
                    throw IllegalArgumentException("block $index asks for the colour \"$it\", which is neither a token nor a #RRGGBB")
                }
            }
            ScreenBlock(
                type = type,
                text = entry.optString("text").takeIf { it.isNotBlank() },
                textKey = textKey,
                source = entry.optString("source").takeIf { it.isNotBlank() },
                actions = actions,
                colour = colour,
                size = if (entry.has("size")) entry.getDouble("size").toFloat() else null,
                preview = if (entry.has("preview")) entry.getBoolean("preview") else true,
            )
        }
        ScreenDocument(id = id, version = version, blocks = blocks)
    }

    /** The document that ships in the APK. */
    fun bundled(context: Context, id: String): ScreenDocument? = runCatching {
        val text = context.assets.open("$DIR/$id.json").bufferedReader().use { it.readText() }
        parse(text).getOrThrow()
    }.onFailure { Log.w(TAG, "screen document $id: nothing bundled ($it)") }.getOrNull()

    /** A document written over the bundled one, which is how an edit lands without a build. */
    fun stored(context: Context, id: String): ScreenDocument? = runCatching {
        val file = java.io.File(context.filesDir, "$DIR/$id.json")
        if (!file.exists()) return null
        parse(file.readText()).getOrThrow()
    }.onFailure { Log.w(TAG, "screen document $id: the stored copy was refused ($it)") }.getOrNull()

    /**
     * The document to draw.
     *
     * A stored document wins over the bundled one; a stored document that does not parse loses to
     * the last copy that did, and that copy is what is drawn. A page never disappears because a
     * model wrote something wrong: it goes back to what it last was, and the log says why.
     */
    fun load(context: Context, id: String): ScreenDocument? {
        stored(context, id)?.let { return it.also { remember(context, it) } }
        val file = java.io.File(context.filesDir, "$DIR/$id.json")
        if (file.exists()) {
            lastGood(context, id)?.let {
                Log.w(TAG, "screen document $id: the stored copy is unreadable, drawing the last good one")
                return it
            }
        }
        return bundled(context, id)?.also { remember(context, it) }
    }

    /** Write a document in place of the one in force, and keep it as the last good copy. */
    fun write(context: Context, json: String): Result<ScreenDocument> = parse(json).onSuccess { doc ->
        val dir = java.io.File(context.filesDir, DIR).apply { mkdirs() }
        java.io.File(dir, "${doc.id}.json").writeText(doc.toJson())
        remember(context, doc)
        Log.i(TAG, "screen document ${doc.id}: written, ${doc.blocks.size} blocks")
    }

    private fun remember(context: Context, doc: ScreenDocument) {
        runCatching {
            val dir = java.io.File(context.filesDir, "$DIR/last-good").apply { mkdirs() }
            java.io.File(dir, "${doc.id}.json").writeText(doc.toJson())
        }
    }

    private fun lastGood(context: Context, id: String): ScreenDocument? = runCatching {
        val file = java.io.File(context.filesDir, "$DIR/last-good/$id.json")
        if (!file.exists()) return null
        parse(file.readText()).getOrThrow()
    }.getOrNull()
}

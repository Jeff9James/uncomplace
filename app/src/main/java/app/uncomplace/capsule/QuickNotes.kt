package app.uncomplace.capsule

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.net.URLDecoder
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** One scratch note, as it was written from the notch. */
data class QuickNote(val id: String, val text: String, val createdAt: Long)

/**
 * The notes the notch writes, as pure list operations, so the rules can be tested without a
 * device: newest first, empty text is not a note, and the list has a ceiling.
 */
object QuickNotes {

    const val MAX_NOTES = 20
    const val MAX_LENGTH = 2000

    /** A new note goes to the front; text that is only whitespace is not a note at all. */
    fun add(notes: List<QuickNote>, id: String, text: String, now: Long): List<QuickNote> {
        val clean = clean(text) ?: return notes
        return (listOf(QuickNote(id, clean, now)) + notes.filterNot { it.id == id }).take(MAX_NOTES)
    }

    /** Editing a note to nothing deletes it: a blank row is not something anyone meant to keep. */
    fun update(notes: List<QuickNote>, id: String, text: String): List<QuickNote> {
        val clean = clean(text) ?: return notes.filterNot { it.id == id }
        return notes.map { if (it.id == id) it.copy(text = clean) else it }
    }

    fun remove(notes: List<QuickNote>, id: String): List<QuickNote> = notes.filterNot { it.id == id }

    /** The one line a collapsed note shows. */
    fun firstLine(note: QuickNote, limit: Int = 64): String {
        val line = note.text.lineSequence().firstOrNull { it.isNotBlank() }?.trim().orEmpty()
        return if (line.length <= limit) line else line.take(limit - 1).trimEnd() + "\u2026"
    }

    /** The stamp beside a note: the day and the minute it was written. */
    fun stamp(millis: Long, locale: Locale = Locale.getDefault()): String =
        SimpleDateFormat("d MMM \u00B7 HH:mm", locale).format(Date(millis))

    fun encode(notes: List<QuickNote>): String = notes.joinToString("\n") { note ->
        listOf(note.id, note.createdAt.toString(), URLEncoder.encode(note.text, "UTF-8"))
            .joinToString("\t")
    }

    fun decode(raw: String?): List<QuickNote> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val parts = line.split("\t")
            val created = parts.getOrNull(1)?.toLongOrNull()
            if (parts.size >= 3 && created != null) {
                QuickNote(parts[0], unescape(parts[2]), created)
            } else {
                null
            }
        }.take(MAX_NOTES)
    }

    private fun clean(text: String): String? = text.trim().take(MAX_LENGTH).ifEmpty { null }

    private fun unescape(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}

/**
 * The notes themselves, kept in the capsule's own preferences and exposed as Compose state so the
 * panel redraws the moment one is saved.
 */
class QuickNotesStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var notes by mutableStateOf(QuickNotes.decode(prefs.getString(KEY_NOTES, null)))
        private set

    /** Returns the new note's id, or null when there was nothing to save. */
    fun add(text: String, now: Long = System.currentTimeMillis()): String? {
        val id = "n" + now.toString(36) + "-" + notes.size
        val next = QuickNotes.add(notes, id, text, now)
        if (next == notes) return null
        save(next)
        return id
    }

    fun update(id: String, text: String) = save(QuickNotes.update(notes, id, text))

    fun remove(id: String) = save(QuickNotes.remove(notes, id))

    private fun save(next: List<QuickNote>) {
        if (next == notes) return
        notes = next
        prefs.edit().putString(KEY_NOTES, QuickNotes.encode(next)).apply()
    }

    companion object {
        private const val PREFS = "uncomplace.capsule.notes"
        private const val KEY_NOTES = "notes"

        @Volatile
        private var instance: QuickNotesStore? = null

        fun of(context: Context): QuickNotesStore =
            instance ?: synchronized(this) {
                instance ?: QuickNotesStore(context.applicationContext).also { instance = it }
            }
    }
}

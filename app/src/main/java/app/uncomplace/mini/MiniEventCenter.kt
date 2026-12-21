package app.uncomplace.mini

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * One mini event, with the words already on it.
 *
 * [postedAtMillis] and [shownForMillis] are what make it mini: the surface that draws it asks
 * [isExpired] rather than keeping a timer of its own, so every surface agrees on when it goes.
 */
data class MiniEvent(
    val id: Long,
    val kind: MiniEventKind,
    val title: String,
    val detail: String,
    val progress: Int?,
    val postedAtMillis: Long,
    val shownForMillis: Long,
) {

    fun expiresAtMillis(): Long = postedAtMillis + shownForMillis

    fun isExpired(nowMillis: Long): Boolean = nowMillis >= expiresAtMillis()
}

/**
 * What the capsule is showing right now, as Compose state so a surface redraws the moment a
 * source reports something.
 *
 * One event at a time, newest wins. That is the point of a mini event: it is status, not a queue.
 * The capsule's own live activities (music, timers, calls) are a separate, ranked list; this holds
 * only the short-lived notices.
 */
object MiniEventCenter {

    private var nextId = 0L

    var current by mutableStateOf<MiniEvent?>(null)
        private set

    fun post(
        kind: MiniEventKind,
        title: String,
        detail: String,
        progress: Int? = null,
        shownForMillis: Long,
        nowMillis: Long = System.currentTimeMillis(),
    ): MiniEvent {
        val event = MiniEvent(
            id = ++nextId,
            kind = kind,
            title = title,
            detail = detail,
            progress = progress,
            postedAtMillis = nowMillis,
            shownForMillis = shownForMillis,
        )
        current = event
        return event
    }

    /** Dismiss [id], and only if it is still the event on screen: an older surface cannot clear a
     *  newer notice that replaced the one it was drawing. */
    fun dismiss(id: Long) {
        if (current?.id == id) current = null
    }

    fun clear() {
        current = null
    }
}

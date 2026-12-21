package app.uncomplace.rules

/**
 * The one notification a summarize rule leaves behind.
 *
 * It is built from the notifications it stands for, so every number and every line on it is real:
 * the count is how many were held, and the lines are their own titles. Nothing is counted that was
 * not held, and nothing is written that no notification said.
 */
object Summary {

    /** How many lines the summary shows before it stops listing and just counts. */
    const val MAX_LINES = 5

    /** "WhatsApp: 4 notifications". The count is the notifications that were held. */
    fun title(appLabel: String, count: Int): String {
        val label = appLabel.ifBlank { "Notifications" }
        return if (count == 1) "$label: 1 notification" else "$label: $count notifications"
    }

    /** The held notifications' own titles, one per line, capped. */
    fun lines(events: List<NotificationEvent>): List<String> {
        val named = events.map { event ->
            val title = event.title.ifBlank { event.appLabel }
            if (event.text.isBlank()) title else "$title: ${event.text}"
        }
        return if (named.size <= MAX_LINES) {
            named
        } else {
            named.take(MAX_LINES) + "${named.size - MAX_LINES} more"
        }
    }

    /** The same lines as one string, for the collapsed view and the big-text view. */
    fun text(events: List<NotificationEvent>): String = lines(events).joinToString("\n")

    /**
     * The group a summary belongs to. Android groups notifications per package, so this is our own
     * package's key built from the app's own grouping key: two conversations the app itself keeps
     * apart stay apart, and everything else groups together.
     */
    fun groupKey(appGroupKey: String, packageName: String): String =
        if (appGroupKey.isBlank()) "uncomplace.summary.$packageName" else "uncomplace.summary.$appGroupKey"

    /**
     * The held notifications split into the summaries they become: one per rule and group, in the
     * order they were held. Everything in one list is a group.
     */
    fun groups(due: List<Held>): List<SummaryGroup> = due
        .filter { it.summary }
        .groupBy { it.ruleId to groupKey(it.groupKey, it.event.packageName) }
        .map { (key, held) ->
            SummaryGroup(
                ruleId = key.first,
                groupKey = key.second,
                events = held.map { it.event },
            )
        }
}

/** One summary to post: its group, and the notifications it stands for, oldest first. */
data class SummaryGroup(
    val ruleId: String,
    val groupKey: String,
    val events: List<NotificationEvent>,
) {
    val count: Int get() = events.size
    val appLabel: String get() = events.firstOrNull()?.appLabel.orEmpty()
    val packageName: String get() = events.firstOrNull()?.packageName.orEmpty()
    fun title(): String = Summary.title(appLabel, count)
    fun text(): String = Summary.text(events)
}

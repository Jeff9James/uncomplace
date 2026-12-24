package app.uncomplace.rules

/**
 * What a rule decided to do with a notification, before anything is done.
 *
 * The engine is a pure function: it reads the rules, the notification, the clock and the state it
 * kept from earlier notifications, and returns the decisions plus the state to keep. Nothing here
 * touches Android, so every branch below is covered by a JVM test rather than by a phone.
 */
data class Decision(
    val ruleId: String,
    val ruleName: String,
    val priority: Int,
    val action: Action,
    /** Why the rule fired, for the history list. */
    val reason: String,
)

/** A rule that was looked at and did not fire, and why. The activity view shows these. */
data class Skip(
    val ruleId: String,
    val ruleName: String,
    val why: String,
)

/**
 * A notification held back until [until].
 *
 * A batch rule restores what it held, one notification per notification. A summarize rule does not:
 * [summary] marks the held notifications that become one summary when the window closes, and
 * [groupKey] is the app's own grouping key, which is what says "these belong together".
 */
data class Held(
    val event: NotificationEvent,
    val ruleId: String,
    val until: Long,
    val summary: Boolean = false,
    val groupKey: String = "",
)

/** What the engine remembers between notifications. Persisted, so a restart keeps cooldowns. */
data class RuntimeState(
    val lastAlert: Map<String, Long> = emptyMap(),
    val held: List<Held> = emptyList(),
    /** Rule id -> the newest notification key seen for that rule, for keep-latest. */
    val latest: Map<String, String> = emptyMap(),
) {
    fun toJson(): Map<String, Any> = mapOf(
        "lastAlert" to lastAlert,
        "latest" to latest,
    )
}

data class Evaluation(
    val decisions: List<Decision>,
    val state: RuntimeState,
    /** One entry per rule that did not fire and why, for the activity view. */
    val skipped: List<Skip> = emptyList(),
)

object Engine {

    /** Actions that are trying to get the user's attention, and so can be silenced by a mute. */
    private val attention = setOf(
        ActionType.Alarm,
        ActionType.RemindMe,
        ActionType.Unsilence,
        ActionType.CustomAlert,
        ActionType.Flashlight,
        ActionType.Speak,
    )

    /**
     * Runs every rule against one notification.
     *
     * Rules are tried highest priority first. A mute at the same or a higher priority as an
     * attention action wins, which is what makes "mute everything at night, but alarm on a
     * message from my wife" writable as two rules with the alarm on top.
     */
    fun evaluate(
        event: NotificationEvent,
        rules: List<Rule>,
        clock: Clock,
        device: DeviceState,
        state: RuntimeState = RuntimeState(),
    ): Evaluation {
        val decisions = ArrayList<Decision>()
        val skipped = ArrayList<Skip>()
        var runtime = state
        val live = rules.filter { it.isOn(clock.now) }
        val off = rules.filterNot { it.isOn(clock.now) }
        off.forEach { skipped += Skip(it.id, it.name, "off") }

        val ordered = live
            .withIndex()
            .sortedWith(compareByDescending<IndexedValue<Rule>> { it.value.priority }.thenBy { it.index })
            .map { it.value }

        for (rule in ordered) {
            if (!Matcher.matches(rule.conditions, event, clock, device)) {
                skipped += Skip(rule.id, rule.name, "conditions did not match")
                continue
            }
            if (rule.actions.isEmpty()) {
                skipped += Skip(rule.id, rule.name, "no actions")
                continue
            }
            for (action in rule.actions) {
                when (action.type) {
                    ActionType.Cooldown -> {
                        val key = cooldownKey(event, action)
                        val last = runtime.lastAlert[key]
                        val windowMs = action.seconds.coerceAtLeast(1) * 1000L
                        if (last != null && clock.now - last < windowMs) {
                            val silenced = action.copy(
                                type = if (action.dismissToo) ActionType.Dismiss else ActionType.Mute,
                            )
                            decisions += Decision(
                                rule.id,
                                rule.name,
                                rule.priority,
                                silenced,
                                "cooldown: already alerted ${(clock.now - last) / 1000}s ago",
                            )
                        } else {
                            runtime = runtime.copy(lastAlert = runtime.lastAlert + (key to clock.now))
                            skipped += Skip(rule.id, rule.name, "cooldown started, first one through")
                        }
                    }

                    ActionType.Batch -> {
                        val window = action.window
                        if (window == null) {
                            skipped += Skip(rule.id, rule.name, "batch has no window")
                            continue
                        }
                        if (!window.contains(clock.minuteOfDay)) {
                            skipped += Skip(rule.id, rule.name, "outside the batch window")
                            continue
                        }
                        // "Batch every": the batch is let out on the next multiple of the
                        // interval, not at the window's end. A notification held at 10:07 with a
                        // 30 minute interval comes back at 10:30, which is what a person means by
                        // "every half hour", and never later than the window's own end.
                        val until = if (action.everyMinutes > 0) {
                            // Aligned to the clock, not to the epoch: 12:07 with a 30 minute
                            // interval comes back at 12:30, because that is what "every half
                            // hour" means to a person. Dividing the epoch instead would land it
                            // on an arbitrary minute that drifts with the timezone.
                            val every = action.everyMinutes.coerceAtLeast(1)
                            val minutesLeft = every - (clock.minuteOfDay % every)
                            minOf(clock.now + minutesLeft * 60_000L, endOfWindow(clock, window))
                        } else {
                            endOfWindow(clock, window)
                        }
                        runtime = runtime.copy(
                            held = runtime.held.filterNot { it.event.key == event.key } +
                                Held(event, rule.id, until),
                        )
                        decisions += Decision(
                            rule.id,
                            rule.name,
                            rule.priority,
                            action,
                            if (action.everyMinutes > 0) {
                                "batch for up to ${action.everyMinutes} minutes"
                            } else {
                                "batch until ${TimeWindow.hhmm(window.endMinute)}"
                            },
                        )
                    }

                    ActionType.Summarize -> {
                        val window = action.window
                        if (window == null) {
                            skipped += Skip(rule.id, rule.name, "summarize has no window")
                            continue
                        }
                        if (!window.contains(clock.minuteOfDay)) {
                            skipped += Skip(rule.id, rule.name, "outside the summarize window")
                            continue
                        }
                        // Held now, summarized when the window closes: the summary is a picture of
                        // the whole window, so it cannot be posted before the window is over.
                        val until = endOfWindow(clock, window)
                        runtime = runtime.copy(
                            held = runtime.held.filterNot { it.event.key == event.key } +
                                Held(event, rule.id, until, summary = true, groupKey = event.groupKey),
                        )
                        decisions += Decision(
                            rule.id,
                            rule.name,
                            rule.priority,
                            action,
                            "summarized until ${TimeWindow.hhmm(window.endMinute)}",
                        )
                    }

                    ActionType.KeepLatest -> {
                        val previous = runtime.latest[rule.id]
                        runtime = runtime.copy(latest = runtime.latest + (rule.id to event.key))
                        decisions += Decision(
                            rule.id,
                            rule.name,
                            rule.priority,
                            action.copy(text = previous ?: ""),
                            if (previous == null) "keep latest: nothing before it" else "keep latest",
                        )
                    }

                    ActionType.ToggleRule -> {
                        decisions += Decision(
                            rule.id,
                            rule.name,
                            rule.priority,
                            action,
                            "toggle ${action.ruleId}",
                        )
                    }

                    else -> decisions += Decision(rule.id, rule.name, rule.priority, action, "matched")
                }
            }
        }

        return Evaluation(decisions = resolve(decisions), state = runtime, skipped = skipped)
    }

    /**
     * A mute at or above the priority of an attention action cancels that attention action. Two
     * mutes both stay: muting twice is the same as muting once, and the history should say both
     * rules fired.
     */
    fun resolve(decisions: List<Decision>): List<Decision> {
        val muteFloor = decisions
            .filter { it.action.type == ActionType.Mute || it.action.type == ActionType.Dismiss }
            .maxOfOrNull { it.priority }
            ?: return decisions
        return decisions.filterNot { decision ->
            decision.action.type in attention && decision.priority <= muteFloor
        }
    }

    /**
     * The notifications a batch or summarize rule is holding that are now due. The caller restores
     * or summarizes them and drops them from the state, so a held notification is never released
     * twice.
     */
    fun due(clock: Clock, state: RuntimeState): Pair<List<Held>, RuntimeState> {
        val (due, waiting) = state.held.partition { it.until <= clock.now }
        return due to state.copy(held = waiting)
    }

    /** When a window that starts before now and ends after it finishes, in epoch millis. */
    fun endOfWindow(clock: Clock, window: TimeWindow): Long {
        val minutesLeft = if (window.wraps && clock.minuteOfDay >= window.startMinute) {
            (1440 - clock.minuteOfDay) + window.endMinute
        } else {
            window.endMinute - clock.minuteOfDay
        }
        return clock.now + minutesLeft.coerceAtLeast(1) * 60_000L
    }

    /**
     * The memory a cooldown keeps. Per app by default; per conversation when the rule asks for
     * the same description, and per notification when it does not.
     */
    fun cooldownKey(event: NotificationEvent, action: Action): String {
        val base = "${action.type.json}|${event.packageName}"
        return when {
            action.sameDescription -> "$base|${event.text.lowercase()}"
            else -> "$base|${event.people.firstOrNull() ?: event.title.lowercase()}"
        }
    }
}

package app.uncomplace.capsule

/**
 * One thing the capsule can be showing right now. Every field is something a system source
 * actually reported; nothing here is a placeholder.
 *
 * [keyOverride] carries the notification key for the four activities that come from a
 * notification, so a repeated update replaces the one before it instead of stacking.
 */
sealed interface CapsuleActivity {

    /** Who wins when more than one is live. Higher is shown. */
    val rank: Int

    /** A stable id for the event. */
    val key: String

    data class Call(
        val appLabel: String,
        val title: String,
        val text: String,
        val packageName: String,
        val keyOverride: String? = null,
    ) : CapsuleActivity {
        override val rank: Int get() = 60
        override val key: String get() = keyOverride ?: "call:$packageName"
    }

    data class Music(
        val title: String,
        val artist: String,
        val playing: Boolean,
        val packageName: String,
    ) : CapsuleActivity {
        override val rank: Int get() = 50
        override val key: String get() = "music:$packageName"
    }

    /** A countdown or a stopwatch, as the notification that owns it reported it. */
    data class Timer(
        val label: String,
        val endsAtMillis: Long,
        val countingUp: Boolean,
        val startedAtMillis: Long,
        val packageName: String,
        val keyOverride: String? = null,
    ) : CapsuleActivity {
        override val rank: Int get() = 40
        override val key: String get() = keyOverride ?: "timer:$packageName"

        fun remainingMillis(nowMillis: Long): Long = (endsAtMillis - nowMillis).coerceAtLeast(0L)

        fun elapsedMillis(nowMillis: Long): Long = (nowMillis - startedAtMillis).coerceAtLeast(0L)
    }

    data class Download(
        val title: String,
        val progress: Int,
        val max: Int,
        val packageName: String,
        val keyOverride: String? = null,
    ) : CapsuleActivity {
        override val rank: Int get() = 30
        override val key: String get() = keyOverride ?: "download:$packageName"

        val percent: Int get() = if (max <= 0) 0 else (progress * 100 / max).coerceIn(0, 100)
    }

    data class Message(
        val appLabel: String,
        val title: String,
        val text: String,
        val packageName: String,
        val keyOverride: String? = null,
    ) : CapsuleActivity {
        override val rank: Int get() = 20
        override val key: String get() = keyOverride ?: "message:$packageName"
    }

    data class Charging(
        val percent: Int,
        val charging: Boolean,
    ) : CapsuleActivity {
        override val rank: Int get() = 10
        override val key: String get() = "charging"
    }
}

object CapsuleActivities {

    /** The one activity the capsule shows: the highest ranked, and the newest among equals. */
    fun top(activities: List<CapsuleActivity>): CapsuleActivity? =
        activities.maxByOrNull { it.rank }

    /** Replace whatever holds [activity]'s key, then put it in front. */
    fun upsert(activities: List<CapsuleActivity>, activity: CapsuleActivity): List<CapsuleActivity> =
        listOf(activity) + activities.filterNot { it.key == activity.key }

    fun remove(activities: List<CapsuleActivity>, key: String): List<CapsuleActivity> =
        activities.filterNot { it.key == key }
}

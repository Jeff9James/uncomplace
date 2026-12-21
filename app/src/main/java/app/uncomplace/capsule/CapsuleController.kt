package app.uncomplace.capsule

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What the capsule is showing right now, as Compose state so the overlay redraws the moment a
 * source reports something. There is no queue: one activity wins, by [CapsuleActivities.top].
 */
class CapsuleController {

    var activities by mutableStateOf<List<CapsuleActivity>>(emptyList())
        private set

    fun publish(activity: CapsuleActivity) {
        activities = CapsuleActivities.upsert(activities, activity)
    }

    fun withdraw(key: String) {
        activities = CapsuleActivities.remove(activities, key)
    }

    fun withdrawWhere(predicate: (CapsuleActivity) -> Boolean) {
        activities = activities.filterNot(predicate)
    }

    fun clear() {
        activities = emptyList()
    }
}

/** Minute and second text for a timer. Above an hour it grows an hour field. */
object CapsuleClock {

    fun text(millis: Long): String {
        val total = (millis / 1000).coerceAtLeast(0)
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%d:%02d".format(minutes, seconds)
        }
    }
}

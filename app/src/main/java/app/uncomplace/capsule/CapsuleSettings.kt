package app.uncomplace.capsule

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Everything the capsule lets a person change. One store, read by the overlay and by the settings
 * page, so a change on the settings page reaches the pill without a restart.
 */
class CapsuleSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Whether the capsule is drawn at all. Off by default: nothing appears unasked. */
    var enabled by mutableStateOf(prefs.getBoolean(KEY_ENABLED, false))
        private set

    var shape by mutableStateOf(CapsuleShape.fromId(prefs.getString(KEY_SHAPE, null)))
        private set

    var size by mutableStateOf(CapsuleSize.fromId(prefs.getString(KEY_SIZE, null)))
        private set

    /** Nudge from the centre and from the cutout, in dp. Negative moves up. */
    var offsetXDp by mutableIntStateOf(prefs.getInt(KEY_OFFSET_X, 0))
        private set

    var offsetYDp by mutableIntStateOf(prefs.getInt(KEY_OFFSET_Y, 0))
        private set

    var showMusic by mutableStateOf(prefs.getBoolean(KEY_MUSIC, true))
        private set

    var showTimers by mutableStateOf(prefs.getBoolean(KEY_TIMERS, true))
        private set

    var showCalls by mutableStateOf(prefs.getBoolean(KEY_CALLS, true))
        private set

    var showDownloads by mutableStateOf(prefs.getBoolean(KEY_DOWNLOADS, true))
        private set

    var showMessages by mutableStateOf(prefs.getBoolean(KEY_MESSAGES, true))
        private set

    var showCharging by mutableStateOf(prefs.getBoolean(KEY_CHARGING, true))
        private set

    /** The charging ring around the cutout. On by default: it only draws while charging. */
    var showHalo by mutableStateOf(prefs.getBoolean(KEY_HALO, true))
        private set

    private val gestureActions = mutableStateMapOf<String, String>().apply {
        CapsuleGesture.entries.forEach { gesture ->
            put(
                gesture.id,
                prefs.getString(actionKey(gesture), null) ?: CapsuleAction.defaultFor(gesture).id,
            )
        }
    }

    fun actionFor(gesture: CapsuleGesture): CapsuleAction =
        CapsuleAction.fromId(gestureActions[gesture.id])

    fun updateAction(gesture: CapsuleGesture, action: CapsuleAction) {
        gestureActions[gesture.id] = action.id
        prefs.edit().putString(actionKey(gesture), action.id).apply()
    }

    /** Whether an activity is allowed to appear, from the six switches above. */
    fun shows(activity: CapsuleActivity): Boolean = when (activity) {
        is CapsuleActivity.Call -> showCalls
        is CapsuleActivity.Music -> showMusic
        is CapsuleActivity.Timer -> showTimers
        is CapsuleActivity.Download -> showDownloads
        is CapsuleActivity.Message -> showMessages
        is CapsuleActivity.Charging -> showCharging
        // Every notification reaches the capsule. There is no switch for this one: a general
        // notification is the one card the person cannot make for themselves.
        is CapsuleActivity.Notification -> true
    }

    fun updateEnabled(value: Boolean) {
        enabled = value
        prefs.edit().putBoolean(KEY_ENABLED, value).apply()
    }

    fun updateShape(value: CapsuleShape) {
        shape = value
        prefs.edit().putString(KEY_SHAPE, value.id).apply()
    }

    fun updateSize(value: CapsuleSize) {
        size = value
        prefs.edit().putString(KEY_SIZE, value.id).apply()
    }

    fun updateOffsetXDp(value: Int) {
        offsetXDp = value.coerceIn(-MAX_OFFSET_DP, MAX_OFFSET_DP)
        prefs.edit().putInt(KEY_OFFSET_X, offsetXDp).apply()
    }

    fun updateOffsetYDp(value: Int) {
        offsetYDp = value.coerceIn(-MAX_OFFSET_DP, MAX_OFFSET_DP)
        prefs.edit().putInt(KEY_OFFSET_Y, offsetYDp).apply()
    }

    fun updateShowMusic(value: Boolean) = persist(KEY_MUSIC, value) { showMusic = value }
    fun updateShowTimers(value: Boolean) = persist(KEY_TIMERS, value) { showTimers = value }
    fun updateShowCalls(value: Boolean) = persist(KEY_CALLS, value) { showCalls = value }
    fun updateShowDownloads(value: Boolean) = persist(KEY_DOWNLOADS, value) { showDownloads = value }
    fun updateShowMessages(value: Boolean) = persist(KEY_MESSAGES, value) { showMessages = value }
    fun updateShowCharging(value: Boolean) = persist(KEY_CHARGING, value) { showCharging = value }
    fun updateShowHalo(value: Boolean) = persist(KEY_HALO, value) { showHalo = value }

    private fun persist(key: String, value: Boolean, apply: () -> Unit) {
        apply()
        prefs.edit().putBoolean(key, value).apply()
    }

    companion object {
        const val MAX_OFFSET_DP = 96

        private const val PREFS = "uncomplace.capsule"
        private const val KEY_ENABLED = "enabled"
        private const val KEY_SHAPE = "shape"
        private const val KEY_SIZE = "size"
        private const val KEY_OFFSET_X = "offsetX"
        private const val KEY_OFFSET_Y = "offsetY"
        private const val KEY_MUSIC = "showMusic"
        private const val KEY_TIMERS = "showTimers"
        private const val KEY_CALLS = "showCalls"
        private const val KEY_DOWNLOADS = "showDownloads"
        private const val KEY_MESSAGES = "showMessages"
        private const val KEY_CHARGING = "showCharging"
        private const val KEY_HALO = "showHalo"

        private fun actionKey(gesture: CapsuleGesture) = "action.${gesture.id}"
    }
}

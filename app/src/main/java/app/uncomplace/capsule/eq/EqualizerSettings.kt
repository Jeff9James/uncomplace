package app.uncomplace.capsule.eq

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Whether the music card draws an equalizer, and which of the three shapes it draws.
 *
 * It is its own store rather than a field on [app.uncomplace.capsule.CapsuleSettings] because it
 * is about what the expanded card contains, not about the pill: shape, size and position belong
 * to the pill and are already there. Compose state, so a change on the settings page reaches the
 * music card without a restart.
 */
class EqualizerSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** On by default: the music card is the one place a live level belongs. */
    var show by mutableStateOf(prefs.getBoolean(KEY_SHOW, true))
        private set

    var style by mutableStateOf(EqualizerStyle.fromId(prefs.getString(KEY_STYLE, null)))
        private set

    fun updateShow(value: Boolean) {
        show = value
        prefs.edit().putBoolean(KEY_SHOW, value).apply()
    }

    fun updateStyle(value: EqualizerStyle) {
        style = value
        prefs.edit().putString(KEY_STYLE, value.id).apply()
    }

    companion object {
        private const val PREFS = "uncomplace.capsule.equalizer"
        private const val KEY_SHOW = "show"
        private const val KEY_STYLE = "style"
    }
}

/**
 * One store per process, for the same reason [app.uncomplace.capsule.cards.CardRuntime] is one:
 * the overlay is drawn by a service and the settings page is an activity, and they are the same
 * app, so they have to be looking at the same object.
 */
object EqualizerRuntime {

    @Volatile
    private var shared: EqualizerSettings? = null

    fun settings(context: Context): EqualizerSettings =
        shared ?: EqualizerSettings(context.applicationContext).also { shared = it }
}

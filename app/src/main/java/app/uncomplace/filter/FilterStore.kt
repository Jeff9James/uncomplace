package app.uncomplace.filter

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The filter's settings, persisted as one JSON string.
 *
 * Every reader holds the same config: the settings page writes, the service watches the same
 * preference, so a change reaches the overlay without either side polling the other.
 */
class FilterStore(context: Context) {

    private val prefs: SharedPreferences = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var config by mutableStateOf(FilterConfigCodec.decode(prefs.getString(KEY, null)))
        private set

    // Kept in a field on purpose: SharedPreferences holds its listeners weakly, and a listener
    // that can be collected stops delivering changes without saying so.
    private val listener = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        if (key == KEY) config = FilterConfigCodec.decode(prefs.getString(KEY, null))
    }

    init {
        prefs.registerOnSharedPreferenceChangeListener(listener)
    }

    fun update(transform: (FilterConfig) -> FilterConfig) {
        val next = transform(config)
        config = next
        prefs.edit().putString(KEY, FilterConfigCodec.encode(next)).apply()
    }

    fun replace(next: FilterConfig) = update { next }

    /** The config as stored, for anything that is not holding a store (a tile, a receiver). */
    companion object {
        const val PREFS = "uncomplace.filter"
        private const val KEY = "config"

        fun read(context: Context): FilterConfig = FilterConfigCodec.decode(
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getString(KEY, null),
        )

        fun write(context: Context, config: FilterConfig) {
            context.applicationContext
                .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, FilterConfigCodec.encode(config))
                .apply()
        }
    }
}

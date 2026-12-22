package app.uncomplace.data

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray

/**
 * The pie's setup, and the apps it has launched.
 *
 * The recent list is the launcher's own record of what it opened, most recent first: a home
 * screen is never told which app was in front, so the honest source for "the apps you used last"
 * is the launches this launcher made. Pie reads the same list from the accessibility service,
 * which a launcher does not have.
 */
class OneHandedStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var setup by mutableStateOf(read())
        private set

    /** Flattened components, most recent first. */
    var recent by mutableStateOf(readRecent())
        private set

    /** Where the scheduled backup writes, as a document URI, or "" when none is chosen. */
    var backupUri by mutableStateOf(prefs.getString(KEY_BACKUP_URI, "").orEmpty())
        private set

    /** How often the scheduled backup runs: off, daily or weekly. */
    var backupCadence by mutableStateOf(prefs.getString(KEY_BACKUP_CADENCE, "off").orEmpty())
        private set

    /** True once the handle's hint has been shown, so it is a first look and not a fixture. */
    var hintShown by mutableStateOf(prefs.getBoolean(KEY_HINT, false))
        private set

    /** The file and the cadence are one setting: a schedule with no file is not a schedule. */
    fun setBackup(uri: String, cadence: String) {
        backupUri = uri
        backupCadence = cadence
        prefs.edit()
            .putString(KEY_BACKUP_URI, uri)
            .putString(KEY_BACKUP_CADENCE, cadence)
            .apply()
    }

    fun markHintShown() {
        if (hintShown) return
        hintShown = true
        prefs.edit().putBoolean(KEY_HINT, true).apply()
    }

    /** Every change goes through here, so the file and the screen can never disagree. */
    fun edit(block: (OneHandedSetup) -> OneHandedSetup) {
        setup = block(setup)
        prefs.edit().putString(KEY_SETUP, setup.toJson().toString()).apply()
    }

    fun putRing(ring: OneHandedRing) {
        edit { current ->
            current.copy(rings = current.rings.map { if (it.id == ring.id) ring else it })
        }
    }

    /** A ring of your own, named after the number it is, so nothing is invented for it. */
    fun addRing(name: String): OneHandedRing {
        val ring = OneHandedRing(id = "ring-${System.currentTimeMillis()}", name = name)
        edit { current -> current.copy(rings = current.rings + ring) }
        return ring
    }

    /**
     * A ring that goes away takes the slices that pointed at it with it, so no slice opens an
     * empty ring.
     */
    fun removeRing(id: String) {
        if (id == OneHandedSetup.PRIMARY_RING_ID) return
        edit { current ->
            val rings = current.rings
                .filterNot { it.id == id }
                .map { ring ->
                    ring.copy(slices = ring.slices.filterNot {
                        it.kind == OneHandedSliceKind.RING && it.value == id
                    })
                }
            current.copy(
                rings = rings,
                primaryRingId = if (current.primaryRingId == id) OneHandedSetup.PRIMARY_RING_ID
                else current.primaryRingId,
            )
        }
    }

    /** What this launcher opened, most recent first. Capped: a ring holds a dozen at most. */
    fun recordLaunch(component: ComponentName) {
        val flattened = component.flattenToString()
        recent = (listOf(flattened) + recent.filterNot { it == flattened }).take(RECENT_LIMIT)
        prefs.edit().putString(KEY_RECENT, JSONArray(recent).toString()).apply()
    }

    fun export(): String = setup.toJson().toString(2)

    fun import(text: String): Result<OneHandedSetup> = runCatching {
        val parsed = OneHandedSetup.fromJson(text)
        setup = parsed
        prefs.edit().putString(KEY_SETUP, parsed.toJson().toString()).apply()
        parsed
    }

    fun reset() {
        setup = OneHandedSetup.Default
        prefs.edit().putString(KEY_SETUP, setup.toJson().toString()).apply()
    }

    private fun read(): OneHandedSetup {
        val raw = prefs.getString(KEY_SETUP, null) ?: return OneHandedSetup.Default
        return OneHandedSetup.fromJson(raw)
    }

    private fun readRecent(): List<String> {
        val raw = prefs.getString(KEY_RECENT, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index -> array.optString(index).ifBlank { null } }
        }.getOrDefault(emptyList())
    }

    private companion object {
        const val PREFS = "uncomplace.settings"
        const val KEY_HINT = "pie.hintShown"
        const val KEY_BACKUP_URI = "oneHanded.backupUri"
        const val KEY_BACKUP_CADENCE = "oneHanded.backupCadence"
        const val KEY_SETUP = "pieSetup"
        const val KEY_RECENT = "pieRecent"
        const val RECENT_LIMIT = OneHandedSetup.MAX_SLICES
    }
}

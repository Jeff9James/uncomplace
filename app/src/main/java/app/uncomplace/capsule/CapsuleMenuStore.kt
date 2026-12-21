package app.uncomplace.capsule

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What the notch menu holds, kept in the capsule's own preferences and exposed as Compose state,
 * so the overlay and the settings page read the same list and a change on one reaches the other
 * without a restart.
 */
class CapsuleMenuStore private constructor(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var entries by mutableStateOf(CapsuleMenu.decode(prefs.getString(KEY_ENTRIES, null)))
        private set

    val isFull: Boolean get() = entries.size >= CapsuleMenu.MAX_ENTRIES

    fun add(app: MenuApp) = save(CapsuleMenu.addApp(entries, app))

    /** Adds what fits, in the order the person picked them. */
    fun addAll(apps: List<MenuApp>) {
        var next = entries
        apps.forEach { app -> next = CapsuleMenu.addApp(next, app) }
        save(next)
    }

    fun remove(entryId: String) = save(CapsuleMenu.remove(entries, entryId))

    fun createFolder(name: String, apps: List<MenuApp>) =
        save(CapsuleMenu.addFolder(entries, newFolderId(), name, apps))

    fun addToFolder(folderId: String, app: MenuApp) =
        save(CapsuleMenu.addToFolder(entries, folderId, app))

    fun removeFromFolder(folderId: String, component: String) =
        save(CapsuleMenu.removeFromFolder(entries, folderId, component))

    private fun save(next: List<MenuEntry>) {
        if (next == entries) return
        entries = next
        prefs.edit().putString(KEY_ENTRIES, CapsuleMenu.encode(next)).apply()
    }

    private fun newFolderId(): String = "f" + System.currentTimeMillis().toString(36)

    companion object {
        private const val PREFS = "uncomplace.capsule.menu"
        private const val KEY_ENTRIES = "entries"

        @Volatile
        private var instance: CapsuleMenuStore? = null

        fun of(context: Context): CapsuleMenuStore =
            instance ?: synchronized(this) {
                instance ?: CapsuleMenuStore(context.applicationContext).also { instance = it }
            }
    }
}

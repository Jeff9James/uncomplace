package app.uncomplace.capsule

import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import app.uncomplace.data.LauncherRole

/** One shortcut an app publishes: its id, and the word it wants shown. */
data class CapsuleShortcut(
    val packageName: String,
    val id: String,
    val label: String,
)

/**
 * Another app's shortcuts, read the way a launcher is meant to read them.
 *
 * [LauncherApps.getShortcuts] answers with the shortcuts an app publishes, static ones from its
 * shortcuts.xml and dynamic ones it registers itself. An app that publishes none answers with
 * nothing, and no API can invent one for it, so an empty answer is a normal answer and the caller
 * draws nothing rather than an empty section.
 *
 * The list is read once per package and kept, because a shortcut list changes when the app says so
 * and not between two openings of the capsule.
 */
class CapsuleShortcuts(private val context: Context) {

    private val launcherApps: LauncherApps? =
        context.getSystemService(LauncherApps::class.java)

    private val cache = mutableMapOf<String, List<CapsuleShortcut>>()

    /** The shortcuts [packageName] publishes, or an empty list. Never throws at the caller. */
    fun forPackage(packageName: String): List<CapsuleShortcut> {
        if (packageName.isBlank()) return emptyList()
        if (!LauncherRole.held(context)) return emptyList()
        cache[packageName]?.let { return it }
        val read = runCatching { read(packageName) }.getOrDefault(emptyList())
        cache[packageName] = read
        return read
    }

    /** Runs a shortcut the way its own launcher icon menu would. */
    fun start(shortcut: CapsuleShortcut): Boolean = runCatching {
        val apps = launcherApps ?: return false
        val user = Process.myUserHandle()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(shortcut.packageName)
            .setShortcutIds(listOf(shortcut.id))
        val found = apps.getShortcuts(query, user)?.firstOrNull() ?: return false
        apps.startShortcut(found.`package`, found.id, null, null, user)
        true
    }.getOrDefault(false)

    private fun read(packageName: String): List<CapsuleShortcut> {
        val apps = launcherApps ?: return emptyList()
        val query = LauncherApps.ShortcutQuery()
            .setPackage(packageName)
            .setQueryFlags(
                // The same three the one-handed ring already asks for. There is no
                // FLAG_MATCH_STATIC: a shortcut is dynamic, pinned or manifest.
                LauncherApps.ShortcutQuery.FLAG_MATCH_DYNAMIC or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_MANIFEST or
                    LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED,
            )
        return apps.getShortcuts(query, Process.myUserHandle())
            .orEmpty()
            .map { info ->
                CapsuleShortcut(
                    packageName = packageName,
                    id = info.id,
                    label = info.shortLabel?.toString().orEmpty(),
                )
            }
            .filter { it.label.isNotBlank() }
    }
}

/**
 * The package an activity belongs to, for the ones that carry one. The capsule shows that app's
 * shortcuts while it is what the capsule is about, which is the moment they are useful.
 */
fun CapsuleActivity.packageNameOrNull(): String? = when (this) {
    is CapsuleActivity.Call -> packageName
    is CapsuleActivity.Music -> packageName
    is CapsuleActivity.Timer -> packageName
    is CapsuleActivity.Download -> packageName
    is CapsuleActivity.Message -> packageName
    is CapsuleActivity.Notification -> packageName
    is CapsuleActivity.Charging -> null
}

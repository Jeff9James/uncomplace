package app.uncomplace.capsule

import java.net.URLDecoder
import java.net.URLEncoder

/**
 * One app in the notch menu, with the name it had when it was added. The name is stored rather
 * than looked up, so the panel can draw a row for an app that has since been uninstalled instead
 * of leaving a hole.
 */
data class MenuApp(val component: String, val label: String)

/** A row in the notch menu: an app, or a folder holding apps. */
sealed interface MenuEntry {

    /** Stable across a rename, so removing a row by id never removes the wrong one. */
    val id: String

    data class App(val app: MenuApp) : MenuEntry {
        override val id: String get() = "app:" + app.component
    }

    data class Folder(
        val folderId: String,
        val name: String,
        val apps: List<MenuApp>,
    ) : MenuEntry {
        override val id: String get() = "folder:" + folderId
    }
}

/**
 * The notch menu's contents as pure list operations: what can be added, where it goes and what
 * order it is in. Persisted through [encode] and [decode] rather than org.json, so the rules that
 * are easiest to get subtly wrong can be tested on the JVM with no device and no Android.
 */
object CapsuleMenu {

    /** How many rows the panel shows: four columns, two rows. */
    const val MAX_ENTRIES = 8

    /** How many apps one folder holds: four columns, three rows. */
    const val MAX_FOLDER_APPS = 12

    fun find(entries: List<MenuEntry>, id: String): MenuEntry? = entries.firstOrNull { it.id == id }

    /** Whether an app is anywhere in the menu, top level or inside a folder. */
    fun contains(entries: List<MenuEntry>, component: String): Boolean =
        entries.any { entry ->
            when (entry) {
                is MenuEntry.App -> entry.app.component == component
                is MenuEntry.Folder -> entry.apps.any { it.component == component }
            }
        }

    fun addApp(entries: List<MenuEntry>, app: MenuApp): List<MenuEntry> {
        if (entries.size >= MAX_ENTRIES) return entries
        if (contains(entries, app.component)) return entries
        return entries + MenuEntry.App(app)
    }

    fun remove(entries: List<MenuEntry>, id: String): List<MenuEntry> =
        entries.filterNot { it.id == id }

    /**
     * A folder is made from apps that are not in the menu yet: an app that is already there is not
     * added twice, and a folder with nothing in it is not created at all.
     */
    fun addFolder(
        entries: List<MenuEntry>,
        folderId: String,
        name: String,
        apps: List<MenuApp>,
    ): List<MenuEntry> {
        if (entries.size >= MAX_ENTRIES) return entries
        val fresh = apps
            .filterNot { contains(entries, it.component) }
            .distinctBy { it.component }
            .take(MAX_FOLDER_APPS)
        if (fresh.isEmpty()) return entries
        return entries + MenuEntry.Folder(folderId, name.trim().ifEmpty { "Folder" }, fresh)
    }

    /**
     * Moves an app into a folder, out of wherever else it was, so one app is never in two places
     * in the same menu.
     */
    fun addToFolder(entries: List<MenuEntry>, folderId: String, app: MenuApp): List<MenuEntry> {
        val folder = entries.firstOrNull { it.id == "folder:$folderId" } as? MenuEntry.Folder
            ?: return entries
        if (folder.apps.size >= MAX_FOLDER_APPS) return entries
        if (folder.apps.any { it.component == app.component }) return entries
        val next = ArrayList<MenuEntry>(entries.size)
        for (entry in entries) {
            when {
                entry is MenuEntry.Folder && entry.id == folder.id ->
                    next += entry.copy(apps = entry.apps + app)
                entry is MenuEntry.Folder ->
                    next += entry.copy(
                        apps = entry.apps.filterNot { it.component == app.component },
                    )
                entry is MenuEntry.App && entry.app.component == app.component -> Unit
                else -> next += entry
            }
        }
        return next
    }

    fun removeFromFolder(
        entries: List<MenuEntry>,
        folderId: String,
        component: String,
    ): List<MenuEntry> = entries.map { entry ->
        if (entry is MenuEntry.Folder && entry.folderId == folderId) {
            entry.copy(apps = entry.apps.filterNot { it.component == component })
        } else {
            entry
        }
    }

    /**
     * One entry per line, fields separated by a tab, and every field URL-encoded so a folder name
     * may hold a tab, a newline, a comma or a semicolon without the next read losing the row.
     */
    fun encode(entries: List<MenuEntry>): String = entries.joinToString("\n") { entry ->
        when (entry) {
            is MenuEntry.App -> listOf(
                APP,
                escape(entry.app.component),
                escape(entry.app.label),
            ).joinToString("\t")

            is MenuEntry.Folder -> listOf(
                FOLDER,
                escape(entry.folderId),
                escape(entry.name),
                entry.apps.joinToString(";") { app ->
                    escape(app.component) + "," + escape(app.label)
                },
            ).joinToString("\t")
        }
    }

    /** Reads back what [encode] wrote. A line it cannot read is skipped, never guessed at. */
    fun decode(raw: String?): List<MenuEntry> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.split("\n").mapNotNull { line ->
            val parts = line.split("\t")
            when {
                parts.size >= 3 && parts[0] == APP ->
                    MenuEntry.App(MenuApp(unescape(parts[1]), unescape(parts[2])))

                parts.size >= 4 && parts[0] == FOLDER -> {
                    val apps = parts[3].split(";").mapNotNull { item ->
                        val fields = item.split(",", limit = 2)
                        if (fields.size == 2) {
                            MenuApp(unescape(fields[0]), unescape(fields[1]))
                        } else {
                            null
                        }
                    }
                    if (apps.isEmpty()) null else MenuEntry.Folder(
                        unescape(parts[1]),
                        unescape(parts[2]),
                        apps,
                    )
                }

                else -> null
            }
        }.take(MAX_ENTRIES)
    }

    private const val APP = "A"
    private const val FOLDER = "F"

    private fun escape(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun unescape(value: String): String =
        runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
}

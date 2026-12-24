package app.uncomplace.lock

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * One notification, as the lock panel needs it.
 *
 * Only what a card draws is kept: the app, who wrote, what it says, when it arrived and whether
 * the app attached a picture. Nothing is inferred. A field the notification did not carry is
 * null here, and the card leaves it out rather than filling it with a guess.
 */
data class LockNotification(
    val key: String,
    val packageName: String,
    val appLabel: String,
    val title: String?,
    val text: String?,
    val person: String?,
    val postedAt: Long,
    val hasPicture: Boolean,
    val canDismiss: Boolean,
    val canOpen: Boolean,
    /** Whether the app attached a quick reply, which is the only way a panel may answer one. */
    val canReply: Boolean = false,
    /**
     * Whether the notification's own content is withheld because the phone is locked and the
     * notification is not public. A withheld entry is a neutral row: the app's name and nothing
     * else. It is not an empty notification and it is not a hidden one; the person still sees
     * that something arrived, which is what the lock screen is for.
     */
    val withheld: Boolean = false,
    /**
     * The notification's own picture and its avatar, when it published them. Held as images so the
     * card can draw them, and dropped the moment the content is withheld: a picture is content.
     */
    val avatar: androidx.compose.ui.graphics.ImageBitmap? = null,
    val picture: androidx.compose.ui.graphics.ImageBitmap? = null,
)

/**
 * The notifications the panel can show, and the history behind them.
 *
 * The list is the live one the system hands the listener. The history is a file in the app's own
 * storage, trimmed to the retention window on every write, and it is never shown on the lock
 * screen: the panel shows what is live, and the app shows the history once the phone is unlocked.
 */
object LockNotifications {

    /** The live notifications, newest first. */
    var live by mutableStateOf<List<LockNotification>>(emptyList())
        private set

    /** The history, newest first. */
    var history by mutableStateOf<List<LockNotification>>(emptyList())
        private set

    private var historyFile: File? = null
    private var retentionDays = LockSettingsStore.DEFAULT_RETENTION

    fun attach(context: Context, retention: Int) {
        val app = context.applicationContext
        historyFile = File(app.filesDir, "lock-history.json")
        retentionDays = retention
        if (history.isEmpty()) history = read()
    }

    /** Called by the listener for every notification the system posts. */
    fun record(context: Context, notification: LockNotification) {
        live = (listOf(notification) + live.filterNot { it.key == notification.key })
            .sortedByDescending { it.postedAt }
        val withoutOld = history.filterNot { it.key == notification.key }
        history = (listOf(notification) + withoutOld).sortedByDescending { it.postedAt }
        trim()
        write()
    }

    fun remove(key: String) {
        live = live.filterNot { it.key == key }
    }

    fun replaceAll(notifications: List<LockNotification>) {
        live = notifications.sortedByDescending { it.postedAt }
    }

    fun forget() {
        history = emptyList()
        write()
    }

    /** Keep one notification's place at the top, or give it back. */
    fun ordered(pinned: Set<String>): List<LockNotification> {
        if (pinned.isEmpty()) return live
        val (top, rest) = live.partition { it.key in pinned }
        return top.sortedByDescending { it.postedAt } + rest
    }

    /** Search the history by app, sender, text or the day it arrived. */
    /**
     * The history, filtered the way a person looks for a message: by the app it came from, by who
     * wrote it, by the day it arrived, and by any word in it. Each filter is the system's own
     * fields on the entry, and an empty filter means "any".
     */
    fun filter(
        query: String = "",
        app: String? = null,
        person: String? = null,
        day: String? = null,
    ): List<LockNotification> {
        val needle = query.trim().lowercase()
        return history.filter { entry ->
            val inApp = app == null || entry.packageName == app
            val inPerson = person == null || entry.person == person
            val inDay = day == null || dayLabel(entry.postedAt) == day
            val inText = needle.isEmpty() ||
                entry.appLabel.lowercase().contains(needle) ||
                entry.title.orEmpty().lowercase().contains(needle) ||
                entry.text.orEmpty().lowercase().contains(needle) ||
                entry.person.orEmpty().lowercase().contains(needle) ||
                dayLabel(entry.postedAt).contains(needle)
            inApp && inPerson && inDay && inText
        }
    }

    /** Every app that has something in the history, by the name the panel shows. */
    fun historyApps(): List<Pair<String, String>> = history
        .map { it.packageName to it.appLabel }
        .distinctBy { it.first }
        .sortedBy { it.second.lowercase() }

    /** Everyone who wrote something in the history. */
    fun historyPeople(): List<String> = history.mapNotNull { it.person }.distinct().sorted()

    /** Every day in the history, newest first, as the label the cards use. */
    fun historyDays(): List<String> = history.map { dayLabel(it.postedAt) }.distinct()

    fun search(query: String): List<LockNotification> {
        val needle = query.trim().lowercase()
        if (needle.isEmpty()) return history
        return history.filter { entry ->
            entry.appLabel.lowercase().contains(needle) ||
                entry.title.orEmpty().lowercase().contains(needle) ||
                entry.text.orEmpty().lowercase().contains(needle) ||
                entry.person.orEmpty().lowercase().contains(needle) ||
                dayLabel(entry.postedAt).contains(needle)
        }
    }

    /** The history as plain text, for the export the app offers once unlocked. */
    fun exportText(): String = history.joinToString("\n") { entry ->
        buildString {
            append(dayLabel(entry.postedAt))
            append("  ")
            append(entry.appLabel)
            if (entry.person != null) {
                append(" · ")
                append(entry.person)
            }
            append("\n")
            entry.title?.let { append(it).append("\n") }
            entry.text?.let { append(it).append("\n") }
        }
    }

    private fun dayLabel(timestamp: Long): String =
        java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.getDefault())
            .format(java.util.Date(timestamp))

    private fun trim() {
        val cutoff = System.currentTimeMillis() - retentionDays * 24L * 60L * 60L * 1000L
        history = history.filter { it.postedAt >= cutoff }
    }

    private fun read(): List<LockNotification> {
        val file = historyFile ?: return emptyList()
        if (!file.exists()) return emptyList()
        return runCatching {
            val array = JSONArray(file.readText())
            (0 until array.length()).mapNotNull { index ->
                val entry = array.optJSONObject(index) ?: return@mapNotNull null
                LockNotification(
                    key = entry.optString("key"),
                    packageName = entry.optString("package"),
                    appLabel = entry.optString("app"),
                    title = entry.optString("title").takeIf { it.isNotEmpty() },
                    text = entry.optString("text").takeIf { it.isNotEmpty() },
                    person = entry.optString("person").takeIf { it.isNotEmpty() },
                    postedAt = entry.optLong("postedAt"),
                    hasPicture = entry.optBoolean("picture"),
                    canDismiss = false,
                    canOpen = false,
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write() {
        val file = historyFile ?: return
        runCatching {
            val array = JSONArray()
            history.forEach { entry ->
                array.put(
                    JSONObject()
                        .put("key", entry.key)
                        .put("package", entry.packageName)
                        .put("app", entry.appLabel)
                        .put("title", entry.title.orEmpty())
                        .put("text", entry.text.orEmpty())
                        .put("person", entry.person.orEmpty())
                        .put("postedAt", entry.postedAt)
                        .put("picture", entry.hasPicture),
                )
            }
            file.writeText(array.toString())
        }
    }
}

/**
 * What the panel can do to a notification.
 *
 * Both answers are the system's: a notification is cancelled through the listener that owns it,
 * and opened through the content intent its own app supplied. When there is no listener bound,
 * nothing happens and the card still shows what arrived.
 */
object LockNotificationActions {

    fun cancel(key: String): Boolean {
        val listener = app.uncomplace.notify.RuleService.instance ?: return false
        return runCatching {
            listener.cancelNotification(key)
            true
        }.getOrDefault(false)
    }

    /**
     * Answers a notification, through the reply action its own app attached.
     *
     * A reply is a RemoteInput on an action: the text goes into the intent the app supplied and
     * the action is sent with it. There is no other way for a panel to answer somebody's message,
     * and a notification without a reply action gets no reply button rather than a dead one.
     */
    fun reply(key: String, text: String): Boolean {
        if (text.isBlank()) return false
        val listener = app.uncomplace.notify.RuleService.instance ?: return false
        val active = runCatching {
            listener.activeNotifications?.firstOrNull { it.key == key }
        }.getOrNull() ?: return false
        val action = active.notification.actions.orEmpty().firstOrNull { candidate ->
            candidate.remoteInputs?.isNotEmpty() == true
        } ?: return false
        val inputs = action.remoteInputs ?: return false
        val intent = android.content.Intent()
        val results = android.os.Bundle()
        inputs.forEach { input -> results.putCharSequence(input.resultKey, text) }
        android.app.RemoteInput.addResultsToIntent(inputs, intent, results)
        return runCatching {
            action.actionIntent.send(listener, 0, intent)
            true
        }.getOrDefault(false)
    }

    fun open(key: String): Boolean {
        val listener = app.uncomplace.notify.RuleService.instance ?: return false
        val active = runCatching {
            listener.activeNotifications?.firstOrNull { it.key == key }
        }.getOrNull() ?: return false
        val intent = active.notification.contentIntent ?: return false
        return runCatching {
            intent.send()
            true
        }.getOrDefault(false)
    }
}

/**
 * Whether a notification's content may be shown on a locked screen.
 *
 * The panel is a lock surface, so this is the question it has to ask for every notification it
 * draws, and it has to ask it against the same rules the system uses for the lock screen:
 *
 * - a notification the app marked public is content its own app chose to show anywhere;
 * - one it marked secret is content its app chose to keep off a locked screen;
 * - one it marked private, or did not mark at all, follows the phone's own setting for private
 *   notifications on the lock screen.
 *
 * Every unknown answers "withhold". A notification whose visibility this code cannot read, a
 * setting that cannot be read, and a keyguard state that cannot be read all end in a neutral row
 * rather than in content on a locked phone. Content shown on a lock screen cannot be unshown.
 */
internal fun contentWithheld(context: Context, notification: android.app.Notification): Boolean {
    val keyguard = context.getSystemService(android.app.KeyguardManager::class.java)
    // Unknown keyguard state counts as locked: the panel exists for the locked phone, and a
    // wrong "unlocked" is the expensive direction.
    val locked = keyguard?.let {
        runCatching { it.isKeyguardLocked || it.isDeviceLocked }.getOrNull()
    } ?: true
    if (!locked) return false

    when (notification.visibility) {
        android.app.Notification.VISIBILITY_PUBLIC -> return false
        android.app.Notification.VISIBILITY_SECRET -> return true
    }
    // Private, or a value this version of Android did not name. The phone's own setting decides.
    val allowPrivate = runCatching {
        android.provider.Settings.Secure.getInt(
            context.contentResolver,
            "lock_screen_allow_private_notifications",
        )
    }.getOrNull()
    return allowPrivate != 1
}

/**
 * One system notification as the panel's own shape.
 *
 * A notification that is a group summary is not a card of its own: it repeats what its children
 * already say. A notification with no text and no title is not a card either.
 */
internal fun StatusBarNotification.toLockNotification(context: Context): LockNotification? {
    val notification = notification ?: return null
    val extras = notification.extras ?: return null
    if ((notification.flags and Notification.FLAG_GROUP_SUMMARY) != 0) return null
    if (isOngoing && notification.actions.isEmpty()) {
        // A running foreground service is not something to read; it is a state, and the panel is
        // a reading surface.
        return null
    }

    val withheld = contentWithheld(context, notification)

    val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString()?.trim()
    val text = (
        extras.getCharSequence(Notification.EXTRA_BIG_TEXT)
            ?: extras.getCharSequence(Notification.EXTRA_TEXT)
        )?.toString()?.trim()
    // A withheld notification is a row even when its content is empty, because the row is the
    // whole point: the person sees that something arrived, and nothing about what it says.
    if (!withheld && title.isNullOrEmpty() && text.isNullOrEmpty()) return null

    val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES)
    val lastSender = messages
        ?.filterIsInstance<android.os.Bundle>()
        ?.lastOrNull()
        ?.getString("sender")
        ?.toString()
        ?.takeIf { it.isNotBlank() }

    val hasPicture = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        extras.getParcelable(Notification.EXTRA_PICTURE, android.graphics.Bitmap::class.java) != null

    val avatar = runCatching {
        notification.getLargeIcon()
            ?.loadDrawable(context)
            ?.toBitmap(width = 96, height = 96)
            ?.asImageBitmap()
    }.getOrNull()
    val picture = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        runCatching {
            extras.getParcelable(Notification.EXTRA_PICTURE, android.graphics.Bitmap::class.java)
                ?.asImageBitmap()
        }.getOrNull()
    } else {
        null
    }

    return LockNotification(
        key = key,
        packageName = packageName,
        appLabel = appLabelOf(context, packageName),
        title = if (withheld) null else title?.takeIf { it.isNotEmpty() },
        text = if (withheld) null else text?.takeIf { it.isNotEmpty() },
        person = if (withheld) null else lastSender,
        postedAt = postTime,
        hasPicture = !withheld && hasPicture,
        canDismiss = isClearable,
        // Opening carries the notification's content onto the screen, and replying sends words
        // from a locked phone. Both wait for the unlock. Dismissing carries neither, so it stays.
        canOpen = !withheld && notification.contentIntent != null,
        canReply = !withheld && notification.actions.orEmpty().any { action ->
            action.remoteInputs?.isNotEmpty() == true
        },
        withheld = withheld,
        avatar = if (withheld) null else avatar,
        picture = if (withheld) null else picture,
    )
}

/** The app's own name, from the launcher's own view of the apps first. */
private fun appLabelOf(context: Context, packageName: String): String {
    val launcherApps = context.getSystemService(LauncherApps::class.java)
    if (launcherApps != null) {
        runCatching {
            val info = launcherApps.getApplicationInfo(packageName, 0, android.os.Process.myUserHandle())
            if (info != null) {
                return context.packageManager.getApplicationLabel(info).toString()
            }
        }
    }
    return runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)
}

/** The listener's own component name, which media controls need in order to read the sessions. */
fun notificationListenerComponent(context: Context): ComponentName =
    ComponentName(context, app.uncomplace.notify.RuleService::class.java)

/** True when the user has granted this app notification access. */
fun hasNotificationAccess(context: Context): Boolean {
    val flat = android.provider.Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners",
    ) ?: return false
    val expected = ComponentName(context, app.uncomplace.notify.RuleService::class.java)
    return flat.split(':').any { entry ->
        val parsed = ComponentName.unflattenFromString(entry)
        parsed == expected
    }
}

/**
 * The notes page: a checklist the user keeps on the lock screen.
 *
 * It is the app's own list, stored in its own storage. It is not a window onto another app's
 * notes, and nothing here is synced anywhere.
 */
class NotesStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("uncomplace.lock", Context.MODE_PRIVATE)

    data class Note(val id: String, val text: String, val done: Boolean)

    var notes by mutableStateOf(read())
        private set

    fun add(text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        notes = notes + Note(UUID.randomUUID().toString().take(8), trimmed, false)
        write()
    }

    fun toggle(id: String) {
        notes = notes.map { if (it.id == id) it.copy(done = !it.done) else it }
        write()
    }

    fun remove(id: String) {
        notes = notes.filterNot { it.id == id }
        write()
    }

    private fun read(): List<Note> {
        val raw = prefs.getString(KEY_NOTES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val entry = array.optJSONObject(index) ?: return@mapNotNull null
                Note(
                    id = entry.optString("id"),
                    text = entry.optString("text"),
                    done = entry.optBoolean("done"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write() {
        val array = JSONArray()
        notes.forEach { note ->
            array.put(JSONObject().put("id", note.id).put("text", note.text).put("done", note.done))
        }
        prefs.edit().putString(KEY_NOTES, array.toString()).apply()
    }

    private companion object {
        const val KEY_NOTES = "notes"
    }
}

/**
 * The calendar page: the app's own dates, one line a day.
 *
 * It does not read the device calendar. That is deliberate: the calendar permission is a broad
 * one, and a lock screen that reads every appointment on the phone is a different promise from a
 * page of dates the user typed here.
 */
class LocalCalendarStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences("uncomplace.lock", Context.MODE_PRIVATE)

    data class Entry(val id: String, val epochDay: Long, val text: String)

    var entries by mutableStateOf(read())
        private set

    fun add(epochDay: Long, text: String) {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return
        entries = entries + Entry(UUID.randomUUID().toString().take(8), epochDay, trimmed)
        write()
    }

    fun remove(id: String) {
        entries = entries.filterNot { it.id == id }
        write()
    }

    fun on(epochDay: Long): List<Entry> = entries.filter { it.epochDay == epochDay }

    private fun read(): List<Entry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val entry = array.optJSONObject(index) ?: return@mapNotNull null
                Entry(
                    id = entry.optString("id"),
                    epochDay = entry.optLong("day"),
                    text = entry.optString("text"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write() {
        val array = JSONArray()
        entries.forEach { entry ->
            array.put(
                JSONObject()
                    .put("id", entry.id)
                    .put("day", entry.epochDay)
                    .put("text", entry.text),
            )
        }
        prefs.edit().putString(KEY_ENTRIES, array.toString()).apply()
    }

    private companion object {
        const val KEY_ENTRIES = "calendarEntries"
    }
}

/** True when this package's notifications are visible on the lock screen. */
fun LockSettingsStore.isVisible(entry: LockNotification): Boolean =
    entry.packageName !in excludedApps

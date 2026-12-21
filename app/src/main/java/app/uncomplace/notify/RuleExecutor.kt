package app.uncomplace.notify

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.service.notification.StatusBarNotification
import app.uncomplace.rules.Action
import app.uncomplace.rules.ActionType
import app.uncomplace.rules.NotificationEvent
import app.uncomplace.rules.RingerMode
import app.uncomplace.rules.Held
import app.uncomplace.rules.RuleStore
import app.uncomplace.rules.Summary
import app.uncomplace.rules.SummaryGroup
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Does what a rule decided.
 *
 * Android does not let an app change another app's notification: it can only cancel it, or post
 * its own. So muting is a cancel followed by a quiet copy of our own, a snooze is a cancel and a
 * later copy, and an alarm is our own notification on the alarm channel. Each of those is marked
 * below with what it costs, because a copy is not the original: the app's own actions go away
 * unless the copy carries them, and tapping a copy opens the app rather than that notification.
 */
class RuleExecutor(private val context: Context, private val store: RuleStore) {

    private val manager = context.getSystemService(NotificationManager::class.java)
    private val handler = Handler(Looper.getMainLooper())

    /** Notifications a batch rule is holding, so the window's end can put them back. */
    private val held = LinkedHashMap<String, HeldCopy>()

    /** The newest notification key a keep-latest rule saw, per rule. */
    private val latest = HashMap<String, String>()

    private data class HeldCopy(
        val event: NotificationEvent,
        val title: String,
        val text: String,
        val packageName: String,
        val channelId: String,
    )

    fun apply(decision: app.uncomplace.rules.Decision, sbn: StatusBarNotification, event: NotificationEvent) {
        val action = decision.action
        val what = when (action.type) {
            ActionType.Mute -> mute(event)
            ActionType.Dismiss -> dismiss(event)
            ActionType.Cooldown -> mute(event)

            ActionType.Batch -> hold(event, sbn)
            ActionType.SnoozeButton -> snooze(event, sbn, action)
            ActionType.UndoDismiss -> registerUndo(event, sbn)

            ActionType.Secret -> replaceWithSecret(event, sbn, action)
            ActionType.Sticky -> repost(event, sbn, ongoing = true)
            ActionType.CustomAlert -> repost(event, sbn, customAlert = true, action = action)
            ActionType.KeepLatest -> keepLatest(decision, event)
            ActionType.ToggleRule -> toggle(decision)

            ActionType.Alarm -> AlarmSurface.show(context, event, action)
            ActionType.RemindMe -> remind(event, action)
            ActionType.Speak -> Speaker.say(context, phrase(event, action))
            ActionType.Flashlight -> Flash.blink(context, action)
            ActionType.Unsilence -> unsilence(event, action)

            ActionType.CopyCode -> copyCode(event, action)
            ActionType.OpenNotification -> open(sbn)
            ActionType.PressButton -> pressButton(sbn, action)
            ActionType.Reply -> reply(sbn, action)
            ActionType.ShareButton -> repost(event, sbn, share = true)

            ActionType.SetRinger -> setRinger(action)
            ActionType.TriggerTasker -> broadcast("net.dinglisch.android.taskerm.ACTION_NOTIFICATION", event)
            ActionType.TriggerMacroDroid -> broadcast("com.joaomgcd.macrodroid.notification", event)

            ActionType.RestoreAfterReboot -> storeForReboot(event)
            ActionType.Summarize -> hold(event, sbn)

            // Not possible from a notification listener, and said so rather than faked:
            // a pocket check needs the power button, a call rejection needs the telecom role,
            // and a summary that survives a reboot needs the app to own the notification.
            ActionType.PocketCheck,
            ActionType.RejectCall,
            -> "not possible on this Android version"
        }
        store.record(
            app.uncomplace.rules.HistoryEntry(
                at = System.currentTimeMillis(),
                packageName = event.packageName,
                appLabel = event.appLabel,
                title = event.title,
                ruleName = decision.ruleName,
                what = "${action.type.json}: $what",
            ),
        )
    }

    /**
     * Releases what a window was holding. A batch rule's notifications come back one by one; a
     * summarize rule's become one summary, posted now, because a summary is a picture of the whole
     * window and cannot be drawn before the window is over.
     */
    fun release(due: List<Held>) {
        Summary.groups(due).forEach { group ->
            val copies = group.events.mapNotNull { held.remove(it.key) }
            if (copies.isEmpty()) return@forEach
            copies.forEach { copy ->
                postCopy(copy.event, copy.title, copy.text, quiet = true, group = group.groupKey)
            }
            postSummary(group)
        }
        due.filterNot { it.summary }.forEach { item ->
            val copy = held.remove(item.event.key) ?: return@forEach
            postCopy(copy.event, copy.title, copy.text, quiet = false)
        }
    }

    /** The single notification a summarize rule leaves behind, under the app's own group. */
    private fun postSummary(group: SummaryGroup) {
        Channels.ensure(context)
        val text = group.text()
        val builder = Notification.Builder(context, Channels.QUIET)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(group.title())
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setGroup(group.groupKey)
            .setGroupSummary(true)
            .setAutoCancel(true)
        val launch = context.packageManager.getLaunchIntentForPackage(group.packageName)
        if (launch != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(
                    context,
                    SUMMARY_ID,
                    launch,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        }
        runCatching { manager.notify(group.groupKey, SUMMARY_ID, builder.build()) }
    }

    /** Puts back everything a batch rule was holding once its window is over. */
    fun releaseHeld(keys: List<String>) {
        keys.forEach { key ->
            val copy = held.remove(key) ?: return@forEach
            postCopy(copy.event, copy.title, copy.text, quiet = false)
        }
    }

    fun heldKeys(): List<String> = held.keys.toList()

    // ---- silence -------------------------------------------------------------------------

    private fun mute(event: NotificationEvent): String {
        manager.cancel(event.tag, event.id)
        // The copy is what keeps the notification visible while it stops making noise. Low
        // importance means no sound, no vibration and no heads-up, and it stays in the shade.
        postCopy(event, event.title, event.text, quiet = true)
        if (store.muteMode == RuleStore.MUTE_HIGH) {
            return if (quietPhone()) {
                "muted, and the phone quietened for 30s"
            } else {
                "muted; Do Not Disturb access is off, so the phone stayed as it was"
            }
        }
        return "muted, kept in the shade"
    }

    /**
     * The "high" mute: Do Not Disturb for 30 seconds, then back to whatever it was. It is the only
     * lever that stops an alert already on its way from the app itself, and it needs its own
     * permission; without it the mute still runs and the history says so.
     */
    private fun quietPhone(): Boolean {
        if (!manager.isNotificationPolicyAccessGranted) return false
        val before = manager.currentInterruptionFilter
        manager.setInterruptionFilter(android.app.NotificationManager.INTERRUPTION_FILTER_NONE)
        handler.postDelayed({ manager.setInterruptionFilter(before) }, 30_000L)
        return true
    }

    private fun dismiss(event: NotificationEvent): String {
        manager.cancel(event.tag, event.id)
        return "dismissed"
    }

    private fun unsilence(event: NotificationEvent, action: Action): String {
        val audio = context.getSystemService(AudioManager::class.java) ?: return "no audio service"
        val previous = audio.ringerMode
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        postCopy(event, event.title, event.text, quiet = false, loud = true)
        handler.postDelayed({ audio.ringerMode = previous }, 20_000L)
        return "rang through silent for 20s"
    }

    // ---- delay ---------------------------------------------------------------------------

    private fun hold(event: NotificationEvent, sbn: StatusBarNotification): String {
        val extras = sbn.notification.extras
        held[event.key] = HeldCopy(
            event = event,
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
            packageName = event.packageName,
            channelId = sbn.notification.channelId ?: Channels.QUIET,
        )
        manager.cancel(event.tag, event.id)
        return "held until the batch window ends"
    }

    private fun snooze(event: NotificationEvent, sbn: StatusBarNotification, action: Action): String {
        val minutes = action.seconds.coerceAtLeast(60) / 60
        hold(event, sbn)
        handler.postDelayed({ releaseHeld(listOf(event.key)) }, action.seconds.coerceAtLeast(60) * 1000L)
        return "snoozed for $minutes minutes"
    }

    // ---- change --------------------------------------------------------------------------

    private fun replaceWithSecret(event: NotificationEvent, sbn: StatusBarNotification, action: Action): String {
        val title = action.text.ifBlank { event.appLabel }
        manager.cancel(event.tag, event.id)
        postCopy(event, title, "New notification", quiet = true)
        return "replaced with a generic one"
    }

    private fun repost(
        event: NotificationEvent,
        sbn: StatusBarNotification,
        ongoing: Boolean = false,
        share: Boolean = false,
        customAlert: Boolean = false,
        action: Action? = null,
    ): String {
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        manager.cancel(event.tag, event.id)
        postCopy(
            event,
            title,
            text,
            quiet = !customAlert,
            ongoing = ongoing,
            share = share,
            pattern = action?.pattern.orEmpty(),
            sound = action?.sound ?: true,
            vibrate = action?.vibrate ?: true,
        )
        return when {
            ongoing -> "made sticky"
            share -> "added a share button"
            customAlert -> "given its own alert"
            else -> "reposted"
        }
    }

    private fun keepLatest(decision: app.uncomplace.rules.Decision, event: NotificationEvent): String {
        val previous = latest[decision.ruleId]
        latest[decision.ruleId] = event.key
        if (previous == null || previous == event.key) return "first of its kind"
        val parts = previous.split('|')
        val tag = parts.getOrNull(2)
        val id = parts.getOrNull(1)?.toIntOrNull()
        if (id != null) manager.cancel(tag, id)
        return "replaced the earlier one"
    }

    private fun toggle(decision: app.uncomplace.rules.Decision): String {
        val target = decision.action.ruleId
        if (target.isBlank()) return "no rule named"
        store.toggle(target)
        return "switched $target"
    }

    // ---- attention -----------------------------------------------------------------------

    private fun remind(event: NotificationEvent, action: Action): String {
        val interval = action.repeatSeconds.coerceAtLeast(30) * 1000L
        val phrase = phrase(event, action)
        val repeats = 5
        for (index in 1..repeats) {
            handler.postDelayed({
                postCopy(event, event.title, event.text, quiet = false, loud = true)
                if (phrase.isNotBlank()) Speaker.say(context, phrase)
            }, interval * index)
        }
        return "reminding every ${interval / 1000}s, up to $repeats times"
    }

    private fun phrase(event: NotificationEvent, action: Action): String = when {
        action.text.isNotBlank() -> action.text
        else -> "${event.title}. ${event.text}"
    }

    // ---- automation ----------------------------------------------------------------------

    private fun open(sbn: StatusBarNotification): String {
        val intent = sbn.notification.contentIntent ?: return "no content intent to tap"
        return runCatching {
            intent.send()
            "opened"
        }.getOrElse { "could not open: ${it.message}" }
    }

    private fun pressButton(sbn: StatusBarNotification, action: Action): String {
        val actions = sbn.notification.actions ?: return "no buttons on this notification"
        val target = actions.getOrNull(action.buttonIndex) ?: return "no button at ${action.buttonIndex}"
        val intent = target.actionIntent ?: return "that button has no intent"
        return runCatching {
            intent.send()
            "pressed ${target.title}"
        }.getOrElse { "could not press: ${it.message}" }
    }

    private fun reply(sbn: StatusBarNotification, action: Action): String {
        val actions = sbn.notification.actions ?: return "no reply action"
        val target = actions.firstOrNull { it.remoteInputs?.isNotEmpty() == true }
            ?: return "this notification has no quick reply"
        val inputs = target.remoteInputs ?: return "no remote input"
        val intent = target.actionIntent ?: return "no intent"
        val results = android.os.Bundle()
        inputs.forEach { input -> results.putCharSequence(input.resultKey, action.text) }
        val fire = {
            runCatching {
                // The results ride on a fresh intent that is handed to the pending intent, which
                // is how a quick reply is filled in from outside the app that owns it.
                val filled = Intent()
                RemoteInput.addResultsToIntent(inputs, filled, results)
                intent.send(context, 0, filled)
                "replied \"${action.text}\""
            }.getOrElse { "could not reply: ${it.message}" }
        }
        return if (action.seconds > 0) {
            handler.postDelayed({ fire() }, action.seconds * 1000L)
            "replying in ${action.seconds}s"
        } else {
            fire()
        }
    }

    private fun copyCode(event: NotificationEvent, action: Action): String {
        val code = CodeFinder.find(event.title, event.text)
            ?: return "no code in that notification"
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("code", code))
        if (action.dismissToo) manager.cancel(event.tag, event.id)
        return "copied $code"
    }

    private fun setRinger(action: Action): String {
        val audio = context.getSystemService(AudioManager::class.java) ?: return "no audio service"
        when (action.ringer) {
            RingerMode.Silent -> audio.ringerMode = AudioManager.RINGER_MODE_SILENT
            RingerMode.Vibrate -> audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
            RingerMode.Sound -> audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
            null -> Unit
        }
        val dnd = action.dnd
        if (dnd != null) {
            val mode = if (dnd) {
                NotificationManager.INTERRUPTION_FILTER_PRIORITY
            } else {
                NotificationManager.INTERRUPTION_FILTER_ALL
            }
            if (manager.isNotificationPolicyAccessGranted) {
                manager.setInterruptionFilter(mode)
            } else {
                return "ringer set, but Do Not Disturb needs its own permission"
            }
        }
        return "ringer ${action.ringer?.json ?: "unchanged"}"
    }

    private fun broadcast(action: String, event: NotificationEvent): String {
        val intent = Intent(action).apply {
            putExtra("title", event.title)
            putExtra("text", event.text)
            putExtra("app", event.appLabel)
            putExtra("package", event.packageName)
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
        }
        context.sendBroadcast(intent)
        return "sent"
    }

    // ---- undo ----------------------------------------------------------------------------

    /** Notifications the user swiped away, so a restore prompt can bring them back. */
    private val removed = LinkedHashMap<String, Pair<NotificationEvent, Long>>()

    private fun registerUndo(event: NotificationEvent, sbn: StatusBarNotification): String {
        removed[event.key] = event to System.currentTimeMillis()
        return "restore prompt for 20s"
    }

    fun onRemoved(sbn: StatusBarNotification) {
        val key = eventKey(sbn)
        val entry = removed.remove(key) ?: return
        val event = entry.first
        val extras = sbn.notification.extras
        val title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty()
        val text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty()
        postCopy(event, title, text, quiet = true, restorePrompt = true)
        handler.postDelayed({ manager.cancel(RESTORE_TAG, event.id) }, 20_000L)
    }

    // ---- restore after reboot ------------------------------------------------------------

    private fun storeForReboot(event: NotificationEvent): String {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val existing = runCatching { JSONArray(prefs.getString(KEY_SNAPSHOT, "[]")) }.getOrDefault(JSONArray())
        val entry = JSONObject()
            .put("package", event.packageName)
            .put("app", event.appLabel)
            .put("id", event.id)
            .put("tag", event.tag ?: "")
            .put("title", event.title)
            .put("text", event.text)
            .put("at", System.currentTimeMillis())
        existing.put(entry)
        prefs.edit().putString(KEY_SNAPSHOT, existing.toString()).apply()
        return "remembered for the next boot"
    }

    /** Called once on boot: puts back what was on screen when the phone went down. */
    fun restoreAfterReboot() {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_SNAPSHOT, null) ?: return
        val array = runCatching { JSONArray(raw) }.getOrNull() ?: return
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            val event = NotificationEvent(
                packageName = entry.optString("package"),
                appLabel = entry.optString("app"),
                id = entry.optInt("id"),
                tag = entry.optString("tag").takeIf { it.isNotBlank() },
                title = entry.optString("title"),
                text = entry.optString("text"),
            )
            postCopy(event, event.title, event.text, quiet = true)
        }
        prefs.edit().remove(KEY_SNAPSHOT).apply()
    }

    // ---- the copy ------------------------------------------------------------------------

    /**
     * Our own notification standing in for the app's. It is deliberately plain: the app's icon,
     * the app's words, no sound when quiet, and a tap that opens the app.
     */
    private fun postCopy(
        event: NotificationEvent,
        title: String,
        text: String,
        quiet: Boolean,
        ongoing: Boolean = false,
        share: Boolean = false,
        restorePrompt: Boolean = false,
        loud: Boolean = false,
        pattern: List<Long> = emptyList(),
        sound: Boolean = true,
        vibrate: Boolean = true,
        group: String? = null,
    ) {
        val channel = if (quiet) Channels.QUIET else Channels.ALERT
        Channels.ensure(context)
        val builder = Notification.Builder(context, channel)
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle(title.ifBlank { event.appLabel })
            .setContentText(text)
            .setAutoCancel(!ongoing)
            .setOngoing(ongoing)
            .setOnlyAlertOnce(true)
        if (group != null) {
            builder.setGroup(group).setGroupSummary(false)
        }

        val launch = context.packageManager.getLaunchIntentForPackage(event.packageName)
        if (launch != null) {
            builder.setContentIntent(
                PendingIntent.getActivity(
                    context,
                    event.id,
                    launch,
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                ),
            )
        }
        if (share) {
            val send = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, "$title $text".trim())
            }
            val chooser = Intent.createChooser(send, "Share").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            builder.addAction(
                Notification.Action.Builder(
                    null,
                    "Share",
                    PendingIntent.getActivity(
                        context,
                        event.id + 1,
                        chooser,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    ),
                ).build(),
            )
        }
        if (restorePrompt) {
            builder.addAction(
                Notification.Action.Builder(null, "Restored", null).build(),
            )
        }
        if (loud) {
            builder.setDefaults(Notification.DEFAULT_ALL)
        }
        if (pattern.isNotEmpty()) {
            builder.setVibrate(pattern.toLongArray())
        }
        if (!sound) builder.setOnlyAlertOnce(true)
        if (!vibrate) builder.setVibrate(longArrayOf(0L))

        val tag = if (restorePrompt) RESTORE_TAG else event.tag
        runCatching { manager.notify(tag, event.id, builder.build()) }
    }

    private fun eventKey(sbn: StatusBarNotification): String =
        if (sbn.tag.isNullOrEmpty()) "${sbn.packageName}|${sbn.id}" else "${sbn.packageName}|${sbn.id}|${sbn.tag}"

    companion object {
        private const val PREFS = "uncomplace.reboot"
        private const val KEY_SNAPSHOT = "snapshot"
        private const val RESTORE_TAG = "uncomplace.restore"
        private const val SUMMARY_ID = 7100
    }
}

/** The two channels everything the rules post goes through. */
object Channels {
    const val QUIET = "uncomplace.quiet"
    const val ALERT = "uncomplace.alert"

    fun ensure(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        manager.createNotificationChannel(
            NotificationChannel(QUIET, "Quiet rules", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Notifications a rule silenced, still in the shade"
                setSound(null, null)
                enableVibration(false)
            },
        )
        manager.createNotificationChannel(
            NotificationChannel(ALERT, "Rule alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Notifications a rule raised: alarms, reminders, custom alerts"
            },
        )
    }
}

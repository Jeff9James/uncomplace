package app.uncomplace.capsule

import android.app.Notification
import android.app.RemoteInput
import android.content.Context
import android.content.Intent
import android.os.Bundle

/**
 * A reply, sent the way the notification itself offers it: the app's own action and its own
 * RemoteInput, so the capsule never posts anything a notification would not have posted.
 */
class CapsuleReply(
    private val action: Notification.Action,
    private val remoteInput: RemoteInput,
) {

    fun send(context: Context, text: String): Boolean = runCatching {
        val intent = Intent()
        val results = Bundle().apply {
            putCharSequence(remoteInput.resultKey, text)
        }
        RemoteInput.addResultsToIntent(arrayOf(remoteInput), intent, results)
        action.actionIntent.send(context, 0, intent)
    }.isSuccess
}

/**
 * The reply targets the notification listener has seen, keyed by the notification's own key. Only
 * a notification that actually carries a text reply action gets one, so the capsule shows Reply
 * where it will work and nowhere else.
 */
object CapsuleReplies {

    private val targets = mutableMapOf<String, CapsuleReply>()

    /** Record a reply target for [notificationKey], if the notification has one. */
    fun remember(notificationKey: String, notification: Notification): Boolean {
        val reply = notification.actions?.firstNotNullOfOrNull { action ->
            action.remoteInputs?.firstOrNull()?.let { input -> CapsuleReply(action, input) }
        } ?: return false
        targets[notificationKey] = reply
        return true
    }

    fun canReply(notificationKey: String): Boolean = targets.containsKey(notificationKey)

    fun send(context: Context, notificationKey: String, text: String): Boolean {
        if (text.isBlank()) return false
        val target = targets[notificationKey] ?: return false
        return target.send(context, text.trim())
    }

    fun forget(notificationKey: String) {
        targets.remove(notificationKey)
    }
}

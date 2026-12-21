package app.uncomplace.capsule.general

import android.app.KeyguardManager
import android.app.Notification
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Handler
import android.os.Looper
import app.uncomplace.capsule.CapsuleActivity
import app.uncomplace.capsule.CapsuleController

/** What a general notification's card is allowed to say. */
data class NotificationCardContent(
    val appLabel: String,
    val title: String,
    val text: String,
)

/**
 * The notifications the capsule had no card of its own for.
 *
 * Calls, messages, downloads, timers and music have a card each, because each of them is a thing
 * the capsule can do something about. Everything else - a bank, a calendar, a game, a shop - used
 * to be dropped on the floor. This is the floor: the app, its icon, its title and its text, shown
 * the moment it arrives.
 *
 * A general notification is a **flash, not a resident**: it is shown for [VISIBLE_MS] and then
 * goes by itself, because a capsule that held the last bank notification forever would hide the
 * cards the person made and the music they are playing. That is also why its rank is the lowest
 * of any activity.
 *
 * What it may say is the notification's own decision, not ours. A notification marked secret is
 * never drawn; a private one is drawn from the version its app published for the lock screen, and
 * when it published none and the phone is locked behind a secure keyguard, only the app's name is
 * drawn. That rule is [contentFor], and it is a pure function so it can be tested at every
 * visibility without a phone.
 */
object GeneralNotifications {

    /** How long a general notification stays in the capsule before it goes by itself. */
    const val VISIBLE_MS = 15_000L

    private val handler by lazy { Handler(Looper.getMainLooper()) }
    private val expiry = mutableMapOf<String, Runnable>()
    private val intents = mutableMapOf<String, PendingIntent>()

    /**
     * Whether a notification that reached the end of the capsule's own rules should still be
     * shown. Refused: our own notifications, one with nothing in it, a group summary (which is a
     * line about other notifications, not one itself), and a transport notification, which is the
     * music card's job and would otherwise flash on every track change.
     */
    fun qualifies(
        packageName: String,
        ownPackage: String,
        category: String?,
        flags: Int,
        hasTitle: Boolean,
        hasText: Boolean,
    ): Boolean {
        if (packageName == ownPackage) return false
        if (!hasTitle && !hasText) return false
        if (flags and Notification.FLAG_GROUP_SUMMARY != 0) return false
        if (category == Notification.CATEGORY_TRANSPORT) return false
        return true
    }

    /**
     * What the card may show, or null when it may not be drawn at all.
     *
     * - `VISIBILITY_SECRET`: never drawn. The app said the notification should not appear on a
     *   lock screen, and a capsule that draws over every app is a lock screen.
     * - `VISIBILITY_PUBLIC`: the title and the text as they are.
     * - `VISIBILITY_PRIVATE`: the public version's title and text when the app published one,
     *   because that version exists for exactly this. With no public version and the phone locked
     *   behind a secure keyguard, the app's name and nothing else. Unlocked, the person is holding
     *   the phone and the content is theirs to see.
     */
    fun contentFor(
        appLabel: String,
        title: String,
        text: String,
        visibility: Int,
        publicTitle: String?,
        publicText: String?,
        locked: Boolean,
    ): NotificationCardContent? = when (visibility) {
        Notification.VISIBILITY_SECRET -> null
        Notification.VISIBILITY_PUBLIC -> NotificationCardContent(appLabel, title, text)
        else -> {
            val hasPublic = !publicTitle.isNullOrBlank() || !publicText.isNullOrBlank()
            when {
                hasPublic -> NotificationCardContent(
                    appLabel = appLabel,
                    title = publicTitle.orEmpty(),
                    text = publicText.orEmpty(),
                )
                locked -> NotificationCardContent(appLabel = appLabel, title = "", text = "")
                else -> NotificationCardContent(appLabel, title, text)
            }
        }
    }

    /**
     * Whether the phone is locked behind a keyguard that actually keeps people out. A swipe-only
     * keyguard keeps nobody out, so it does not hide a notification's content.
     */
    fun lockedWithSecureKeyguard(context: Context): Boolean {
        val keyguard = context.getSystemService(KeyguardManager::class.java) ?: return false
        return runCatching { keyguard.isKeyguardLocked && keyguard.isDeviceSecure }
            .getOrDefault(false)
    }

    /** Publish the card, and arrange for it to go by itself. */
    fun show(
        controller: CapsuleController,
        activity: CapsuleActivity.Notification,
        contentIntent: PendingIntent?,
    ) {
        if (contentIntent != null) {
            intents[activity.key] = contentIntent
        } else {
            intents.remove(activity.key)
        }
        controller.publish(activity)
        expiry.remove(activity.key)?.let(handler::removeCallbacks)
        val runnable = Runnable {
            expiry.remove(activity.key)
            intents.remove(activity.key)
            controller.withdraw(activity.key)
        }
        expiry[activity.key] = runnable
        handler.postDelayed(runnable, VISIBLE_MS)
    }

    /** The notification is gone from the shade, so its card and its timer go with it. */
    fun forget(key: String) {
        expiry.remove(key)?.let(handler::removeCallbacks)
        intents.remove(key)
    }

    /**
     * Open what the notification was about: its own content intent, which lands on the exact
     * screen the person would have reached from the shade, or the app when it carries none.
     */
    fun open(context: Context, key: String, packageName: String): Boolean {
        val pending = intents[key]
        if (pending != null) {
            val sent = runCatching { pending.send() }.isSuccess
            if (sent) return true
        }
        val intent = context.packageManager.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }
}

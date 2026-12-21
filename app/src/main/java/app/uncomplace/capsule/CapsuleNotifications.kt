package app.uncomplace.capsule

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Notification access is what makes the capsule possible: it is how an app learns that a download
 * is running, a timer is counting, a call is ringing, and what the media session is playing.
 */
class CapsuleNotificationListener : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        CapsuleRuntime.onNotificationAccess(this, connected = true)
        activeNotifications?.forEach(CapsuleRuntime::onNotificationPosted)
    }

    override fun onListenerDisconnected() {
        CapsuleRuntime.onNotificationAccess(this, connected = false)
        super.onListenerDisconnected()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        CapsuleRuntime.onNotificationPosted(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        CapsuleRuntime.onNotificationRemoved(sbn)
    }

    companion object {
        fun component(context: Context) = ComponentName(context, CapsuleNotificationListener::class.java)
    }
}

/** Reading one notification into a capsule activity. Pure, so the rules are testable. */
object NotificationReading {

    /** The percentage a progress notification reports, or null when it is not a progress bar. */
    fun downloadPercent(progress: Int, max: Int, indeterminate: Boolean): Int? {
        if (indeterminate || max <= 0) return null
        if (progress < 0) return null
        return (progress.toLong() * 100L / max).toInt().coerceIn(0, 100)
    }

    /** A chronometer notification is a countdown when it counts down, otherwise a stopwatch. */
    fun timerIsCountdown(showChronometer: Boolean, countsDown: Boolean): Boolean =
        showChronometer && countsDown

    fun text(extras: Bundle, key: String): String =
        extras.getCharSequence(key)?.toString().orEmpty()
}

/**
 * The live activity sources, wired to the one controller the overlay reads.
 */
object CapsuleRuntime {

    val controller = CapsuleController()

    @Volatile
    private var settingsRef: CapsuleSettings? = null

    @Volatile
    var actions: CapsuleActions? = null

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var mediaWatcher: CapsuleMediaWatcher? = null

    @Volatile
    var layoutRefresh: (() -> Unit)? = null

    /**
     * The overlay is not focusable while it is just a pill, so it never takes the keyboard. A
     * reply needs the keyboard, so the window is told when to become focusable.
     */
    @Volatile
    var requestWindowFocus: ((Boolean) -> Unit)? = null

    fun settings(context: Context): CapsuleSettings {
        appContext = context.applicationContext
        return settingsRef ?: CapsuleSettings(context).also { settingsRef = it }
    }

    /** The per-app rules, created on first use from the context the overlay already has. */
    val appRules: CapsuleAppRules?
        get() = appContext?.let { context ->
            appRulesRef ?: CapsuleAppRules(context).also { appRulesRef = it }
        }

    @Volatile
    private var appRulesRef: CapsuleAppRules? = null

    /**
     * The package in front, as the last poll saw it. Compose state, so the capsule redraws the
     * moment the person switches app rather than on the next unrelated change.
     */
    var foreground by mutableStateOf<String?>(null)

    fun onNotificationAccess(service: NotificationListenerService, connected: Boolean) {
        val context = service.applicationContext
        appContext = context
        if (!connected) {
            mediaWatcher?.stop()
            mediaWatcher = null
            controller.withdrawWhere { it !is CapsuleActivity.Charging }
            return
        }
        if (mediaWatcher == null) {
            mediaWatcher = CapsuleMediaWatcher(context) { music ->
                if (music == null) controller.withdraw("music:") else controller.publish(music)
            }.also { it.start() }
        }
    }

    fun mediaController(): MediaController? = mediaWatcher?.currentController()

    fun onNotificationPosted(sbn: StatusBarNotification) {
        val notification = sbn.notification ?: return
        val extras = notification.extras ?: Bundle()
        val context = appContext ?: return
        if (sbn.packageName == context.packageName) return
        val label = labelFor(context, sbn.packageName)
        val title = NotificationReading.text(extras, Notification.EXTRA_TITLE)
        val text = NotificationReading.text(extras, Notification.EXTRA_TEXT)
        val key = sbn.key

        if (notification.category == Notification.CATEGORY_CALL) {
            controller.publish(
                CapsuleActivity.Call(label, title, text, sbn.packageName).withKey(key),
            )
            return
        }

        val percent = NotificationReading.downloadPercent(
            extras.getInt(Notification.EXTRA_PROGRESS, -1),
            extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0),
            extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE, false),
        )
        if (percent != null) {
            controller.publish(
                CapsuleActivity.Download(
                    title = title.ifBlank { label },
                    progress = extras.getInt(Notification.EXTRA_PROGRESS, 0),
                    max = extras.getInt(Notification.EXTRA_PROGRESS_MAX, 0),
                    packageName = sbn.packageName,
                ).withKey(key),
            )
            return
        }

        val showChronometer = extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER, false)
        if (showChronometer && notification.`when` > 0L) {
            val countsDown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN, false)
            controller.publish(
                CapsuleActivity.Timer(
                    label = title.ifBlank { label },
                    endsAtMillis = if (countsDown) notification.`when` else 0L,
                    countingUp = !countsDown,
                    startedAtMillis = if (countsDown) 0L else notification.`when`,
                    packageName = sbn.packageName,
                ).withKey(key),
            )
            return
        }

        if (notification.category == Notification.CATEGORY_MESSAGE ||
            notification.category == Notification.CATEGORY_EMAIL
        ) {
            CapsuleReplies.remember(key, notification)
            controller.publish(
                CapsuleActivity.Message(label, title, text, sbn.packageName).withKey(key),
            )
        }
    }

    fun onNotificationRemoved(sbn: StatusBarNotification) {
        val key = sbn.key
        CapsuleReplies.forget(key)
        controller.withdrawWhere { activity -> activity.key.endsWith(key) }
    }

    fun publishCharging(percent: Int, charging: Boolean) {
        if (charging) {
            controller.publish(CapsuleActivity.Charging(percent, true))
        } else {
            controller.withdraw(CapsuleActivity.Charging(percent, false).key)
        }
    }

    private fun labelFor(context: Context, packageName: String): String = runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)

    /**
     * A notification's own key is unique per notification; the activity key is the type plus that
     * key, so two different apps' timers do not overwrite each other.
     */
    private fun CapsuleActivity.withKey(key: String): CapsuleActivity = when (this) {
        is CapsuleActivity.Call -> copy(keyOverride = key)
        is CapsuleActivity.Download -> copy(keyOverride = key)
        is CapsuleActivity.Timer -> copy(keyOverride = key)
        is CapsuleActivity.Message -> copy(keyOverride = key)
        is CapsuleActivity.Music -> this
        is CapsuleActivity.Charging -> this
    }
}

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
import app.uncomplace.capsule.general.GeneralNotifications
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The capsule does not have a notification listener of its own.
 *
 * Android grants notification access per app, not per listener, so a second listener buys
 * nothing and creates two places that read the same stream and can disagree about what was
 * posted. RuleService is the app's one listener; it hands the capsule what the capsule needs.
 * This file keeps the reading rules, which are pure and tested on their own.
 */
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

    /** Why the island is on the screen. With no reason there is nothing drawn at all. */
    enum class IslandReason { TAP, NOTIFICATION, ACTIVITY }

    /**
     * Whether the island is up. Jeff's rule: the cutout is a plain hole until something asks for
     * the island, and it goes away again. The window still exists while this is false, because a
     * window is the only way to hear a tap on the punch hole; it draws nothing.
     */
    var islandShown by mutableStateOf(false)
        private set

    var islandReason by mutableStateOf<IslandReason?>(null)
        private set

    /** When a tap-opened island closes by itself. Zero means it stays until something closes it. */
    private var islandUntil = 0L

    fun showIsland(reason: IslandReason, holdMs: Long = ISLAND_HOLD_MS) {
        islandReason = reason
        islandShown = true
        val until = if (holdMs > 0) System.currentTimeMillis() + holdMs else 0L
        islandUntil = until
        // The island puts itself away at its own deadline. This is a single scheduled call at the
        // time it expires, not a clock that wakes the launcher to ask whether it has expired.
        expiry.removeCallbacks(expire)
        if (until > 0L) expiry.postDelayed(expire, (until - System.currentTimeMillis()).coerceAtLeast(1L))
    }

    fun hideIsland() {
        islandShown = false
        islandReason = null
        islandUntil = 0L
        expiry.removeCallbacks(expire)
    }

    private val expiry = android.os.Handler(android.os.Looper.getMainLooper())
    private val expire = Runnable { expireIsland() }

    /** Called when the island's own deadline arrives, so a tap-opened island does not stay for ever. */
    fun expireIsland(now: Long = System.currentTimeMillis()) {
        if (!islandShown) return
        if (islandUntil == 0L || now < islandUntil) return
        hideIsland()
    }

    const val ISLAND_HOLD_MS = 8000L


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

    /**
     * Room above the pill, in pixels, published by the service every time it places the window.
     * The overlay reads it to decide whether a card can open upward at all.
     */
    var riseRoomPx by mutableIntStateOf(0)

    /**
     * How far the window has risen to make room for a card opening upward, published by the
     * overlay and subtracted from the window's y by the service. Zero means "opening downward",
     * which is the shape the window had before this existed.
     */
    var risePx by mutableIntStateOf(0)

    /**
     * Whether the window sits at the top of the display and the Compose side pads the capsule down
     * by the display cutout's own inset. That is the placement the phone reports, rather than a
     * number worked out from the display's cutout rect and the window's gravity.
     */
    var placeByInsets by mutableStateOf(true)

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

    /**
     * The cutout the overlay was last laid out on. The window and the Compose content both measure
     * themselves from it, so the drawn pill cannot drift from the window it sits in.
     */
    var cutout by mutableStateOf(CapsuleCutout())

    /**
     * Asks the person for the camera, when a feature that needs it is first used. The launcher
     * activity installs this; nothing asks for the camera before the torch or the mirror is
     * touched, because a permission dialog on first launch reads as the app wanting the camera for
     * no reason, and he asked exactly that.
     */
    var requestCamera: (() -> Unit)? = null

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
        // A notification is one of the things that brings the island up; it goes away on its own.
        showIsland(IslandReason.NOTIFICATION)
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
            return
        }

        // Everything the rules above had no card for still reaches the capsule, as a flash, and
        // only as far as the notification's own visibility allows.
        if (!GeneralNotifications.qualifies(
                packageName = sbn.packageName,
                ownPackage = context.packageName,
                category = notification.category,
                flags = notification.flags,
                hasTitle = title.isNotBlank(),
                hasText = text.isNotBlank(),
            )
        ) {
            return
        }
        val public = notification.publicVersion?.extras
        val content = GeneralNotifications.contentFor(
            appLabel = label,
            title = title,
            text = text,
            visibility = notification.visibility,
            publicTitle = public?.let { NotificationReading.text(it, Notification.EXTRA_TITLE) },
            publicText = public?.let { NotificationReading.text(it, Notification.EXTRA_TEXT) },
            locked = GeneralNotifications.lockedWithSecureKeyguard(context),
        ) ?: return
        GeneralNotifications.show(
            controller = controller,
            activity = CapsuleActivity.Notification(
                appLabel = content.appLabel,
                title = content.title,
                text = content.text,
                packageName = sbn.packageName,
                keyOverride = key,
            ),
            contentIntent = notification.contentIntent,
        )
    }

    fun onNotificationRemoved(sbn: StatusBarNotification) {
        val key = sbn.key
        CapsuleReplies.forget(key)
        GeneralNotifications.forget(key)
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
        is CapsuleActivity.Notification -> copy(keyOverride = key)
    }
}

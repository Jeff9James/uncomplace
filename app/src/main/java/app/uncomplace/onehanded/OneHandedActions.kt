package app.uncomplace.onehanded

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.AlarmClock
import android.provider.MediaStore
import android.provider.Settings
import android.widget.Toast
import androidx.annotation.StringRes
import app.uncomplace.R
import app.uncomplace.capsule.CapsuleAction
import app.uncomplace.capsule.CapsuleActions
import app.uncomplace.data.OneHandedAction
import app.uncomplace.filter.FilterPermissions
import app.uncomplace.flow.FlowAction
import app.uncomplace.lock.hasNotificationAccess
import app.uncomplace.lock.notificationListenerComponent
import app.uncomplace.notify.RuleService

/**
 * The rest of the one handed mode's actions, and the order they are offered in.
 *
 * Sensu publishes "over 70 actions" because it runs in an accessibility service, which can press
 * back, read the screen and (through Shizuku) change secure settings. This is what a launcher can
 * honestly do with the public APIs, plus the eight global actions the app's own flow runner
 * already performs. Nothing here is a stub that reports success: an action either happens, or it
 * says which grant it needs, or it says this phone cannot do it.
 *
 * Shizuku actions are deliberately absent. The user ruled Shizuku out as a privilege path, so
 * Night Light, grayscale, animation speed and show-taps are not offered here even though Sensu
 * sells them; the audit keeps those rows open by that decision, not by oversight.
 */

/** What an action asks of the person before it can run, so the picker can say so up front. */
enum class OneHandedNeed(@StringRes val labelRes: Int) {
    Nothing(R.string.onehanded_need_nothing),
    WriteSettings(R.string.onehanded_need_write_settings),
    PolicyAccess(R.string.onehanded_need_policy_access),
    Accessibility(R.string.onehanded_need_accessibility),
    NotificationAccess(R.string.onehanded_need_notification_access),

    /**
     * Usage access, which is how the app knows which app is in front without reading the screen.
     * The screen filter's per-app rules ask for the same grant.
     */
    UsageAccess(R.string.onehanded_need_usage_access),
}

/** The groups the action picker lists, in the order a thumb expects them. */
enum class OneHandedGroup(@StringRes val labelRes: Int) {
    System(R.string.onehanded_group_system),
    ThisApp(R.string.onehanded_group_this_app),
    Media(R.string.onehanded_group_media),
    Toggles(R.string.onehanded_group_toggles),
    Apps(R.string.onehanded_group_apps),
    SettingsPages(R.string.onehanded_group_settings),
}

/**
 * Every action, once, in the order the picker shows it.
 *
 * The order is written down here rather than taken from [OneHandedAction.entries] so the picker can
 * lead with the actions a thumb reaches for and put the settings pages last. A test holds the
 * two lists to the same set, so an action added to the enum and forgotten here fails the build
 * instead of going missing from the picker.
 */
object OneHandedCatalog {

    val groups: List<Pair<OneHandedGroup, List<OneHandedAction>>> = listOf(
        OneHandedGroup.System to listOf(
            OneHandedAction.BACK,
            OneHandedAction.HOME,
            OneHandedAction.RECENTS,
            OneHandedAction.NOTIFICATIONS,
            OneHandedAction.QUICK_SETTINGS,
            OneHandedAction.POWER_MENU,
            OneHandedAction.LOCK_SCREEN,
            OneHandedAction.SCREENSHOT,
            OneHandedAction.SCROLL_DOWN,
            OneHandedAction.SCROLL_UP,
            OneHandedAction.PAGE_DOWN,
            OneHandedAction.PAGE_UP,
            OneHandedAction.SCROLL_BOTTOM,
            OneHandedAction.SCROLL_TOP,
            OneHandedAction.SCREEN_TIMEOUT,
            OneHandedAction.CLEAR_NOTIFICATIONS,
            OneHandedAction.ROTATE_PORTRAIT,
            OneHandedAction.ROTATE_LANDSCAPE,
            OneHandedAction.ROTATE_AUTO,
        ),
        OneHandedGroup.ThisApp to listOf(
            OneHandedAction.SPLIT_SCREEN,
            OneHandedAction.APP_INFO_CURRENT,
            OneHandedAction.APP_NOTIFICATIONS_CURRENT,
        ),
        OneHandedGroup.Media to listOf(
            OneHandedAction.PLAY_PAUSE,
            OneHandedAction.NEXT_TRACK,
            OneHandedAction.PREVIOUS_TRACK,
            OneHandedAction.STOP_MEDIA,
            OneHandedAction.FAST_FORWARD,
            OneHandedAction.REWIND,
        ),
        OneHandedGroup.Toggles to listOf(
            OneHandedAction.PRIVACY_VEIL,
            OneHandedAction.FLASHLIGHT,
            OneHandedAction.AUTO_ROTATE,
            OneHandedAction.DO_NOT_DISTURB,
            OneHandedAction.WIFI,
            OneHandedAction.ADAPTIVE_BRIGHTNESS,
            OneHandedAction.RINGER_NORMAL,
            OneHandedAction.RINGER_VIBRATE,
            OneHandedAction.RINGER_SILENT,
            OneHandedAction.VOLUME_UP,
            OneHandedAction.VOLUME_DOWN,
            OneHandedAction.BRIGHTNESS_UP,
            OneHandedAction.BRIGHTNESS_DOWN,
            OneHandedAction.VOLUME_PANEL,
            OneHandedAction.INTERNET_PANEL,
            OneHandedAction.NFC_PANEL,
            OneHandedAction.CAST,
            OneHandedAction.BLUETOOTH,
            OneHandedAction.LOCATION,
            OneHandedAction.AIRPLANE,
            OneHandedAction.HOTSPOT,
        ),
        OneHandedGroup.Apps to listOf(
            OneHandedAction.CAMERA,
            OneHandedAction.DIALER,
            OneHandedAction.ALARMS,
            OneHandedAction.TIMERS,
            OneHandedAction.VOICE_ASSISTANT,
            OneHandedAction.WEB_SEARCH,
            OneHandedAction.APP_CALCULATOR,
            OneHandedAction.APP_CALENDAR,
            OneHandedAction.APP_CONTACTS,
            OneHandedAction.APP_EMAIL,
            OneHandedAction.APP_GALLERY,
            OneHandedAction.APP_MAPS,
            OneHandedAction.APP_MARKET,
            OneHandedAction.APP_MESSAGING,
            OneHandedAction.APP_MUSIC,
        ),
        OneHandedGroup.SettingsPages to listOf(
            OneHandedAction.SETTINGS,
            OneHandedAction.BATTERY,
            OneHandedAction.BATTERY_SAVER,
            OneHandedAction.DISPLAY,
            OneHandedAction.NIGHT_LIGHT,
            OneHandedAction.SOUND,
            OneHandedAction.APPS,
            OneHandedAction.NOTIFICATION_SETTINGS,
            OneHandedAction.NETWORK,
            OneHandedAction.STORAGE,
            OneHandedAction.ACCESSIBILITY,
            OneHandedAction.LANGUAGE,
            OneHandedAction.KEYBOARD,
            OneHandedAction.PRIVACY,
            OneHandedAction.SECURITY,
            OneHandedAction.ACCOUNTS,
            OneHandedAction.DATE_TIME,
            OneHandedAction.ABOUT,
            OneHandedAction.DEVELOPER,
            OneHandedAction.HOME_APP,
        ),
    )

    /** Every action the picker offers, flattened, for a test or a search. */
    val all: List<OneHandedAction> = groups.flatMap { it.second }

    private val groupOf: Map<OneHandedAction, OneHandedGroup> =
        groups.flatMap { (group, actions) -> actions.map { it to group } }.toMap()

    fun group(action: OneHandedAction): OneHandedGroup = groupOf[action] ?: OneHandedGroup.System

    /** The grant an action needs, for the line under its name in the picker. */
    fun need(action: OneHandedAction): OneHandedNeed = when (action) {
        OneHandedAction.BACK,
        OneHandedAction.HOME,
        OneHandedAction.RECENTS,
        OneHandedAction.NOTIFICATIONS,
        OneHandedAction.QUICK_SETTINGS,
        OneHandedAction.POWER_MENU,
        OneHandedAction.LOCK_SCREEN,
        OneHandedAction.SCREENSHOT,
        OneHandedAction.SCROLL_DOWN,
        OneHandedAction.SCROLL_UP,
        OneHandedAction.PAGE_DOWN,
        OneHandedAction.PAGE_UP,
        OneHandedAction.SCROLL_BOTTOM,
        OneHandedAction.SCROLL_TOP,
        -> OneHandedNeed.Accessibility

        OneHandedAction.SCREEN_TIMEOUT -> OneHandedNeed.WriteSettings

        OneHandedAction.CLEAR_NOTIFICATIONS -> OneHandedNeed.NotificationAccess

        OneHandedAction.SPLIT_SCREEN -> OneHandedNeed.Accessibility

        OneHandedAction.APP_INFO_CURRENT,
        OneHandedAction.APP_NOTIFICATIONS_CURRENT,
        -> OneHandedNeed.UsageAccess

        OneHandedAction.AUTO_ROTATE,
        OneHandedAction.ADAPTIVE_BRIGHTNESS,
        OneHandedAction.ROTATE_PORTRAIT,
        OneHandedAction.ROTATE_LANDSCAPE,
        OneHandedAction.ROTATE_AUTO,
        OneHandedAction.BRIGHTNESS_UP,
        OneHandedAction.BRIGHTNESS_DOWN,
        -> OneHandedNeed.WriteSettings

        OneHandedAction.DO_NOT_DISTURB,
        OneHandedAction.RINGER_NORMAL,
        OneHandedAction.RINGER_VIBRATE,
        OneHandedAction.RINGER_SILENT,
        -> OneHandedNeed.PolicyAccess

        OneHandedAction.PLAY_PAUSE,
        OneHandedAction.NEXT_TRACK,
        OneHandedAction.PREVIOUS_TRACK,
        OneHandedAction.STOP_MEDIA,
        OneHandedAction.FAST_FORWARD,
        OneHandedAction.REWIND,
        -> OneHandedNeed.NotificationAccess

        else -> OneHandedNeed.Nothing
    }
}

/**
 * Runs the actions that are not one of the five this launcher does by itself in [OneHandedRuntime].
 *
 * Every branch goes through something that already exists: the app's one accessibility service
 * through [OneHandedRuntime.runFlow], the capsule's one action set through [CapsuleActions], or a plain
 * system intent. There is no second implementation of an action anywhere in this file.
 */
object OneHandedRun {

    fun run(context: Context, action: OneHandedAction): OneHandedResult = when (action) {
        // The app's own flow runner, one step at a time.
        OneHandedAction.SCROLL_DOWN ->
            OneHandedRuntime.runFlow(context, FlowAction(FlowAction.TYPE_SCROLL, target = "forward"))

        OneHandedAction.SCROLL_UP ->
            OneHandedRuntime.runFlow(context, FlowAction(FlowAction.TYPE_SCROLL, target = "backward"))

        // The same swipe, longer, and a run of them for the two ends of a list. FlowScroll holds
        // what each one is; nothing here draws a path of its own.
        OneHandedAction.PAGE_DOWN ->
            OneHandedRuntime.runFlow(context, FlowAction(FlowAction.TYPE_SCROLL, target = "pageForward"))

        OneHandedAction.PAGE_UP ->
            OneHandedRuntime.runFlow(context, FlowAction(FlowAction.TYPE_SCROLL, target = "pageBackward"))

        OneHandedAction.SCROLL_BOTTOM ->
            OneHandedRuntime.runFlow(context, FlowAction(FlowAction.TYPE_SCROLL, target = "bottom"))

        OneHandedAction.SCROLL_TOP ->
            OneHandedRuntime.runFlow(context, FlowAction(FlowAction.TYPE_SCROLL, target = "top"))

        OneHandedAction.SCREEN_TIMEOUT -> screenTimeout(context)
        OneHandedAction.CLEAR_NOTIFICATIONS -> clearNotifications(context)

        // The app in front, worked out when the slice is pressed rather than when the ring opens.
        OneHandedAction.APP_INFO_CURRENT -> currentApp(context) { packageName ->
            OneHandedRuntime.appInfo(context, packageName)
        }

        OneHandedAction.APP_NOTIFICATIONS_CURRENT -> currentApp(context) { packageName ->
            OneHandedRuntime.appNotifications(context, packageName)
        }

        OneHandedAction.ROTATE_PORTRAIT -> rotate(context, "portrait")
        OneHandedAction.ROTATE_LANDSCAPE -> rotate(context, "landscape")
        OneHandedAction.ROTATE_AUTO -> rotate(context, "auto")

        // Media transport, through the capsule's action set and the one media session.
        OneHandedAction.PLAY_PAUSE -> OneHandedMedia.run(context, CapsuleAction.PlayPause)
        OneHandedAction.NEXT_TRACK -> OneHandedMedia.run(context, CapsuleAction.Next)
        OneHandedAction.PREVIOUS_TRACK -> OneHandedMedia.run(context, CapsuleAction.Previous)
        OneHandedAction.STOP_MEDIA -> OneHandedMedia.run(context, CapsuleAction.Stop)
        OneHandedAction.FAST_FORWARD -> OneHandedMedia.run(context, CapsuleAction.FastForward)
        OneHandedAction.REWIND -> OneHandedMedia.run(context, CapsuleAction.Rewind)

        // The same capsule actions the handle's gestures already run.
        OneHandedAction.VOLUME_UP -> capsule(context, CapsuleAction.VolumeUp)
        OneHandedAction.VOLUME_DOWN -> capsule(context, CapsuleAction.VolumeDown)
        OneHandedAction.BRIGHTNESS_UP -> brightness(context, CapsuleAction.BrightnessUp)
        OneHandedAction.BRIGHTNESS_DOWN -> brightness(context, CapsuleAction.BrightnessDown)

        OneHandedAction.ADAPTIVE_BRIGHTNESS -> toggleAdaptiveBrightness(context)
        OneHandedAction.RINGER_NORMAL -> setRinger(context, AudioManager.RINGER_MODE_NORMAL)
        OneHandedAction.RINGER_VIBRATE -> setRinger(context, AudioManager.RINGER_MODE_VIBRATE)
        OneHandedAction.RINGER_SILENT -> setRinger(context, AudioManager.RINGER_MODE_SILENT)

        // Panels where the phone has one, the settings page where it does not.
        OneHandedAction.VOLUME_PANEL ->
            panel(context, Settings.Panel.ACTION_VOLUME, Settings.ACTION_SOUND_SETTINGS)

        OneHandedAction.INTERNET_PANEL ->
            panel(context, Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_WIRELESS_SETTINGS)

        OneHandedAction.NFC_PANEL ->
            panel(context, Settings.Panel.ACTION_NFC, Settings.ACTION_NFC_SETTINGS)

        OneHandedAction.CAST -> page(context, Settings.ACTION_CAST_SETTINGS)
        OneHandedAction.BLUETOOTH -> page(context, Settings.ACTION_BLUETOOTH_SETTINGS)
        OneHandedAction.LOCATION -> page(context, Settings.ACTION_LOCATION_SOURCE_SETTINGS)
        OneHandedAction.AIRPLANE -> page(context, Settings.ACTION_AIRPLANE_MODE_SETTINGS)
        // Android publishes no hotspot panel, so the internet panel stands in for it, the same
        // way NFC and volume do, with the wireless settings page below Android 10.
        OneHandedAction.HOTSPOT ->
            panel(context, Settings.Panel.ACTION_INTERNET_CONNECTIVITY, Settings.ACTION_WIRELESS_SETTINGS)

        // Apps every phone has, found by the category Android reserves for them.
        OneHandedAction.APP_CALCULATOR -> category(context, Intent.CATEGORY_APP_CALCULATOR)
        OneHandedAction.APP_CALENDAR -> category(context, Intent.CATEGORY_APP_CALENDAR)
        OneHandedAction.APP_CONTACTS -> category(context, Intent.CATEGORY_APP_CONTACTS)
        OneHandedAction.APP_EMAIL -> category(context, Intent.CATEGORY_APP_EMAIL)
        OneHandedAction.APP_GALLERY -> category(context, Intent.CATEGORY_APP_GALLERY)
        OneHandedAction.APP_MAPS -> category(context, Intent.CATEGORY_APP_MAPS)
        OneHandedAction.APP_MARKET -> category(context, Intent.CATEGORY_APP_MARKET)
        OneHandedAction.APP_MESSAGING -> category(context, Intent.CATEGORY_APP_MESSAGING)
        OneHandedAction.APP_MUSIC -> category(context, Intent.CATEGORY_APP_MUSIC)

        OneHandedAction.CAMERA -> page(context, MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA)
        OneHandedAction.DIALER -> page(context, Intent.ACTION_DIAL)
        OneHandedAction.ALARMS -> page(context, AlarmClock.ACTION_SHOW_ALARMS)
        OneHandedAction.TIMERS -> page(context, AlarmClock.ACTION_SHOW_TIMERS)
        OneHandedAction.VOICE_ASSISTANT -> page(context, Intent.ACTION_VOICE_COMMAND)
        OneHandedAction.WEB_SEARCH -> page(context, Intent.ACTION_WEB_SEARCH)

        // Settings pages, all of them documented Android intents.
        OneHandedAction.BATTERY -> page(context, Intent.ACTION_POWER_USAGE_SUMMARY)
        OneHandedAction.BATTERY_SAVER -> page(context, Settings.ACTION_BATTERY_SAVER_SETTINGS)
        OneHandedAction.DISPLAY -> page(context, Settings.ACTION_DISPLAY_SETTINGS)
        OneHandedAction.NIGHT_LIGHT -> page(context, Settings.ACTION_NIGHT_DISPLAY_SETTINGS)
        OneHandedAction.SOUND -> page(context, Settings.ACTION_SOUND_SETTINGS)
        OneHandedAction.APPS -> page(context, Settings.ACTION_APPLICATION_SETTINGS)
        OneHandedAction.NOTIFICATION_SETTINGS -> page(context, Settings.ACTION_ALL_APPS_NOTIFICATION_SETTINGS)
        OneHandedAction.NETWORK -> page(context, Settings.ACTION_WIRELESS_SETTINGS)
        OneHandedAction.STORAGE -> page(context, Settings.ACTION_INTERNAL_STORAGE_SETTINGS)
        OneHandedAction.ACCESSIBILITY -> page(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
        OneHandedAction.LANGUAGE -> page(context, Settings.ACTION_LOCALE_SETTINGS)
        OneHandedAction.KEYBOARD -> page(context, Settings.ACTION_INPUT_METHOD_SETTINGS)
        OneHandedAction.PRIVACY -> page(context, Settings.ACTION_PRIVACY_SETTINGS)
        OneHandedAction.SECURITY -> page(context, Settings.ACTION_SECURITY_SETTINGS)
        OneHandedAction.ACCOUNTS -> page(context, Settings.ACTION_SYNC_SETTINGS)
        OneHandedAction.DATE_TIME -> page(context, Settings.ACTION_DATE_SETTINGS)
        OneHandedAction.ABOUT -> page(context, Settings.ACTION_DEVICE_INFO_SETTINGS)
        OneHandedAction.DEVELOPER -> page(context, Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS)
        OneHandedAction.HOME_APP -> page(context, Settings.ACTION_HOME_SETTINGS)

        else -> OneHandedResult.Unavailable(R.string.pie_action_missing)
    }

    /** One step of the app's flow runner, for the actions that need write-settings and not a service. */
    private fun rotate(context: Context, mode: String): OneHandedResult {
        if (!Settings.System.canWrite(context)) {
            return OneHandedResult.NeedsPermission(
                OneHandedRuntime.writeSettingsIntent(context),
                R.string.pie_needs_write_settings,
            )
        }
        return OneHandedRuntime.runFlow(
            context,
            FlowAction(FlowAction.TYPE_ROTATE, target = mode),
            needsAccessibility = false,
        )
    }

    private fun capsule(context: Context, action: CapsuleAction): OneHandedResult =
        if (CapsuleActions(context).run(action)) {
            OneHandedResult.Done
        } else {
            OneHandedResult.Unavailable(R.string.onehanded_action_failed)
        }

    /** The capsule owns the step, but a launcher without write-settings would only open a page. */
    private fun brightness(context: Context, action: CapsuleAction): OneHandedResult {
        if (!Settings.System.canWrite(context)) {
            return OneHandedResult.NeedsPermission(
                OneHandedRuntime.writeSettingsIntent(context),
                R.string.pie_needs_write_settings,
            )
        }
        return capsule(context, action)
    }

    private fun toggleAdaptiveBrightness(context: Context): OneHandedResult {
        if (!Settings.System.canWrite(context)) {
            return OneHandedResult.NeedsPermission(
                OneHandedRuntime.writeSettingsIntent(context),
                R.string.pie_needs_write_settings,
            )
        }
        val resolver = context.contentResolver
        val current = Settings.System.getInt(
            resolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
        )
        val next = if (current == Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC) {
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL
        } else {
            Settings.System.SCREEN_BRIGHTNESS_MODE_AUTOMATIC
        }
        return runCatching {
            Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS_MODE, next)
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.onehanded_action_failed) }
    }

    /**
     * Silent, vibrate or ring. Android only lets an app set the ringer mode with Do Not Disturb
     * access, so without it the slice opens the page that grants it instead of doing nothing.
     */
    private fun setRinger(context: Context, mode: Int): OneHandedResult {
        val audio = context.getSystemService(AudioManager::class.java)
            ?: return OneHandedResult.Unavailable(R.string.pie_volume_missing)
        val notifications = context.getSystemService(android.app.NotificationManager::class.java)
        if (notifications != null && !notifications.isNotificationPolicyAccessGranted) {
            return OneHandedResult.NeedsPermission(
                Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                R.string.pie_needs_policy_access,
            )
        }
        return runCatching {
            audio.ringerMode = mode
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.onehanded_action_failed) }
    }

    /**
     * The display's own timeout, stepped one place along a short ladder, and said out loud.
     *
     * `SCREEN_OFF_TIMEOUT` is a system setting rather than a secure one, so modify-system-settings
     * is enough and no service is involved. The ladder is short on purpose: a press has to land on
     * a value a person recognises, and the toast is the only way to say which one it landed on.
     */
    private fun screenTimeout(context: Context): OneHandedResult {
        if (!Settings.System.canWrite(context)) {
            return OneHandedResult.NeedsPermission(
                OneHandedRuntime.writeSettingsIntent(context),
                R.string.pie_needs_write_settings,
            )
        }
        val resolver = context.contentResolver
        val current = runCatching {
            Settings.System.getInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT)
        }.getOrNull()
        val next = TIMEOUTS_MS.firstOrNull { current == null || it > current } ?: TIMEOUTS_MS.first()
        return runCatching {
            Settings.System.putInt(resolver, Settings.System.SCREEN_OFF_TIMEOUT, next)
            toast(context, timeoutText(context, next))
            OneHandedResult.Done
        }.getOrElse {
            OneHandedResult.NeedsPermission(
                OneHandedRuntime.writeSettingsIntent(context),
                R.string.pie_needs_write_settings,
            )
        }
    }

    private fun timeoutText(context: Context, millis: Int): String {
        val seconds = millis / 1000
        return when {
            seconds < 60 -> context.resources.getQuantityString(
                R.plurals.onehanded_timeout_seconds,
                seconds,
                seconds,
            )
            seconds == 60 -> context.getString(R.string.onehanded_timeout_one_minute)
            else -> context.resources.getQuantityString(
                R.plurals.onehanded_timeout_minutes,
                seconds / 60,
                seconds / 60,
            )
        }
    }

    /**
     * Every notification the phone is showing, cleared through the app's own listener.
     *
     * The listener is the only door Android gives an app to another app's notifications, and this
     * app already asks for it for the rules and the capsule's music card, so this costs no new
     * grant. Without the grant the slice opens the page that turns it on rather than doing nothing.
     */
    private fun clearNotifications(context: Context): OneHandedResult {
        if (!hasNotificationAccess(context)) {
            return OneHandedResult.NeedsPermission(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                R.string.onehanded_needs_notification_access,
            )
        }
        return if (RuleService.clearAll()) {
            toast(context, context.getString(R.string.onehanded_notifications_cleared))
            OneHandedResult.Done
        } else {
            OneHandedResult.Unavailable(R.string.onehanded_notifications_failed)
        }
    }

    /**
     * The app in front, or the grant it takes to know.
     *
     * It comes from the same usage-access answer the current-app slice shows, so a slice that
     * names an app and the ring's own idea of "here" cannot disagree. Usage access is an app-op,
     * not a runtime permission, so the slice opens the page that grants it rather than doing
     * nothing. On the home screen this returns no app at all, because the launcher is what is in
     * front and acting on itself is not what the slice means.
     */
    private fun currentApp(context: Context, run: (String) -> OneHandedResult): OneHandedResult {
        if (!FilterPermissions.hasUsageAccess(context)) {
            return OneHandedResult.NeedsPermission(
                FilterPermissions.usageAccessIntent().addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                R.string.onehanded_needs_usage_access,
            )
        }
        val app = OneHandedLive.foreground(context)
            ?: return OneHandedResult.Unavailable(R.string.onehanded_no_app_in_front)
        return run(app.packageName)
    }

    /** A short line said on the main thread, whichever thread the action was run on. */
    private fun toast(context: Context, text: String) {
        if (text.isBlank()) return
        Handler(Looper.getMainLooper()).post {
            runCatching { Toast.makeText(context, text, Toast.LENGTH_SHORT).show() }
        }
    }

    /** The ladder a screen-timeout press steps along, in milliseconds, shortest first. */
    private val TIMEOUTS_MS = listOf(15_000, 30_000, 60_000, 120_000, 300_000, 600_000, 1_800_000)

    private fun panel(context: Context, panelAction: String, fallbackAction: String): OneHandedResult =
        page(
            context,
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) panelAction else fallbackAction,
        )

    private fun page(context: Context, intentAction: String): OneHandedResult = runCatching {
        context.startActivity(Intent(intentAction).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        OneHandedResult.Done
    }.getOrElse { OneHandedResult.Unavailable(R.string.onehanded_no_page) }

    private fun category(context: Context, category: String): OneHandedResult = runCatching {
        context.startActivity(
            Intent(Intent.ACTION_MAIN)
                .addCategory(category)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED),
        )
        OneHandedResult.Done
    }.getOrElse { OneHandedResult.Unavailable(R.string.onehanded_no_app) }
}

/**
 * The one place the one handed mode reaches a media session.
 *
 * A session is only visible to an app holding notification access, which this app already asks
 * for: the capsule's music card and the lock screen read the same grant. The transport itself is
 * the capsule's [CapsuleActions], so a play from the ring and a play from the capsule are the
 * same call.
 */
internal object OneHandedMedia {

    /** The session in front, or null when nothing is playing or the grant is missing. */
    fun controller(context: Context): MediaController? {
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
        return runCatching {
            manager.getActiveSessions(notificationListenerComponent(context)).firstOrNull()
        }.getOrNull()
    }

    fun hasAccess(context: Context): Boolean {
        val manager = context.getSystemService(MediaSessionManager::class.java) ?: return false
        return runCatching {
            manager.getActiveSessions(notificationListenerComponent(context))
            true
        }.getOrDefault(false)
    }

    fun run(context: Context, action: CapsuleAction): OneHandedResult {
        if (!hasAccess(context)) {
            return OneHandedResult.NeedsPermission(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                R.string.onehanded_needs_notification_access,
            )
        }
        val session = controller(context)
            ?: return OneHandedResult.Unavailable(R.string.onehanded_media_missing)
        val capsule = CapsuleActions(context).apply { media = session }
        return if (capsule.run(action)) {
            OneHandedResult.Done
        } else {
            OneHandedResult.Unavailable(R.string.onehanded_media_missing)
        }
    }

    /** How far through the song the session is, 0 to 1, or 0 when it will not say. */
    fun positionFraction(context: Context): Float {
        val session = controller(context) ?: return 0f
        val duration = session.metadata
            ?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION)
            ?: 0L
        if (duration <= 0L) return 0f
        val state = session.playbackState ?: return 0f
        if (state.state == PlaybackState.STATE_NONE) return 0f
        return (state.position.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }

    /** Seeks the session to a fraction of the song. */
    fun seek(context: Context, fraction: Float): OneHandedResult {
        if (!hasAccess(context)) {
            return OneHandedResult.NeedsPermission(
                Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                R.string.onehanded_needs_notification_access,
            )
        }
        val session = controller(context)
            ?: return OneHandedResult.Unavailable(R.string.onehanded_media_missing)
        val duration = session.metadata
            ?.getLong(android.media.MediaMetadata.METADATA_KEY_DURATION)
            ?: 0L
        if (duration <= 0L) return OneHandedResult.Unavailable(R.string.onehanded_media_missing)
        val target = (fraction.coerceIn(0f, 1f) * duration).toLong()
        return runCatching {
            session.transportControls.seekTo(target)
            OneHandedResult.Done
        }.getOrElse { OneHandedResult.Unavailable(R.string.onehanded_media_missing) }
    }
}

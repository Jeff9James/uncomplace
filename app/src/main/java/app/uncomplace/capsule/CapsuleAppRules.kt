package app.uncomplace.capsule

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Process
import android.provider.Settings

/**
 * What the capsule does while one app is in front. A rule exists only for an app the person has
 * said something about; every other app falls through to the global settings, so an empty store
 * behaves exactly like the capsule before this file existed.
 */
data class CapsuleAppRule(
    val packageName: String,
    val hidden: Boolean = false,
    val gestures: Map<CapsuleGesture, CapsuleAction> = emptyMap(),
)

/** The rules as pure functions, so the resolution is testable without a device. */
object CapsuleRules {

    /** The action a gesture runs in [packageName]: the app's own choice, else the global one. */
    fun actionFor(
        gesture: CapsuleGesture,
        rule: CapsuleAppRule?,
        global: CapsuleAction,
    ): CapsuleAction = rule?.gestures?.get(gesture) ?: global

    /** Whether the capsule is drawn at all in [packageName]. */
    fun visible(rule: CapsuleAppRule?): Boolean = rule?.hidden != true

    /**
     * A foreground event older than this is not believed. Usage events are only written when the
     * person changes app, so a phone sitting on one screen for an hour reports an hour-old event,
     * and that is still the app in front. The window exists for the other case: a device that has
     * stopped writing events (or a reboot) must not keep the last app's rule in force forever.
     */
    const val FOREGROUND_WINDOW_MS = 12L * 60L * 60L * 1000L

    fun isFresh(lastAt: Long, now: Long): Boolean =
        lastAt > 0L && now >= lastAt && now - lastAt <= FOREGROUND_WINDOW_MS
}

/**
 * Per-app rules on disk. Small and synchronous: a rule is read on every gesture and every redraw,
 * so it is a preference read, not a query.
 */
class CapsuleAppRules(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun ruleFor(packageName: String?): CapsuleAppRule? {
        if (packageName.isNullOrBlank()) return null
        val hidden = prefs.getBoolean(hiddenKey(packageName), false)
        val gestures = CapsuleGesture.entries.mapNotNull { gesture ->
            val action = prefs.getString(actionKey(packageName, gesture), null)
                ?: return@mapNotNull null
            CapsuleAction.fromId(action)?.let { gesture to it }
        }.toMap()
        if (!hidden && gestures.isEmpty()) return null
        return CapsuleAppRule(packageName, hidden, gestures)
    }

    fun setHidden(packageName: String, hidden: Boolean) {
        prefs.edit().putBoolean(hiddenKey(packageName), hidden).apply()
    }

    fun setAction(packageName: String, gesture: CapsuleGesture, action: CapsuleAction) {
        prefs.edit().putString(actionKey(packageName, gesture), action.id).apply()
    }

    fun clearAction(packageName: String, gesture: CapsuleGesture) {
        prefs.edit().remove(actionKey(packageName, gesture)).apply()
    }

    fun clear(packageName: String) {
        val edit = prefs.edit()
        edit.remove(hiddenKey(packageName))
        CapsuleGesture.entries.forEach { edit.remove(actionKey(packageName, it)) }
        edit.apply()
    }

    /** Every package with a rule, for a page that wants to show only what has been changed. */
    fun packagesWithRules(): Set<String> =
        prefs.all.keys.mapNotNull { key ->
            when {
                key.startsWith(HIDDEN_PREFIX) -> key.removePrefix(HIDDEN_PREFIX)
                key.startsWith(ACTION_PREFIX) -> key.removePrefix(ACTION_PREFIX).substringBefore('|')
                else -> null
            }
        }.toSet()

    private fun hiddenKey(packageName: String) = HIDDEN_PREFIX + packageName

    private fun actionKey(packageName: String, gesture: CapsuleGesture) =
        ACTION_PREFIX + packageName + "|" + gesture.id

    private companion object {
        const val PREFS = "uncomplace.capsule.apps"
        const val HIDDEN_PREFIX = "hidden:"
        const val ACTION_PREFIX = "action:"
    }
}

/**
 * Which app is in front. This is the one thing a launcher cannot know by itself: it sees its own
 * screen, not the app the person switched to. Usage access is the public way to ask, it is granted
 * from Settings by the person, and it is read-only.
 */
object CapsuleForeground {

    private const val POLL_WINDOW_MS = 60L * 1000L

    /** Whether the person has granted usage access. */
    fun canRead(context: Context): Boolean = runCatching {
        val appOps = context.getSystemService(AppOpsManager::class.java) ?: return false
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    /** The package in front, or null when usage access is missing or nothing was reported. */
    fun current(context: Context, now: Long = System.currentTimeMillis()): String? {
        if (!canRead(context)) return null
        return runCatching {
            val manager = context.getSystemService(UsageStatsManager::class.java) ?: return null
            val events = manager.queryEvents(now - CapsuleRules.FOREGROUND_WINDOW_MS, now)
            val event = UsageEvents.Event()
            var packageName: String? = null
            var lastAt = 0L
            while (events.hasNextEvent()) {
                events.getNextEvent(event)
                if (event.eventType != resumedEvent()) continue
                if (event.timeStamp >= lastAt) {
                    lastAt = event.timeStamp
                    packageName = event.packageName
                }
            }
            packageName?.takeIf { CapsuleRules.isFresh(lastAt, now) && it != context.packageName }
        }.getOrNull()
    }

    private fun resumedEvent(): Int = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        UsageEvents.Event.ACTIVITY_RESUMED
    } else {
        @Suppress("DEPRECATION")
        UsageEvents.Event.MOVE_TO_FOREGROUND
    }

    /** Where the person grants it. There is no runtime dialog for usage access. */
    fun grantIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
}

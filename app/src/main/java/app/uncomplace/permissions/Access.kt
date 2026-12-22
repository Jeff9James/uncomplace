package app.uncomplace.permissions

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import app.uncomplace.flow.FlowAccessibilityService
import app.uncomplace.notify.RuleService

/**
 * The one place that answers "may this feature work?" and "where does the user grant it?".
 *
 * Every feature that needs a permission reads it here, so the settings page, the service and the
 * banner can never disagree about whether it is granted, and so a new feature has one thing to
 * ask instead of its own copy of the check.
 */
enum class Access(val key: String) {
    /** Draw over other apps: anything that puts a window over the launcher. */
    OVERLAY("overlay"),

    /** Notification access: anything that reads notifications. */
    NOTIFICATIONS("notifications"),

    /** The accessibility service: anything that reads or drives other apps' windows. */
    ACCESSIBILITY("accessibility"),

    /** Write system settings: the brightness gestures, and nothing else. */
    MODIFY_SETTINGS("write_settings"),

    /** Usage access: which app is in front, for anything that hides or changes itself per app. */
    USAGE("usage"),
    ;

    fun isGranted(context: Context): Boolean {
        AccessProbe.override?.let { return it(this, context) }
        return grantedInSystem(context)
    }

    private fun grantedInSystem(context: Context): Boolean = when (this) {
        OVERLAY -> Settings.canDrawOverlays(context)
        // The system's own list of listener packages, which is the answer to "does this app hold
        // notification access" rather than "is this one component named in the setting".
        NOTIFICATIONS -> NotificationManagerCompat.getEnabledListenerPackages(context)
            .contains(context.packageName) || enabledListeners(context).contains(
            ComponentName(context, RuleService::class.java).flattenToString(),
        )
        // Our service, by component, out of the services the accessibility manager says are on.
        // "Some accessibility service is running" is not the question this row asks.
        ACCESSIBILITY -> accessibilityServiceOn(context)
        MODIFY_SETTINGS -> Settings.System.canWrite(context)
        USAGE -> usageAccess(context)
    }

    /** The system page that grants this, opened for this app rather than for the whole phone. */
    fun grantIntent(context: Context): Intent = when (this) {
        OVERLAY -> Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:" + context.packageName),
        )
        NOTIFICATIONS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
        MODIFY_SETTINGS -> Intent(
            Settings.ACTION_MANAGE_WRITE_SETTINGS,
            Uri.parse("package:" + context.packageName),
        )
        USAGE -> Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)
    }

    private companion object {
        /** Our accessibility service, as the accessibility manager lists it. */
        fun accessibilityServiceOn(context: Context): Boolean {
            val manager = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            val wanted = ComponentName(context, FlowAccessibilityService::class.java)
            val fromManager = manager?.getEnabledAccessibilityServiceList(
                android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
            )?.any { info ->
                val service = info.resolveInfo?.serviceInfo ?: return@any false
                service.packageName == wanted.packageName && service.name == wanted.className
            } ?: false
            // The manager can answer before the system has bound the service, and the setting is
            // the same fact written down; either one saying yes is a yes.
            return fromManager || enabledServices(context).contains(wanted.flattenToString())
        }

        /** Usage access, an app-op rather than a runtime permission. */
        fun usageAccess(context: Context): Boolean {
            val appOps = context.getSystemService(android.app.AppOpsManager::class.java) ?: return false
            val mode = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                appOps.unsafeCheckOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName,
                )
            } else {
                @Suppress("DEPRECATION")
                appOps.checkOpNoThrow(
                    android.app.AppOpsManager.OPSTR_GET_USAGE_STATS,
                    android.os.Process.myUid(),
                    context.packageName,
                )
            }
            return mode == android.app.AppOpsManager.MODE_ALLOWED
        }

        fun enabledListeners(context: Context): String =
            Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()

        fun enabledServices(context: Context): String =
            Settings.Secure.getString(context.contentResolver, "enabled_accessibility_services").orEmpty()
    }
}

/**
 * A seam for tests.
 *
 * The system's answer is what production reads. Robolectric's app-ops shadow does not always
 * answer the same question the platform does for overlay access, so a test that needs to change a
 * permission mid-screen sets it here instead of pretending to be the system.
 */
internal object AccessProbe {
    var override: ((Access, Context) -> Boolean)? = null
}

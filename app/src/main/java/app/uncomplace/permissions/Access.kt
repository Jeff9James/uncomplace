package app.uncomplace.permissions

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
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
    ;

    fun isGranted(context: Context): Boolean {
        AccessProbe.override?.let { return it(this, context) }
        return grantedInSystem(context)
    }

    private fun grantedInSystem(context: Context): Boolean = when (this) {
        OVERLAY -> Settings.canDrawOverlays(context)
        NOTIFICATIONS -> enabledListeners(context).contains(
            ComponentName(context, RuleService::class.java).flattenToString(),
        )
        ACCESSIBILITY -> enabledServices(context).contains(
            ComponentName(context, FlowAccessibilityService::class.java).flattenToString(),
        )
    }

    /** The system page that grants this, opened for this app rather than for the whole phone. */
    fun grantIntent(context: Context): Intent = when (this) {
        OVERLAY -> Intent(
            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
            Uri.parse("package:" + context.packageName),
        )
        NOTIFICATIONS -> Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
        ACCESSIBILITY -> Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    }

    private companion object {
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

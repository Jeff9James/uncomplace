package app.uncomplace.filter

import android.Manifest
import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Process
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * The four permissions this feature can need, each with the exact system screen that grants it.
 *
 * Nothing here is granted by the app on its own behalf: every one of them is a screen the user
 * has to visit, and every part of the filter that needs one is switched off, not faked, when the
 * answer is no.
 */
object FilterPermissions {

    /** Draw over other apps. Without it there is no overlay at all. */
    fun canDrawOverlays(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** Write settings. Needed only to change the system brightness, not to dim the screen. */
    fun canWriteSettings(context: Context): Boolean = Settings.System.canWrite(context)

    /**
     * Usage access, which is how a per-app rule learns which app is in front. It is an app-op,
     * not a runtime permission, so it is checked through [AppOpsManager].
     */
    fun hasUsageAccess(context: Context): Boolean {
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
        return mode == AppOpsManager.MODE_ALLOWED
    }

    /** Post notifications, so the filter's ongoing notification and its buttons can appear. */
    fun canPostNotifications(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            NotificationManagerCompat.from(context).areNotificationsEnabled()
        }

    /** Coarse location, which is only used to work out sunrise and sunset. */
    fun canReadLocation(context: Context): Boolean =
        ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

    /**
     * Flow's accessibility service, switched on in the system's accessibility settings. It is
     * what lets the filter reach the shade and the status bar; without it that row does nothing
     * and the rest of the filter is unaffected.
     */
    fun hasAccessibility(context: Context): Boolean {
        val manager = context.getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            ?: return false
        val expected = "${context.packageName}/${app.uncomplace.flow.FlowAccessibilityService::class.java.name}"
        return manager.getEnabledAccessibilityServiceList(
            android.accessibilityservice.AccessibilityServiceInfo.FEEDBACK_ALL_MASK,
        ).any { info ->
            info.resolveInfo?.serviceInfo?.let { "${it.packageName}/${it.name}" } == expected
        }
    }

    fun accessibilitySettingsIntent(): Intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)

    fun overlaySettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))

    fun writeSettingsIntent(): Intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)

    fun usageAccessIntent(): Intent = Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)

    fun notificationSettingsIntent(context: Context): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)

    fun locationSettingsIntent(): Intent = Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)

    /** The brightness the system is set to right now, 1 to 255, or null if it cannot be read. */
    fun readSystemBrightness(context: Context): Int? = runCatching {
        Settings.System.getInt(context.contentResolver, Settings.System.SCREEN_BRIGHTNESS)
    }.getOrNull()?.takeIf { it in 0..255 }

    /**
     * Writes the system brightness and puts the screen in manual mode first, because a value
     * written while adaptive brightness owns the backlight is overwritten on the next frame.
     */
    fun writeSystemBrightness(context: Context, level: Int): Boolean {
        if (!canWriteSettings(context)) return false
        return runCatching {
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS_MODE,
                Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.SCREEN_BRIGHTNESS,
                level.coerceIn(FilterConfig.MIN_BRIGHTNESS, FilterConfig.MAX_BRIGHTNESS),
            )
        }.isSuccess
    }
}

package app.uncomplace.capsule

import android.accessibilityservice.AccessibilityService
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import app.uncomplace.flow.FlowRuntime

/**
 * The actions that reach outside the app: the system's own Back, Home and Recents, a lock, and the
 * two display toggles.
 *
 * Every one of them goes through the accessibility service uncomplace already ships
 * ([FlowRuntime.accessibility]) rather than a second service, because a second one would be a
 * second grant on the phone, and the person has already made that one. Nothing here asks for device
 * admin: the service's own lock is smaller, needs no activation screen and puts no badge in
 * Settings.
 *
 * An action that cannot run says so and offers the grant it is missing. A gesture that does nothing
 * is the thing that makes a capsule feel broken.
 */
object CapsuleSystem {

    fun back(context: Context): Boolean =
        global(AccessibilityService.GLOBAL_ACTION_BACK) || askForService(context, "Back")

    fun recents(context: Context): Boolean =
        global(AccessibilityService.GLOBAL_ACTION_RECENTS) || askForService(context, "Recent apps")

    /** Home: the service's own Home first, then the home intent, which needs nothing at all. */
    fun home(context: Context): Boolean {
        if (global(AccessibilityService.GLOBAL_ACTION_HOME)) return true
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_HOME)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    /**
     * Lock the screen, through the service. There is no second mechanism: when the service is off
     * the action says what it needs and opens the one screen that turns it on.
     */
    fun lock(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
            global(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN)
        ) {
            return true
        }
        return askForService(context, "Locking the screen")
    }

    /** Auto-rotate on or off, which is the whole of the rotation toggle. */
    fun toggleRotation(context: Context): Boolean {
        if (!Settings.System.canWrite(context)) return askWriteSettings(context)
        return runCatching {
            val current = Settings.System.getInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                1,
            )
            Settings.System.putInt(
                context.contentResolver,
                Settings.System.ACCELEROMETER_ROTATION,
                nextRotation(current),
            )
            true
        }.getOrDefault(false)
    }

    /** Do Not Disturb on or off. Without policy access the action asks for it and stops there. */
    fun toggleDnd(context: Context): Boolean {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return false
        if (!manager.isNotificationPolicyAccessGranted) {
            val intent = Intent(Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching { context.startActivity(intent) }.isSuccess
        }
        return runCatching {
            manager.setInterruptionFilter(
                if (manager.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_ALL) {
                    NotificationManager.INTERRUPTION_FILTER_PRIORITY
                } else {
                    NotificationManager.INTERRUPTION_FILTER_ALL
                },
            )
            true
        }.getOrDefault(false)
    }

    /** Whether the service Back, Recents and the lock lean on is on right now. */
    fun hasService(): Boolean = FlowRuntime.hasAccessibility()

    fun openAccessibilitySettings(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess

    /**
     * The rotation setting that follows [current], which is the one piece of the toggle worth a
     * test: on is 1, off is 0, and anything unexpected turns rotation on.
     */
    fun nextRotation(current: Int): Int = if (current == 1) 0 else 1

    private fun global(code: Int): Boolean {
        val service = FlowRuntime.accessibility() ?: return false
        return runCatching { service.performGlobalAction(code) }.getOrDefault(false)
    }

    /** Says what the action needs, then opens the screen that grants it. */
    private fun askForService(context: Context, what: String): Boolean {
        runCatching {
            Toast.makeText(
                context,
                "$what needs the accessibility service",
                Toast.LENGTH_SHORT,
            ).show()
        }
        return openAccessibilitySettings(context)
    }

    private fun askWriteSettings(context: Context): Boolean = runCatching {
        context.startActivity(
            Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                .setData(Uri.parse("package:${context.packageName}"))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }.isSuccess
}

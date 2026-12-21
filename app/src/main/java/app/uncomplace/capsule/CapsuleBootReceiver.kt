package app.uncomplace.capsule

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings

/**
 * Row I3: the capsule survives a reboot.
 *
 * Before this, the capsule came back after a reboot only if something else started it: the
 * service is `START_STICKY`, which covers the process being killed, and nothing covers the phone
 * being turned off. The notification listener is rebound by the system, so the capsule's *sources*
 * came back on their own and the capsule itself did not, which is the worst version of this bug:
 * the grants look right and the pill is simply gone.
 *
 * It starts again only when the person left it on and the overlay grant is still held. A reboot
 * that turns a setting back on is worse than one that leaves it off, and an overlay service
 * started without `SYSTEM_ALERT_WINDOW` would throw inside the service rather than here.
 */
class CapsuleBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        if (!shouldStart(context)) return
        // The system refuses a foreground-service start from a broadcast on some OEM builds; a
        // failure here must never crash the boot, so it is contained.
        runCatching { CapsuleService.start(context) }
    }

    companion object {

        /** Whether the capsule is meant to be on, and still allowed to be. */
        fun shouldStart(context: Context): Boolean {
            val settings = CapsuleRuntime.settings(context)
            if (!settings.enabled) return false
            return runCatching { Settings.canDrawOverlays(context) }.getOrDefault(false)
        }
    }
}

package app.uncomplace.filter

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/**
 * A filter that was on before a reboot is on after it, provided there is something for it to do:
 * a schedule to wait for, a veil button or pocket mode.
 */
class FilterBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED &&
            intent.action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }
        val config = FilterStore.read(context)
        if (FilterService.shouldRun(config)) {
            FilterService.start(context)
        }
    }
}

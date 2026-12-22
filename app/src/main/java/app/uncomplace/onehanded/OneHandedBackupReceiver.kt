package app.uncomplace.onehanded

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.uncomplace.data.OneHandedStore

/**
 * The alarm's other end, and the boot's.
 *
 * A repeating alarm does not survive a restart, so the same receiver re-arms it when the phone
 * boots: without that, a scheduled backup stops being scheduled the first time the phone is turned
 * off, which is a silent failure nobody would notice until they needed the file.
 */
class OneHandedBackupReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val store = OneHandedStore(context)
        when (intent?.action) {
            ACTION_BACKUP -> {
                if (store.backupUri.isBlank()) return
                OneHandedBackup.writeNow(context, store.backupUri, store.setup)
            }

            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED ->
                OneHandedBackup.schedule(context, store.backupCadence)
        }
    }

    companion object {
        const val ACTION_BACKUP = "app.uncomplace.onehanded.BACKUP"
    }
}

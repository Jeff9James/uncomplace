package app.uncomplace.onehanded

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.uncomplace.data.OneHandedSetup

/**
 * The setup, written to a file the person chose, on a schedule they set.
 *
 * The file is a Storage Access Framework document: the person picks it once with the system's own
 * picker and the app keeps a persisted grant on that one document, so nothing here asks for
 * storage permission and nothing here can read or write any other file.
 *
 * The schedule is an inexact repeating alarm. Inexact on purpose: a backup of a launcher's
 * settings is not worth waking the phone for, and an exact alarm needs a permission Android 12
 * reserves for clocks and calendars.
 */
object OneHandedBackup {

    const val CADENCE_OFF = "off"
    const val CADENCE_DAILY = "daily"
    const val CADENCE_WEEKLY = "weekly"

    private const val REQUEST = 4107

    fun intervalMs(cadence: String): Long? = when (cadence) {
        CADENCE_DAILY -> AlarmManager.INTERVAL_DAY
        CADENCE_WEEKLY -> AlarmManager.INTERVAL_DAY * 7L
        else -> null
    }

    /** Arms, re-arms or cancels the alarm to match [cadence]. Safe to call on every change. */
    fun schedule(context: Context, cadence: String) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pending(context)
        manager.cancel(pending)
        val interval = intervalMs(cadence) ?: return
        manager.setInexactRepeating(
            AlarmManager.RTC,
            System.currentTimeMillis() + interval,
            interval,
            pending,
        )
    }

    /**
     * Writes the setup to the document now. Returns whether the phone let it: a document that was
     * deleted, or a grant that was revoked, fails here rather than silently doing nothing.
     */
    fun writeNow(context: Context, uriString: String, setup: OneHandedSetup): Boolean {
        if (uriString.isBlank()) return false
        return runCatching {
            context.contentResolver.openOutputStream(Uri.parse(uriString), "wt")?.use { output ->
                output.write(setup.toJson().toString(2).toByteArray(Charsets.UTF_8))
            } != null
        }.getOrDefault(false)
    }

    /** Whether the app still holds the grant on that document. */
    fun canWrite(context: Context, uriString: String): Boolean {
        if (uriString.isBlank()) return false
        return runCatching {
            context.contentResolver.openOutputStream(Uri.parse(uriString), "wt")?.close()
            true
        }.getOrDefault(false)
    }

    private fun pending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        REQUEST,
        Intent(context, OneHandedBackupReceiver::class.java)
            .setAction(OneHandedBackupReceiver.ACTION_BACKUP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

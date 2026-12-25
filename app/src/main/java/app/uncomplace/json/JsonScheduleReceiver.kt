package app.uncomplace.json

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

/**
 * What a document scheduled, arriving after the app is closed.
 *
 * The alarm is the phone's own, so it fires whether or not the launcher is running; what it does
 * is one notification, because a pasted document that can run code in the background is a
 * different promise from one that can remind the person of something.
 */
class JsonScheduleReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val label = intent.getStringExtra(EXTRA_LABEL).orEmpty().ifBlank { "Scheduled reminder" }
        runCatching {
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "JSON reminders", NotificationManager.IMPORTANCE_DEFAULT),
            )
            manager.notify(
                label.hashCode(),
                NotificationCompat.Builder(context, CHANNEL)
                    .setSmallIcon(android.R.drawable.ic_dialog_info)
                    .setContentTitle(label)
                    .setAutoCancel(true)
                    .build(),
            )
        }
    }

    companion object {
        const val CHANNEL = "json-reminders"
        const val EXTRA_LABEL = "label"
    }
}

package app.uncomplace.notify

import app.uncomplace.patterns.Patterns

import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.hardware.camera2.CameraManager
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import app.uncomplace.rules.Action
import app.uncomplace.rules.NotificationEvent
import java.util.Locale

/** The pieces the executor needs that are not the executor: speech, torch, codes, the alarm. */

/** Text to speech, for a rule that reads a notification out loud. */
object Speaker {

    fun say(context: Context, phrase: String) {
        if (phrase.isBlank()) return
        var engine: TextToSpeech? = null
        engine = TextToSpeech(context.applicationContext) { status ->
            if (status == TextToSpeech.SUCCESS) {
                engine?.language = Locale.getDefault()
                engine?.speak(phrase, TextToSpeech.QUEUE_FLUSH, null, "uncomplace")
            }
        }
    }
}

/** The camera flash, blinked in the rule's pattern. */
object Flash {

    fun blink(context: Context, action: Action) {
        val manager = context.getSystemService(CameraManager::class.java) ?: return
        val cameraId = runCatching { manager.cameraIdList.firstOrNull() }.getOrNull() ?: return
        val handler = Handler(Looper.getMainLooper())
        val pattern = action.pattern.ifEmpty { listOf(120L, 120L, 120L, 120L, 120L) }
        var elapsed = 0L
        var on = true
        pattern.forEach { step ->
            handler.postDelayed({
                runCatching { manager.setTorchMode(cameraId, on) }
                on = !on
            }, elapsed)
            elapsed += step
        }
        handler.postDelayed({ runCatching { manager.setTorchMode(cameraId, false) } }, elapsed + 50)
    }
}

/**
 * A one time code in a notification: four to eight digits, or a code with a separator. The first
 * match wins, because a notification with two codes is rare and the first is the one the app
 * meant.
 */
object CodeFinder {

    private val patterns = listOf(
        Patterns.CODE_DIGITS,
        Patterns.CODE_DASHED,
        Patterns.CODE_SPACED,
    )

    fun find(vararg fields: String): String? {
        fields.forEach { field ->
            patterns.forEach { pattern ->
                val match = pattern.find(field) ?: return@forEach
                return match.groupValues[1]
            }
        }
        return null
    }
}

/**
 * A full screen alarm, the way BuzzKill does it: its own notification on the alarm channel with a
 * full screen intent, so it comes up over the lock screen and rings through silent mode.
 */
object AlarmSurface {

    fun show(context: Context, event: NotificationEvent, action: Action) {
        Channels.ensure(context)
        val intent = Intent(context, AlarmActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            putExtra(AlarmActivity.EXTRA_TITLE, event.title.ifBlank { event.appLabel })
            putExtra(AlarmActivity.EXTRA_TEXT, event.text)
        }
        val pending = android.app.PendingIntent.getActivity(
            context,
            event.id,
            intent,
            android.app.PendingIntent.FLAG_IMMUTABLE or android.app.PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = android.app.Notification.Builder(context, Channels.ALERT)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(event.title.ifBlank { event.appLabel })
            .setContentText(event.text)
            .setCategory(android.app.Notification.CATEGORY_ALARM)
            .setFullScreenIntent(pending, true)
            .setAutoCancel(true)
            .setOngoing(false)
            .build()
        context.getSystemService(NotificationManager::class.java)
            ?.notify(ALARM_TAG, event.id, notification)
        if (action.sound) runCatching { context.startActivity(intent) }
    }

    private const val ALARM_TAG = "uncomplace.alarm"
}

/** The screen an alarm rule puts up. Rings until dismissed, then stops. */
class AlarmActivity : Activity() {

    private var ringtone: Ringtone? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setShowWhenLocked(true)
        setTurnScreenOn(true)

        val title = intent.getStringExtra(EXTRA_TITLE).orEmpty()
        val text = intent.getStringExtra(EXTRA_TEXT).orEmpty()

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(64, 240, 64, 64)
        }
        layout.addView(TextView(this).apply {
            this.text = title
            textSize = 28f
        })
        layout.addView(TextView(this).apply {
            this.text = text
            textSize = 18f
            setPadding(0, 32, 0, 0)
        })
        layout.addView(Button(this).apply {
            this.text = "Dismiss"
            setOnClickListener { finish() }
        })
        setContentView(layout)

        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
        ringtone = RingtoneManager.getRingtone(this, uri)
        ringtone?.play()
    }

    override fun onDestroy() {
        ringtone?.stop()
        ringtone = null
        super.onDestroy()
    }

    companion object {
        const val EXTRA_TITLE = "title"
        const val EXTRA_TEXT = "text"
    }
}

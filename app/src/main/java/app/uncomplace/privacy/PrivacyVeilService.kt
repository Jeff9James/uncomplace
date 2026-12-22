package app.uncomplace.privacy

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.uncomplace.R

/**
 * The privacy veil over everything.
 *
 * The window is deliberately inert: not touchable and not focusable, so every tap and every
 * keystroke goes to whatever is underneath it, and it never takes focus from an app. It needs
 * draw-over-other-apps, which is an ordinary user grant.
 */
class PrivacyVeilService : Service() {

    private lateinit var windowManager: WindowManager
    private var view: PrivacyVeilView? = null

    // Held in a field on purpose: SharedPreferences keeps its listeners weakly, and one that can be
    // collected stops delivering changes without saying so.
    private val configListener = android.content.SharedPreferences.OnSharedPreferenceChangeListener { _, _ ->
        view?.render(PrivacyVeilStore.read(this))
    }

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WindowManager::class.java)
        startInForeground()
        applicationContext
            .getSharedPreferences(PrivacyVeilStore.PREFS, Context.MODE_PRIVATE)
            .registerOnSharedPreferenceChangeListener(configListener)
        show()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val config = PrivacyVeilStore.read(this)
        if (!config.enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        show()
        handler.removeCallbacks(foregroundPoll)
        handler.post(foregroundPoll)
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    /**
     * The veil drops by itself in the apps he picked. Usage access is the only public way to know
     * what is in front, so with the grant missing the list simply does nothing and the veil stays
     * up; the settings row says which grant it wants.
     */
    private val foregroundPoll = object : Runnable {
        override fun run() {
            val config = PrivacyVeilStore.read(this@PrivacyVeilService)
            val front = frontPackage()
            val shouldShow = config.enabled && (front == null || front !in config.autoApps)
            if (shouldShow) show() else hide()
            handler.postDelayed(this, POLL_MS)
        }
    }

    private fun frontPackage(): String? {
        val usage = runCatching { getSystemService(android.app.usage.UsageStatsManager::class.java) }
            .getOrNull() ?: return null
        val now = System.currentTimeMillis()
        val events = runCatching { usage.queryEvents(now - POLL_MS * 4, now) }.getOrNull() ?: return null
        var last: String? = null
        val event = android.app.usage.UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            if (event.eventType == android.app.usage.UsageEvents.Event.MOVE_TO_FOREGROUND) {
                last = event.packageName
            }
        }
        return last
    }

    private fun hide() {
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
    }

    private fun show() {
        val config = PrivacyVeilStore.read(this)
        val existing = view
        if (existing != null) {
            existing.render(config)
            return
        }
        if (!android.provider.Settings.canDrawOverlays(this)) return
        val veil = PrivacyVeilView(this)
        veil.render(config)
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply { gravity = Gravity.TOP or Gravity.START }
        val added = runCatching { windowManager.addView(veil, params) }.isSuccess
        if (added) view = veil
    }

    override fun onDestroy() {
        handler.removeCallbacks(foregroundPoll)
        runCatching {
            applicationContext
                .getSharedPreferences(PrivacyVeilStore.PREFS, Context.MODE_PRIVATE)
                .unregisterOnSharedPreferenceChangeListener(configListener)
        }
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        super.onDestroy()
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager?.createNotificationChannel(
                NotificationChannel(
                    CHANNEL,
                    getString(R.string.privacy_channel_name),
                    NotificationManager.IMPORTANCE_LOW,
                ).apply { setShowBadge(false) },
            )
        }
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setContentTitle(getString(R.string.privacy_notification_title))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    companion object {
        private const val CHANNEL = "uncomplace.privacy"
        private const val NOTIFICATION_ID = 4201
        private const val POLL_MS = 1500L

        fun start(context: Context) {
            val intent = Intent(context, PrivacyVeilService::class.java)
            runCatching { context.startForegroundService(intent) }
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, PrivacyVeilService::class.java)) }
        }
    }
}

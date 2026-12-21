package app.uncomplace.lock

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent

/**
 * The tab, drawn over the lock screen.
 *
 * This is the one thing in the app that needs an accessibility service, and the service is
 * declared as not being able to read the screen: it draws a window and it launches the panel when
 * that window is tapped, and it asks the system nothing about what is on screen. Drawing over the
 * keyguard has no public API in Android, and this is the supported route every lock-screen app
 * uses; the alternative, a full-screen activity, is what [LockPanelActivity] is for and cannot be
 * raised over the keyguard by itself.
 *
 * The tab is only added while the phone is locked. Android does not broadcast "the keyguard came
 * up" as such, so the service re-checks the keyguard on the events it already receives (screen on
 * and off, and a window coming to the front) instead of polling.
 */
class LockTabService : AccessibilityService() {

    private var settings: LockSettingsStore? = null
    private var tab: LockTabView? = null
    private var params: WindowManager.LayoutParams? = null
    private var showing = false

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_ON, Intent.ACTION_SCREEN_OFF, Intent.ACTION_USER_PRESENT ->
                    refresh()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        settings = LockSettingsStore(this)
        running = true
        registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_ON)
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_USER_PRESENT)
            },
        )
        refresh()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // The event is used as a clock, not as content: a window change is the moment the
        // keyguard's state may have changed, so the tab re-checks it then.
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) refresh()
    }

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        removeTab()
        running = false
        runCatching { unregisterReceiver(screenReceiver) }
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        removeTab()
        running = false
        runCatching { unregisterReceiver(screenReceiver) }
        super.onDestroy()
    }

    private fun refresh() {
        val settings = settings ?: return
        val keyguard = getSystemService(KeyguardManager::class.java)
        val locked = keyguard?.isKeyguardLocked == true
        if (settings.tabEnabled && locked) showTab(settings) else removeTab()
    }

    private fun showTab(settings: LockSettingsStore) {
        if (showing) {
            // A size or colour change in settings reaches the drawn tab without a restart.
            tab?.accent = accentOf(settings)
            tab?.invalidate()
            return
        }
        val density = resources.displayMetrics.density
        val thickness = (settings.tabThicknessDp * density).toInt().coerceAtLeast(1)
        val length = (settings.tabLengthDp * density).toInt().coerceAtLeast(1)

        val layoutParams = WindowManager.LayoutParams(
            if (settings.tabEdge == TabEdge.BOTTOM) length else thickness,
            if (settings.tabEdge == TabEdge.BOTTOM) thickness else length,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            android.graphics.PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = when (settings.tabEdge) {
                TabEdge.RIGHT -> Gravity.END or Gravity.CENTER_VERTICAL
                TabEdge.LEFT -> Gravity.START or Gravity.CENTER_VERTICAL
                TabEdge.BOTTOM -> Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
            }
            setTitle("uncomplace lock tab")
        }

        val view = LockTabView(this).apply {
            accent = accentOf(settings)
            contentDescription = "Open the lock panel"
            setOnClickListener { openPanel() }
        }

        val added = runCatching { windowManager().addView(view, layoutParams) }.isSuccess
        if (!added) return
        tab = view
        params = layoutParams
        showing = true
    }

    private fun removeTab() {
        val view = tab ?: return
        runCatching { windowManager().removeView(view) }
        tab = null
        params = null
        showing = false
    }

    private fun windowManager(): WindowManager =
        getSystemService(WindowManager::class.java)

    private fun accentOf(settings: LockSettingsStore): Int =
        if (settings.accentArgb == 0) DEFAULT_ACCENT else settings.accentArgb

    /**
     * Opening the panel from here is allowed because the user just tapped this service's own
     * window: Android treats an interaction with a visible overlay as the user's own action, and
     * an accessibility service is one of the few components it lets start an activity anyway.
     */
    private fun openPanel() {
        val intent = Intent(this, LockPanelActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        runCatching { startActivity(intent) }
    }

    companion object {
        /** Whether the system has this service bound right now, for the settings page to show. */
        @Volatile
        var running: Boolean = false
            private set

        /** Whether the user has switched this service on in the phone's accessibility settings. */
        fun isEnabled(context: Context): Boolean {
            val enabled = android.provider.Settings.Secure.getString(
                context.contentResolver,
                android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val component = android.content.ComponentName(context, LockTabService::class.java)
            return enabled.split(':').any { entry ->
                android.content.ComponentName.unflattenFromString(entry) == component
            }
        }

        /** The colour the tab uses when the user has not picked one. */
        const val DEFAULT_ACCENT = 0xFFB9A7FF.toInt()
    }
}

/**
 * The tab itself: a rounded sliver in the accent colour, with a line down its middle so it reads
 * as a handle rather than as a stuck pixel.
 */
class LockTabView(context: Context) : View(context) {

    var accent: Int = LockTabService.DEFAULT_ACCENT

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG)
    private val grip = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        alpha = 90
        strokeWidth = 2f * resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        fill.color = accent
        val radius = minOf(width, height) / 2f
        canvas.drawRoundRect(RectF(0f, 0f, width.toFloat(), height.toFloat()), radius, radius, fill)
        val horizontal = width > height
        val centerX = width / 2f
        val centerY = height / 2f
        val half = (if (horizontal) width else height) / 2f * 0.35f
        if (horizontal) {
            canvas.drawLine(centerX - half, centerY, centerX + half, centerY, grip)
        } else {
            canvas.drawLine(centerX, centerY - half, centerX, centerY + half, grip)
        }
    }
}

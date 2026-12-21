package app.uncomplace.lock

import android.accessibilityservice.AccessibilityService
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/**
 * The tab that sits on the lock screen, drawn by the app's one accessibility service.
 *
 * This used to be a second [AccessibilityService] of its own. Two of them meant two permission
 * grants in the phone's settings, two "is running" notices, and a user who had to switch both on
 * for the launcher to work. The capability is the same one Flow's service already holds: it can
 * add a window of type TYPE_ACCESSIBILITY_OVERLAY. So the drawing lives here, as a plain class
 * that service owns, and there is exactly one accessibility service in the app.
 *
 * It reads nothing from the screen. It draws a tab while the keyguard is up, and it launches the
 * panel when the user taps it.
 */
class LockTab(private val service: AccessibilityService) {

    private var settings: LockSettingsStore? = null
    private var tab: LockTabView? = null
    private var showing = false

    /** Called when the service is connected: start following the keyguard. */
    fun attach() {
        settings = LockSettingsStore(service)
        running = true
        refresh()
    }

    /** Called when the service goes away, so no window outlives it. */
    fun detach() {
        removeTab()
        settings = null
        running = false
    }

    /**
     * Re-check the keyguard. Android has no "the keyguard came up" broadcast, so the service calls
     * this on the events it already receives: screen on and off, and a window coming to the front.
     */
    fun refresh() {
        val settings = settings ?: return
        val keyguard = service.getSystemService(KeyguardManager::class.java)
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
        val density = service.resources.displayMetrics.density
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

        val view = LockTabView(service).apply {
            accent = accentOf(settings)
            contentDescription = "Open the lock panel"
            setOnClickListener { openPanel() }
        }

        val added = runCatching {
            service.getSystemService(WindowManager::class.java).addView(view, layoutParams)
        }.isSuccess
        if (!added) return
        tab = view
        showing = true
    }

    private fun removeTab() {
        val view = tab ?: return
        runCatching {
            service.getSystemService(WindowManager::class.java).removeView(view)
        }
        tab = null
        showing = false
    }

    private fun accentOf(settings: LockSettingsStore): Int =
        if (settings.accentArgb == 0) DEFAULT_ACCENT else settings.accentArgb

    /**
     * Opening the panel from here is allowed because the user just tapped this service's own
     * window: Android treats an interaction with a visible overlay as the user's own action, and
     * an accessibility service is one of the few components it lets start an activity anyway.
     */
    private fun openPanel() {
        val intent = android.content.Intent(service, LockPanelActivity::class.java).apply {
            addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK or
                android.content.Intent.FLAG_ACTIVITY_NO_ANIMATION)
        }
        runCatching { service.startActivity(intent) }
    }

    companion object {
        /** Whether the app's accessibility service is bound right now, for the settings page. */
        @Volatile
        var running: Boolean = false
            private set

        /**
         * Whether the user has switched the app's accessibility service on. It is Flow's service
         * that draws the tab, so this asks about that one component and not about a lock service
         * that no longer exists.
         */
        fun isEnabled(context: Context): Boolean {
            val enabled = Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            ) ?: return false
            val component = ComponentName(
                context,
                app.uncomplace.flow.FlowAccessibilityService::class.java,
            )
            return enabled.split(':').any { entry ->
                ComponentName.unflattenFromString(entry) == component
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

    var accent: Int = LockTab.DEFAULT_ACCENT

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

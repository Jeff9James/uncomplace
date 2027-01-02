package app.uncomplace.flow

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import app.uncomplace.R

/**
 * The edge handle: a thin bar on one edge of the screen, over whatever app is open.
 *
 * It is a window, not part of the launcher, because the whole point is that the drawer opens from
 * inside another app. Tapping it, or dragging it toward the middle of the screen, opens the
 * drawer activity. The bar itself draws nothing but itself: no text, no icon, no colour a theme
 * would have to know about.
 *
 * The service is in the foreground because Android will not leave a window like this alive
 * otherwise, and the notification says what it is and stops it in one tap.
 */
class FlowOverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private var handle: FlowHandleView? = null
    private var params: WindowManager.LayoutParams? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startInForeground()
        windowManager = getSystemService(WindowManager::class.java)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        addHandle()
        return START_STICKY
    }

    override fun onDestroy() {
        removeHandle()
        super.onDestroy()
    }

    private fun addHandle() {
        val store = FlowStore(this)
        if (!store.enabled) return
        removeHandle()
        val density = resources.displayMetrics.density
        val width = (store.handleWidthDp * density).toInt()
        val height = (store.handleHeightDp * density).toInt()
        val screenHeight = resources.displayMetrics.heightPixels
        // The handle is drawn in the theme's own language when the theme is glass: the same fill
        // its panes fall back to and the same rim, at the same radius. It cannot refract anything -
        // an overlay over another app has no layer of ours to sample - so this is the theme's
        // material as it reads on a surface with nothing behind it, not a fake bend. The view keeps
        // its size, so the tap target he has is untouched.
        val themeset = runCatching { app.uncomplace.data.ThemesetStore(this).current }.getOrNull()
        val view = FlowHandleView(this, themeset?.glass?.takeIf { it.draws() })
        val layout = WindowManager.LayoutParams(
            width,
            height,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = (if (store.edge == "left") Gravity.START else Gravity.END) or
                Gravity.CENTER_VERTICAL
            // Where along the edge: the store keeps a percentage, the window wants a pixel offset
            // from the middle, which is what a centred gravity measures from.
            y = ((store.offsetPercent - 50) / 100f * screenHeight).toInt()
        }
        runCatching {
            windowManager.addView(view, layout)
            handle = view
            params = layout
        }
    }

    private fun removeHandle() {
        handle?.let { view -> runCatching { windowManager.removeView(view) } }
        handle = null
        params = null
    }

    private fun openDrawer() {
        val intent = Intent(this, FlowDrawerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching { startActivity(intent) }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.flow_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply { description = getString(R.string.flow_channel_note) }
            manager?.createNotificationChannel(channel)
        }
        val stop = PendingIntent.getService(
            this,
            0,
            Intent(this, FlowOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification: Notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_settings_cog)
            .setContentTitle(getString(R.string.flow_notification_title))
            .setContentText(getString(R.string.flow_notification_body))
            .setOngoing(true)
            .addAction(0, getString(R.string.flow_notification_stop), stop)
            .build()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    companion object {
        const val ACTION_STOP = "app.uncomplace.flow.STOP"
        const val ACTION_START = "app.uncomplace.flow.START"

        private const val CHANNEL_ID = "uncomplace.flow"
        private const val NOTIFICATION_ID = 41

        fun start(context: Context) {
            val intent = Intent(context, FlowOverlayService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, FlowOverlayService::class.java))
        }
    }
}

/**
 * The bar. It is drawn rather than inflated because it is three rounded corners and a press
 * state, and a layout file would be more code than the shape.
 */
class FlowHandleView(
    context: Context,
    /** The theme's glass, when the theme in force is a glass one. Null keeps the plain bar. */
    private val glass: app.uncomplace.data.GlassStyle? = null,
) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = glass?.let { parseHex(it.fallback, 0xFFE8E8E8.toInt()) } ?: 0xFFE8E8E8.toInt()
    }
    private val pressedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = glass?.let { parseHex(it.tint, 0xFFFFFFFF.toInt()) } ?: 0xFFFFFFFF.toInt()
    }
    private val rim = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1.5f * resources.displayMetrics.density
        color = glass?.let { parseHex(it.tint, 0x33FFFFFF) } ?: 0x00000000
    }

    private fun parseHex(value: String, fallback: Int): Int =
        runCatching { android.graphics.Color.parseColor(value) }.getOrDefault(fallback)
    private val bounds = RectF()
    private val touchSlop = 12f * resources.displayMetrics.density
    private var downX = 0f
    private var downY = 0f
    private var dragged = false

    override fun onDraw(canvas: Canvas) {
        val inset = width * 0.18f
        bounds.set(inset, height * 0.02f, width - inset, height * 0.98f)
        val radius = width / 2f
        canvas.drawRoundRect(bounds, radius, radius, if (isPressed) pressedPaint else paint)
        if (glass != null) canvas.drawRoundRect(bounds, radius, radius, rim)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.rawX
                downY = event.rawY
                dragged = false
                isPressed = true
                invalidate()
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                if (!dragged) {
                    val dx = kotlin.math.abs(event.rawX - downX)
                    val dy = kotlin.math.abs(event.rawY - downY)
                    if (dx > touchSlop || dy > touchSlop) {
                        dragged = true
                        isPressed = false
                        invalidate()
                        openDrawer()
                    }
                }
                return true
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                val wasTap = !dragged
                isPressed = false
                invalidate()
                if (wasTap && event.actionMasked == MotionEvent.ACTION_UP) openDrawer()
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun openDrawer() {
        val intent = Intent(context, FlowDrawerActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION)
        runCatching { context.startActivity(intent) }
    }
}

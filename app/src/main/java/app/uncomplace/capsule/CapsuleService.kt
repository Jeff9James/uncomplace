package app.uncomplace.capsule

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.BatteryManager
import android.os.Build
import android.hardware.display.DisplayManager
import android.view.Display
import android.os.IBinder
import android.view.Gravity
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.ComposeView
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import app.uncomplace.R

/**
 * The capsule itself: a foreground service that keeps one overlay window on screen and feeds it
 * from the notification listener and the battery. It is a service, not part of the home screen,
 * because the capsule has to survive the home screen being covered by an app.
 */
class CapsuleService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var settings: CapsuleSettings
    private val owner = OverlayOwner()
    private var view: ComposeView? = null
    private var actions: CapsuleActions? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var focusable = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())

    override fun onCreate() {
        super.onCreate()
        settings = CapsuleRuntime.settings(this)
        actions = CapsuleActions(this).also { CapsuleRuntime.actions = it }
        startInForeground()
        windowManager = getSystemService(WindowManager::class.java)

        owner.create()
        val overlay = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent { capsuleContent() }
        }
        windowManager.addView(overlay, windowParams())
        view = overlay

        CapsuleRuntime.layoutRefresh = { applyLayout() }
        CapsuleRuntime.requestWindowFocus = { wants ->
            if (focusable != wants) {
                focusable = wants
                applyLayout()
            }
        }
        registerBattery()
        handler.post(foregroundPoll)
        running = true
    }

    @Composable
    private fun capsuleContent() {
        CapsuleTheme {
            CapsuleOverlay(
                controller = CapsuleRuntime.controller,
                settings = settings,
                onAction = { action -> actions?.run(action) },
                onReply = { notificationKey, text ->
                    CapsuleReplies.send(this, notificationKey, text)
                },
                onReplyFocus = { wants -> CapsuleRuntime.requestWindowFocus?.invoke(wants) },
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_STICKY

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        handler.removeCallbacks(foregroundPoll)
        running = false
        CapsuleRuntime.layoutRefresh = null
        CapsuleRuntime.requestWindowFocus = null
        batteryReceiver?.let { runCatching { unregisterReceiver(it) } }
        batteryReceiver = null
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        owner.destroy()
        CapsuleRuntime.controller.clear()
        super.onDestroy()
    }

    /** The user's own nudge, applied to the window. Shape and size are drawn by Compose. */
    private fun applyLayout() {
        val overlay = view ?: return
        runCatching { windowManager.updateViewLayout(overlay, windowParams()) }
    }

    private fun windowParams(): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val cutoutTop = cutoutTopPx()
        val metrics = CapsuleGeometry.collapsed(
            density = density,
            shape = settings.shape,
            size = settings.size,
            screenWidthPx = resources.displayMetrics.widthPixels,
            cutoutTopPx = cutoutTop,
            offsetXDp = settings.offsetXDp,
            offsetYDp = settings.offsetYDp,
        )
        val flags = WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
            if (focusable) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        return WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            flags,
            PixelFormat.TRANSLUCENT,
        ).apply {
            softInputMode = if (focusable) {
                WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                    WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
            } else {
                WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
            }
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = (settings.offsetXDp * density).toInt()
            y = metrics.topPx
        }
    }

    /**
     * Which app is in front, polled rather than pushed: usage events have no listener, and the
     * question only matters while the capsule is on screen. Four seconds is slower than a person
     * switching app and far cheaper than a listener that does not exist.
     */
    private val foregroundPoll = object : Runnable {
        override fun run() {
            CapsuleRuntime.foreground = CapsuleForeground.current(this@CapsuleService)
            handler.postDelayed(this, FOREGROUND_POLL_MS)
        }
    }

    /**
     * Where the camera cutout ends, in pixels.
     *
     * [Context.getDisplay] is only legal on a context that is showing UI, so asking the service for
     * it throws and the runCatching would quietly answer 0, which puts the capsule on top of the
     * camera. The display comes from the DisplayManager instead. When the device reports no cutout
     * at all, the status bar's own height is the floor: the capsule starts below the system UI
     * rather than under the camera.
     */
    private fun cutoutTopPx(): Int {
        val fromCutout = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val manager = getSystemService(DisplayManager::class.java)
                manager?.getDisplay(Display.DEFAULT_DISPLAY)?.cutout?.boundingRectTop?.bottom ?: 0
            } else {
                0
            }
        }.getOrDefault(0)
        if (fromCutout > 0) return fromCutout
        return runCatching {
            val id = resources.getIdentifier("status_bar_height", "dimen", "android")
            if (id > 0) resources.getDimensionPixelSize(id) else 0
        }.getOrDefault(0)
    }

    private fun startInForeground() {
        val manager = getSystemService(NotificationManager::class.java)
        manager?.createNotificationChannel(
            NotificationChannel(CHANNEL, "Capsule", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Keeps the capsule running"
                setShowBadge(false)
            },
        )
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_widgets)
            .setContentTitle(getString(R.string.capsule_running_title))
            .setContentText(getString(R.string.capsule_running_body))
            .setOngoing(true)
            .setSilent(true)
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

    private fun registerBattery() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val data = intent ?: return
                val level = data.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                val scale = data.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
                val status = data.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                if (level < 0 || scale <= 0) return
                val percent = level * 100 / scale
                val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                    status == BatteryManager.BATTERY_STATUS_FULL
                CapsuleRuntime.publishCharging(percent, charging)
            }
        }
        batteryReceiver = receiver
        ContextCompat.registerReceiver(
            this,
            receiver,
            IntentFilter(Intent.ACTION_BATTERY_CHANGED),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    /**
     * Compose inside an overlay has no activity behind it, so the window's view tree is given the
     * owners a composition needs.
     */
    private class OverlayOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

        private val registry = LifecycleRegistry(this)
        private val savedState = SavedStateRegistryController.create(this)

        override val lifecycle: Lifecycle get() = registry
        override val savedStateRegistry: SavedStateRegistry get() = savedState.savedStateRegistry
        override val viewModelStore: ViewModelStore = ViewModelStore()

        fun create() {
            savedState.performRestore(null)
            registry.currentState = Lifecycle.State.RESUMED
        }

        fun destroy() {
            registry.currentState = Lifecycle.State.DESTROYED
            viewModelStore.clear()
        }
    }

    companion object {
        private const val CHANNEL = "capsule"
        private const val NOTIFICATION_ID = 41
        private const val FOREGROUND_POLL_MS = 4_000L

        @Volatile
        var running: Boolean = false
            private set

        fun start(context: Context) {
            val intent = Intent(context, CapsuleService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CapsuleService::class.java))
        }
    }
}

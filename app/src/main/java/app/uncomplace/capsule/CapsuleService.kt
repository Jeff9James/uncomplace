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
import android.graphics.Point
import android.graphics.Rect
import android.os.BatteryManager
import android.os.Build
import android.hardware.display.DisplayManager
import android.view.Display
import android.os.IBinder
import android.view.Gravity
import android.view.Surface
import android.view.WindowManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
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
    private lateinit var look: CapsuleLookSettings
    private val owner = OverlayOwner()
    private var view: ComposeView? = null
    private var actions: CapsuleActions? = null
    private var batteryReceiver: BroadcastReceiver? = null
    private var focusable = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private var haloView: ComposeView? = null

    /**
     * Whether the screen is on its side, as Compose state so the card can lay itself out for the
     * wide screen without a restart. Kept here rather than in [CapsuleRuntime] because the display
     * is the service's own to watch.
     */
    private val landscapeState = mutableStateOf(false)

    override fun onCreate() {
        super.onCreate()
        settings = CapsuleRuntime.settings(this)
        look = CapsuleLookSettings(this)
        landscapeState.value = CapsuleLandscape.isLandscape(rotationDegrees())
        actions = CapsuleActions(this).also { CapsuleRuntime.actions = it }
        startInForeground()
        windowManager = getSystemService(WindowManager::class.java)

        owner.create()
        val menu = CapsuleMenuStore.of(this)
        val notes = QuickNotesStore.of(this)
        val overlay = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent { capsuleContent(menu, notes) }
        }
        windowManager.addView(overlay, windowParams())
        view = overlay
        overlay.post { logPlacement() }
        addHalo()

        CapsuleRuntime.layoutRefresh = { applyLayout() }
        CapsuleRuntime.requestWindowFocus = { wants ->
            if (focusable != wants) {
                focusable = wants
                applyLayout()
            }
        }
        registerBattery()
        handler.post(foregroundPoll)
        registerRotation()
        running = true
    }

    @Composable
    private fun capsuleContent(menu: CapsuleMenuStore, notes: QuickNotesStore) {
        CapsuleTheme {
            CapsuleOverlay(
                controller = CapsuleRuntime.controller,
                settings = settings,
                look = look,
                landscape = landscapeState.value,
                menu = menu,
                notes = notes,
                onAction = { action -> actions?.run(action) },
                onReply = { notificationKey, text ->
                    CapsuleReplies.send(this, notificationKey, text)
                },
                onReplyFocus = { wants -> CapsuleRuntime.requestWindowFocus?.invoke(wants) },
                onLaunch = { component -> actions?.launch(component) },
            )
        }
    }

    /**
     * The charging ring is its own window, centred on the cutout and never touchable, so the ring
     * can sit around the camera hole instead of moving the pill that is drawn on it.
     */
    private fun addHalo() {
        val cutout = cutoutRectPx() ?: return
        val ring = CapsuleHalo.ring(
            leftPx = cutout[0],
            topPx = cutout[1],
            rightPx = cutout[2],
            bottomPx = cutout[3],
            density = resources.displayMetrics.density,
        ) ?: return
        val halo = ComposeView(this).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setContent { haloContent(ring) }
        }
        runCatching { windowManager.addView(halo, haloParams(ring)) }
            .onSuccess { haloView = halo }
    }

    @Composable
    private fun haloContent(ring: HaloRing) {
        val charging = CapsuleRuntime.controller.activities
            .filterIsInstance<CapsuleActivity.Charging>()
            .firstOrNull()
        if (charging != null && settings.showHalo) {
            CapsuleTheme { ChargingHalo(percent = charging.percent, ring = ring) }
        }
    }

    private fun haloParams(ring: HaloRing): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            ring.sizePx,
            ring.sizePx,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = ring.leftPx
            y = ring.topPx
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                // The ring is drawn around the cutout, so this window has to be allowed there.
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Hiding the capsule is a setting, not a mood: if it is off, a start from anywhere (boot,
        // the notification listener, a stale alarm) puts nothing on the screen and the service
        // goes away again.
        if (!settings.enabled) {
            stopSelf()
            return START_NOT_STICKY
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    /**
     * A rotation or a display change does not restart a service, so a cutout rect read at start
     * would still be the old one. This re-reads it and re-applies the window.
     */
    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        applyLayout()
    }

    override fun onDestroy() {
        handler.removeCallbacks(foregroundPoll)
        runCatching {
            getSystemService(DisplayManager::class.java)?.unregisterDisplayListener(displayListener)
        }
        running = false
        CapsuleRuntime.layoutRefresh = null
        CapsuleRuntime.requestWindowFocus = null
        batteryReceiver?.let { runCatching { unregisterReceiver(it) } }
        batteryReceiver = null
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        haloView?.let { runCatching { windowManager.removeView(it) } }
        haloView = null
        owner.destroy()
        CapsuleRuntime.controller.clear()
        super.onDestroy()
    }

    /** The user's own nudge, applied to the window. Shape and size are drawn by Compose. */
    private fun applyLayout() {
        val overlay = view ?: return
        runCatching { windowManager.updateViewLayout(overlay, windowParams()) }
        logPlacement()
    }

    /**
     * The cutout the display reports and the window that was actually placed, on one line, so the
     * distance between them is a number from the device rather than a claim. [window] is where the
     * view really is, asked after the layout, not where the parameters meant it to be.
     */
    private fun logPlacement() {
        val overlay = view ?: return
        val at = IntArray(2)
        runCatching { overlay.getLocationOnScreen(at) }
        val width = overlay.width
        val height = overlay.height
        if (width <= 0 || height <= 0) return
        val cutout = CapsuleRuntime.cutout
        android.util.Log.i(
            "CapsulePlacement",
            "cutout=[${cutout.left},${cutout.top}][${cutout.right},${cutout.bottom}] " +
                "window=[${at[0]},${at[1]}][${at[0] + width},${at[1] + height}]",
        )
    }

    private fun windowParams(): WindowManager.LayoutParams {
        val density = resources.displayMetrics.density
        val (screenWidthPx, screenHeightPx) = realSizePx()
        // One rect, read once, used by the window and by the pill Compose draws inside it, so the
        // two cannot disagree about where the camera is.
        val cutout = cutoutRect()
        CapsuleRuntime.cutout = cutout
        val metrics = CapsuleGeometry.collapsed(
            density = density,
            shape = settings.shape,
            size = settings.size,
            screenWidthPx = screenWidthPx,
            cutout = cutout,
            offsetXDp = settings.offsetXDp,
            offsetYDp = settings.offsetYDp,
        )
        val frame = CapsuleLandscape.frame(
            mode = look.landscape,
            rotationDegrees = rotationDegrees(),
            screenWidthPx = screenWidthPx,
            screenHeightPx = screenHeightPx,
            cutout = cutout,
            density = density,
            offsetXDp = settings.offsetXDp,
            offsetYDp = settings.offsetYDp,
            pillWidthPx = metrics.widthPx,
            pillHeightPx = metrics.heightPx,
        )
        // Portrait and the top cutout: the window starts at the top of the display and the Compose
        // side pads the capsule down by the cutout's own inset. Landscape beside a side cutout
        // keeps the frame's own placement, because there the cutout is not above the pill.
        val byInsets = !frame.fromStart
        CapsuleRuntime.placeByInsets = byInsets
        // The room above the pill is what decides whether a card can open upward, so it is
        // published on every placement rather than guessed at by the overlay.
        CapsuleRuntime.riseRoomPx = if (byInsets) cutout.bottom else frame.yPx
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
            // In landscape beside a side cutout the pill is placed from the left edge, so the
            // window is anchored to START; everywhere else it is centred, as it has always been.
            gravity = if (frame.fromStart) {
                Gravity.TOP or Gravity.START
            } else {
                Gravity.TOP or Gravity.CENTER_HORIZONTAL
            }
            x = frame.xPx
            // A card opening upward is made room for by moving the window up by the card's own
            // height, never past the top of the screen.
            y = if (byInsets) {
                // Zero, less the rise when a card opens upward: the padding inside does the rest.
                -CapsuleRuntime.risePx
            } else {
                (frame.yPx - CapsuleRuntime.risePx).coerceAtLeast(0)
            }
        }
    }

    /** The display's size in the orientation it is in now, which swaps on rotation. */
    private fun realSizePx(): Pair<Int, Int> {
        val display = runCatching {
            getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        }.getOrNull()
        val point = Point()
        runCatching {
            @Suppress("DEPRECATION")
            display?.getRealSize(point)
        }
        return if (point.x > 0 && point.y > 0) {
            point.x to point.y
        } else {
            resources.displayMetrics.widthPixels to resources.displayMetrics.heightPixels
        }
    }

    private fun rotationDegrees(): Int = runCatching {
        val display = getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
        when (display?.rotation) {
            Surface.ROTATION_90 -> 90
            Surface.ROTATION_180 -> 180
            Surface.ROTATION_270 -> 270
            else -> 0
        }
    }.getOrDefault(0)

    /**
     * The cutout as a plain rectangle for the geometry, in the orientation the screen is in now.
     *
     * This is not [cutoutRectPx], and the difference is the point: that one reads
     * `boundingRectTop` because the charging ring is drawn around a cutout on the top edge. On a
     * phone on its side the cutout is on a short edge, `boundingRectTop` is null, and a ring is
     * rightly not drawn. The window still has to know where the camera is, so this reads the
     * cutout's real rect. A display that reports none falls back to [cutoutTopPx], which is the
     * status bar's own height, as the rect's top edge.
     */
    private fun cutoutRect(): CapsuleCutout {
        val reported = runCatching {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return@runCatching null
            val display =
                getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY)
            // DisplayCutout has no single boundingRect: it reports the rects it knows about, one
            // per cutout, and the axis each is on changes with the screen's rotation. The union is
            // the region the camera actually occupies, whichever edge it is on.
            val cutout = display?.cutout ?: return@runCatching null
            val rects = cutout.boundingRects
            if (rects.isEmpty()) return@runCatching null
            val rect = Rect(rects.first())
            rects.drop(1).forEach { rect.union(it) }
            if (rect.width() <= 0 || rect.height() <= 0) return@runCatching null
            CapsuleCutout(rect.left, rect.top, rect.right, rect.bottom)
        }.getOrNull()
        if (reported != null) return reported
        // No cutout reported. The capsule still has to clear the system UI, so its top edge is the
        // status bar's height and its width is its own.
        val statusBar = cutoutTopPx()
        return CapsuleCutout(0, statusBar, 0, statusBar)
    }

    /**
     * The screen turns, the window is placed again. Without this the pill stays where portrait put
     * it while the camera it is drawn around has moved to the side of the screen. It runs beside
     * the foreground poll rather than replacing it: one watches which app is in front, the other
     * watches which way the screen is.
     */
    private fun registerRotation() {
        runCatching {
            getSystemService(DisplayManager::class.java)?.registerDisplayListener(
                displayListener,
                handler,
            )
        }
    }

    private val displayListener = object : DisplayManager.DisplayListener {
        override fun onDisplayAdded(displayId: Int) = Unit
        override fun onDisplayRemoved(displayId: Int) = Unit
        override fun onDisplayChanged(displayId: Int) {
            if (displayId != Display.DEFAULT_DISPLAY) return
            val landscape = CapsuleLandscape.isLandscape(rotationDegrees())
            if (landscape != landscapeState.value) landscapeState.value = landscape
            applyLayout()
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

    /**
     * The camera cutout as left, top, right and bottom in pixels, or null when the device reports
     * none: a ring around nothing is not drawn.
     */
    private fun cutoutRectPx(): IntArray? = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val manager = getSystemService(DisplayManager::class.java)
            val rect = manager?.getDisplay(Display.DEFAULT_DISPLAY)?.cutout?.boundingRectTop
            if (rect != null && rect.width() > 0 && rect.height() > 0) {
                intArrayOf(rect.left, rect.top, rect.right, rect.bottom)
            } else {
                null
            }
        } else {
            null
        }
    }.getOrNull()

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

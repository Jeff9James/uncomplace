package app.uncomplace.onehanded

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Intent
import android.graphics.Path
import android.graphics.Rect
import android.os.Build
import android.graphics.PixelFormat
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.WindowInsets
import android.view.accessibility.AccessibilityWindowInfo
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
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
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.LauncherRepository
import app.uncomplace.data.OneHandedHold
import app.uncomplace.data.OneHandedHolds
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSide
import app.uncomplace.data.OneHandedStepAside
import app.uncomplace.data.OneHandedStore
import app.uncomplace.ui.onehanded.OneHandedItem
import app.uncomplace.onehanded.OneHandedLiveState
import app.uncomplace.ui.onehanded.OneHandedOverlayHandle
import app.uncomplace.ui.onehanded.OneHandedOverlayRing
import app.uncomplace.ui.onehanded.OVERLAY_HANDLE_HIT_DP
import app.uncomplace.ui.onehanded.oneHandedRingColors
import app.uncomplace.ui.onehanded.pieColors
import app.uncomplace.ui.onehanded.resolve
import app.uncomplace.ui.theme.UncomplaceTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.roundToInt

/**
 * The one handed mode, drawn by the accessibility service instead of by the home screen.
 *
 * This is the whole difference from the home-screen layer: an accessibility overlay is the only
 * window the app may draw over another app with, so the handle can sit on the edge of whatever is
 * in front, the ring can open there, and the app underneath never sees it. The home screen keeps
 * its own layer for the times the service is off, and that layer is unchanged.
 *
 * Two windows, not one, and the reason is touch. A window takes every touch that lands inside it,
 * so a full-screen overlay would swallow the phone. The handle window is the size of the handle;
 * the ring window is the size of the ring. Between and around them, touches belong to the app in
 * front, which is what "pass through" means when you cannot ask the system to punch holes.
 *
 * What it does not do, because the window that takes the touch-down owns the finger: a tap on the
 * handle that does not open the ring is replayed as a tap by the service, so the app underneath
 * gets the press it was owed.
 */
class OneHandedOverlay(private val service: AccessibilityService) {

    private val owner = OverlayOwner()
    private val windowManager = service.getSystemService(WindowManager::class.java)
    private val handler = Handler(Looper.getMainLooper())
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val density = service.resources.displayMetrics.density

    private var store: OneHandedStore? = null
    private var setup: OneHandedSetup = OneHandedSetup.Default
    private var apps: List<InstalledApp> = emptyList()
    private var appsLoaded = false
    private var foreground: String? = null
    private var keyguard = false
    private var fullScreen = false

    private var handleView: ComposeView? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var ringView: ComposeView? = null
    private var ringParams: WindowManager.LayoutParams? = null
    private val live = OneHandedLiveState()

    /** Where the handle window is on screen, which is where the finger's coordinates start. */
    private var handleLeft = 0
    private var handleTop = 0

    /** Where the ring window is, so a finger's screen position becomes a slice. */
    private var ringLeft = 0
    private var ringTop = 0

    private val state = OverlayState()
    private var holdToken = 0

    /** Whether the service is drawing the ring right now, for the settings page and the tile. */
    val showing: Boolean get() = handleView != null

    fun attach() {
        store = OneHandedStore(service)
        owner.create()
        refresh()
    }

    fun detach() {
        closeRing()
        removeHandle()
        scope.cancel()
        owner.destroy()
        store = null
    }

    /** Called when the app in front, the keyguard or the screen's shape may have changed. */
    fun surroundings(foreground: String?, keyguard: Boolean, fullScreenVideo: Boolean) {
        this.foreground = foreground
        this.keyguard = keyguard
        this.fullScreen = fullScreenVideo
        refresh()
    }

    /** Re-reads the setup: the settings page calls this when anything in it changes. */
    fun reload() {
        val store = store ?: return
        setup = store.setup
        closeRing()
        refresh()
    }

    private fun aside(): OneHandedAside? = OneHandedAside.of(
        foreground = foreground,
        chosen = setup.stepAside,
        landscape = isLandscape(),
        keyguard = keyguard,
        fullScreenVideo = fullScreen,
    )

    private fun refresh() {
        val store = store ?: return
        setup = store.setup
        val reason = aside()
        if (!setup.enabled || !setup.overAnyApp || reason != null) {
            closeRing()
            removeHandle()
            return
        }
        showHandle()
    }

    // --- the handle ---------------------------------------------------------------------------

    private fun showHandle() {
        val lengthPx = (setup.handleLengthDp * density).roundToInt().coerceAtLeast(1)
        val hitPx = (OVERLAY_HANDLE_HIT_DP * density).roundToInt().coerceAtLeast(1)
        val params = WindowManager.LayoutParams(
            hitPx,
            lengthPx,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = (if (setup.side == OneHandedSide.RIGHT) Gravity.END else Gravity.START) or
                Gravity.TOP
            setTitle("uncomplace handle")
        }
        placeHandle(params)

        val existing = handleView
        if (existing != null) {
            handleParams = params
            runCatching { windowManager.updateViewLayout(existing, params) }
            existing.getLocationOnScreen(location)
            handleLeft = location[0]
            handleTop = location[1]
            return
        }

        val view = ComposeView(service).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                UncomplaceTheme {
                    OneHandedOverlayHandle(
                        setup = setup,
                        colors = pieColors(setup),
                        onOpen = { open() },
                        onDrag = { x, y -> drag(x, y) },
                        onRelease = { x, y, opened -> release(x, y, opened) },
                        onTap = { x, y -> tapThrough(x, y) },
                    )
                }
            }
        }
        val added = runCatching { windowManager.addView(view, params) }.isSuccess
        if (!added) return
        handleView = view
        handleParams = params
        view.post {
            view.getLocationOnScreen(location)
            handleLeft = location[0]
            handleTop = location[1]
        }
    }

    /**
     * Where the handle sits: along the edge, at the setup's position in the band between the bars,
     * and above the keyboard when one is up. Android tells an accessibility service where the
     * input method window is, which is the only way to know without watching the app.
     */
    private fun placeHandle(params: WindowManager.LayoutParams) {
        val bounds = screenBounds()
        val statusBar = statusBarInset()
        val navBar = navBarInset()
        val keyboard = keyboardTop()
        val lengthPx = params.height
        val top = statusBar + margin()
        val bottom = if (keyboard > 0) {
            (bounds.height() - keyboard).coerceAtLeast(top + lengthPx)
        } else {
            (bounds.height() - navBar).coerceAtLeast(top + lengthPx)
        }
        val band = (bottom - top - lengthPx).coerceAtLeast(0)
        params.y = top + (band * setup.handlePosition.coerceIn(0f, 1f)).roundToInt()
    }

    /**
     * The top of the keyboard, in screen pixels, or 0 when there is none.
     *
     * Read from the service's own window list rather than guessed: an input method is a window of
     * its own, and its top edge is where the handle has to stop.
     */
    private fun keyboardTop(): Int = runCatching {
        val display = screenBounds().height()
        val ime = service.windows
            .firstOrNull { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD }
            ?: return 0
        val imeRect = android.graphics.Rect()
        ime.getBoundsInScreen(imeRect)
        (display - imeRect.top).coerceIn(0, display)
    }.getOrDefault(0)

    /** The whole screen, however this phone lets an overlay ask for it. */
    private fun screenBounds(): Rect =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.bounds
        } else {
            Rect(
                0,
                0,
                service.resources.displayMetrics.widthPixels,
                service.resources.displayMetrics.heightPixels,
            )
        }

    private fun statusBarInset(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.windowInsets
                .getInsets(WindowInsets.Type.statusBars()).top
        } else {
            0
        }

    private fun navBarInset(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            windowManager.currentWindowMetrics.windowInsets
                .getInsets(WindowInsets.Type.navigationBars()).bottom
        } else {
            0
        }

    private fun removeHandle() {
        val view = handleView ?: return
        runCatching { windowManager.removeView(view) }
        handleView = null
        handleParams = null
    }

    // --- the ring -----------------------------------------------------------------------------

    /** Opens the ring beside the handle, the same way the home screen's layer places it. */
    private fun open() {
        val store = store ?: return
        setup = store.setup
        val metrics = screenBounds()
        val radiusPx = setup.sizeDp * density / 2f
        val holePx = setup.holeDp * density
        val margin = margin().toFloat()
        val centreX = if (setup.side == OneHandedSide.RIGHT) {
            metrics.width() - radiusPx - margin
        } else {
            radiusPx + margin
        }
        val handleHeight = handleParams?.height ?: 0
        val centreY = (handleTop + handleHeight / 2f)
            .coerceIn(radiusPx + margin, (metrics.height() - radiusPx - margin).coerceAtLeast(radiusPx + margin))

        val side = ((radiusPx + margin) * 2).roundToInt()
        val left = (centreX - radiusPx - margin).roundToInt().coerceIn(0, (metrics.width() - side).coerceAtLeast(0))
        val top = (centreY - radiusPx - margin).roundToInt().coerceIn(0, (metrics.height() - side).coerceAtLeast(0))

        ringLeft = left
        ringTop = top
        state.centreX = left + side / 2f
        state.centreY = top + side / 2f
        state.radiusPx = radiusPx
        state.holePx = holePx
        state.gapDeg = setup.gapDeg.toFloat()
        state.open = true
        state.selected = -1
        state.ringId = setup.primaryRingId

        loadAppsIfNeeded()

        val params = WindowManager.LayoutParams(
            side,
            side,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = left
            y = top
            setTitle("uncomplace ring")
        }

        val view = ringView
        if (view != null) {
            ringParams = params
            runCatching { windowManager.updateViewLayout(view, params) }
            return
        }
        val created = ComposeView(service).apply {
            setViewTreeLifecycleOwner(owner)
            setViewTreeSavedStateRegistryOwner(owner)
            setViewTreeViewModelStoreOwner(owner)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setContent {
                UncomplaceTheme {
                    OneHandedOverlayRing(
                        setup = setup,
                        items = state.items,
                        selected = state.selected,
                        progress = 1f,
                        colors = oneHandedRingColors(setup),
                        ringName = ringNameOf(setup),
                        live = live,
                        form = app.uncomplace.data.OneHandedForms.expressive,
                        onRelease = { at -> ringRelease(at) },
                    )
                }
            }
        }
        val added = runCatching { windowManager.addView(created, params) }.isSuccess
        if (!added) return
        ringView = created
        ringParams = params
    }

    /** A finger that opened the ring and then let go: the slice it was over is the one that runs. */
    private fun release(x: Float, y: Float, opened: Boolean) {
        if (!opened) {
            closeRing()
            return
        }
        val screenX = handleLeft + x
        val screenY = handleTop + y
        val index = sliceAt(screenX, screenY)
        val held = state.holdReady
        closeRing()
        if (index >= 0) run(index, held)
    }

    /** The ring's own gesture, once it is the one taking touches. */
    private fun ringRelease(at: Offset) {
        val screenX = ringLeft + at.x
        val screenY = ringTop + at.y
        val index = sliceAt(screenX, screenY)
        if (index < 0) {
            closeRing()
            return
        }
        val held = state.holdReady
        closeRing()
        run(index, held)
    }

    private fun drag(x: Float, y: Float) {
        val screenX = handleLeft + x
        val screenY = handleTop + y
        val index = sliceAt(screenX, screenY)
        if (index != state.selected) {
            state.selected = index
            state.holdReady = false
            holdToken++
            val token = holdToken
            handler.postDelayed({
                if (token == holdToken && state.open && state.selected == index && index >= 0) {
                    state.holdReady = true
                }
            }, HOLD_MS)
        }
        // A slider is written while the finger is on it, the same as on the home screen.
        val item = state.items.getOrNull(index)
        if (item is OneHandedItem.Slider) {
            val angle = angleOf(screenX, screenY)
            val (start, end) = OneHandedGeometry.sliceBoundsDeg(index, state.items.size, state.gapDeg)
            OneHandedRuntime.setSlider(
                service,
                item.slider,
                OneHandedGeometry.valueForAngle(angle, start, end - start),
            )
        }
    }

    private fun closeRing() {
        val view = ringView ?: run {
            state.open = false
            state.selected = -1
            return
        }
        runCatching { windowManager.removeView(view) }
        ringView = null
        ringParams = null
        state.open = false
        state.selected = -1
        state.holdReady = false
        holdToken++
    }

    /** The slice under a screen point, or -1 for the hole and the space outside the band. */
    private fun sliceAt(screenX: Float, screenY: Float): Int {
        val dx = screenX - state.centreX
        val dy = screenY - state.centreY
        val distance = OneHandedGeometry.distance(dx, dy)
        if (distance < state.holePx / 2f || distance > state.radiusPx * 1.15f) return -1
        if (state.items.isEmpty()) return -1
        return OneHandedGeometry.sliceIndex(angleOf(screenX, screenY), state.items.size, state.gapDeg)
    }

    private fun angleOf(screenX: Float, screenY: Float): Float =
        OneHandedGeometry.angleDeg(screenX - state.centreX, screenY - state.centreY)

    /** What a chosen slice does. The same calls the home screen's layer makes. */
    private fun run(index: Int, held: Boolean) {
        val item = state.items.getOrNull(index) ?: return
        val store = store ?: return
        val ring = setup.ring(state.ringId) ?: setup.ring(setup.primaryRingId) ?: setup.rings.first()
        val hold = OneHandedHolds.parse(ring.slices.getOrNull(index)?.hold.orEmpty())
        if (held && hold != null) {
            if (hold is OneHandedHold.Ring) {
                openRing(hold.ringId)
            } else {
                val component = (item as? OneHandedItem.App)?.app?.componentName?.flattenToString()
                OneHandedRuntime.runTarget(service, hold, component)
            }
            return
        }
        when (item) {
            is OneHandedItem.App -> {
                store.recordLaunch(item.app.componentName)
                launch(item.app.componentName)
            }

            is OneHandedItem.Action -> OneHandedRuntime.run(service, item.action)
            is OneHandedItem.Slider -> Unit
            is OneHandedItem.Ring -> openRing(item.ringId)
            is OneHandedItem.NowPlaying -> OneHandedLive.togglePlay()
            is OneHandedItem.Calendar ->
                OneHandedLive.openEvent(service, live.nextEvent?.eventId ?: 0L)
            is OneHandedItem.CurrentApp -> {
                val packageName = live.foreground?.packageName
                if (packageName != null) openRing(OneHandedLive.shortcutRingId(packageName))
            }
            is OneHandedItem.SongPosition -> Unit
            is OneHandedItem.Shortcut -> OneHandedLive.launchShortcut(service, item.shortcut.info)
            is OneHandedItem.OpenApp -> OneHandedLive.launchApp(service, item.packageName)
        }
    }

    /** A ring inside a ring: the same window, a different ring, still open. */
    private fun openRing(ringId: String) {
        state.ringId = ringId
        state.selected = -1
        state.holdReady = false
        val params = ringParams ?: return
        // The next gesture belongs to the ring, so it becomes touchable once the finger is gone.
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        ringView?.let { runCatching { windowManager.updateViewLayout(it, params) } }
    }

    private fun launch(component: ComponentName) {
        val intent = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setComponent(component)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
        runCatching { service.startActivity(intent) }
    }

    /**
     * A press the handle took and did not use. The service replays it as a tap at the same point,
     * so the app underneath gets the press it would have had if the handle were not there.
     */
    private fun tapThrough(x: Float, y: Float) {
        val screenX = handleLeft + x
        val screenY = handleTop + y
        val path = Path().apply { moveTo(screenX, screenY) }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 40))
            .build()
        runCatching { service.dispatchGesture(gesture, null, null) }
    }

    private fun loadAppsIfNeeded() {
        if (appsLoaded) return
        appsLoaded = true
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { LauncherRepository(service).loadApps() }.getOrDefault(emptyList())
            }
            apps = loaded
            state.items = itemsOf()
        }
    }

    private fun itemsOf(): List<OneHandedItem> {
        val store = store ?: return emptyList()
        val ring = setup.ring(state.ringId)
            ?: setup.ring(setup.primaryRingId)
            ?: setup.rings.firstOrNull()
            ?: return emptyList()
        return resolve(service, setup, ring, apps, store.recent)
    }

    private fun ringNameOf(setup: OneHandedSetup): String {
        val ring = setup.ring(state.ringId) ?: return ""
        return if (ring.nameRes != 0) service.getString(ring.nameRes) else ring.name
    }

    private fun isLandscape(): Boolean =
        service.resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE

    private fun margin(): Int = (12 * density).roundToInt()

    private val location = IntArray(2)

    /** What the two windows draw from: one state, so the ring cannot disagree with the handle. */
    internal class OverlayState {
        var open by mutableStateOf(false)
        var ringId by mutableStateOf("")
        var selected by mutableIntStateOf(-1)
        var holdReady by mutableStateOf(false)
        var centreX by mutableFloatStateOf(0f)
        var centreY by mutableFloatStateOf(0f)
        var radiusPx by mutableFloatStateOf(0f)
        var holePx by mutableFloatStateOf(0f)
        var gapDeg by mutableFloatStateOf(3f)
        var items by mutableStateOf<List<OneHandedItem>>(emptyList())
    }

    /** The lifecycle a Compose view needs when there is no activity under it. */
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

    private companion object {
        const val HOLD_MS = 500L
    }
}

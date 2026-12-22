package app.uncomplace.onehanded

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.app.KeyguardManager
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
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
import android.widget.Toast
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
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
import app.uncomplace.ui.onehanded.OneHandedModuleItems
import app.uncomplace.ui.onehanded.OneHandedLayouts
import app.uncomplace.ui.onehanded.OneHandedOverlayHandle
import app.uncomplace.ui.onehanded.OneHandedOverlayRing
import app.uncomplace.ui.onehanded.OVERLAY_HANDLE_HIT_DP
import app.uncomplace.ui.onehanded.oneHandedRingColors
import app.uncomplace.ui.onehanded.pieColors
import app.uncomplace.ui.onehanded.resolve
import app.uncomplace.ui.onehanded.or
import app.uncomplace.ui.onehanded.needsOf
import app.uncomplace.ui.onehanded.ringItems
import app.uncomplace.ui.theme.UncomplaceTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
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
    /** The file listener, held here because the file keeps only a weak reference to it. */
    private var watcher: SharedPreferences.OnSharedPreferenceChangeListener? = null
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
        running = true
        val store = OneHandedStore(service)
        this.store = store
        // The store this service makes is its own snapshot of the file, so the settings page
        // editing its store cannot reach it. Watching the file is what makes a change in the
        // editor land on the handle that is drawn over other apps.
        watcher = store.watch { reload() }
        owner.create()
        // The settings page writes the store; these windows read it. Observing it here is what
        // keeps a changed shape, size or side in step with what is drawn: without this the
        // overlay drew whatever the setup said when the service started and never again, which
        // is exactly "I changed the shape and the handle stayed a pill".
        scope.launch {
            snapshotFlow { store.setup }
                .distinctUntilChanged()
                .collect { reload() }
        }
        refresh()
    }

    fun detach() {
        running = false
        watcher?.let { listener -> store?.unwatch(listener) }
        watcher = null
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
                // Read from the store inside composition, so a change in settings recomposes
                // the handle instead of waiting for the next restart.
                val current = store?.setup ?: return@setContent
                UncomplaceTheme {
                    OneHandedOverlayHandle(
                        setup = current,
                        colors = pieColors(current),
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
     * The window list changed, which is how a keyboard opening or closing reaches us: re-place the
     * handle so it stops where the keyboard starts instead of waiting for the next restart.
     *
     * This is the whole reason the service asks for [android.accessibilityservice.AccessibilityService]
     * windows at all: [keyboardTop] reads the input method's own window, and without this call the
     * handle would keep the position it had when the keyboard was closed.
     */
    fun onWindowsChanged() {
        val params = handleParams ?: return
        val view = handleView ?: return
        placeHandle(params)
        runCatching { windowManager.updateViewLayout(view, params) }
        view.getLocationOnScreen(location)
        handleLeft = location[0]
        handleTop = location[1]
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
        state.ringId = setup.primaryRingId
        state.selected = -1
        state.outerSelected = -1
        state.items = itemsOf()
        loadAppsIfNeeded()
        state.outerItems = outerItemsOf()

        val metrics = screenBounds()
        val form = app.uncomplace.data.OneHandedForms.of(setup.ringTheme)
        val radiusPx = setup.sizeDp * density / 2f
        val holePx = setup.holeDp * density
        val margin = margin().toFloat()

        // The band's thickness when the ring fills the edge, in pixels: the bow's sagitta, so its
        // outer rim sits on the edge of the screen.
        val edgeBandPx = setup.sizeDp * OneHandedLayouts.EDGE_BAND_FRACTION * density
        val arc = if (setup.edgeFill) {
            OneHandedGeometry.edgeArc(
                widthPx = metrics.width().toFloat(),
                heightPx = metrics.height().toFloat(),
                topPx = statusBarInset().toFloat(),
                bottomPx = navBarInset().toFloat(),
                rightSide = setup.side == OneHandedSide.RIGHT,
                depthPx = edgeBandPx,
            )
        } else {
            null
        }

        val centreX = if (setup.side == OneHandedSide.RIGHT) {
            metrics.width() - radiusPx - margin
        } else {
            radiusPx + margin
        }
        val handleHeight = handleParams?.height ?: 0
        val centreY = (handleTop + handleHeight / 2f)
            .coerceIn(radiusPx + margin, (metrics.height() - radiusPx - margin).coerceAtLeast(radiusPx + margin))

        val layout = OneHandedLayouts.of(
            center = Offset(centreX, centreY),
            radiusPx = radiusPx,
            holePx = holePx,
            gapDeg = setup.gapDeg * form.gapScale,
            count = state.items.size,
            form = form,
            outerCount = state.outerItems.size,
            arc = arc,
            edgeBandPx = edgeBandPx,
        )
        state.layout = layout

        // The window is the box the two bands occupy and nothing more. Outside it the app in
        // front keeps its touches, which is the whole reason the ring is a window of its own.
        val reach = if (layout.outerCount > 0) layout.outerPathRadiusPx else layout.pathRadiusPx
        val half = (if (layout.outerCount > 0) layout.outerBandPx else layout.bandPx) / 2f
        val box = if (arc == null) {
            android.graphics.RectF(
                layout.centreX - reach - half,
                layout.centreY - reach - half,
                layout.centreX + reach + half,
                layout.centreY + reach + half,
            )
        } else {
            // A bow's box comes from its ends and its apex, which are the only places its edges
            // can be: sampling the slice centres between them costs nothing and cannot miss.
            val angles = (0..layout.count.coerceAtLeast(1)).map {
                layout.startDeg + layout.sweepDeg * it / layout.count.coerceAtLeast(1)
            } + (layout.startDeg + layout.sweepDeg / 2f)
            val xs = angles.map { layout.centreX + kotlin.math.sin(Math.toRadians(it.toDouble())).toFloat() * reach }
            val ys = angles.map { layout.centreY - kotlin.math.cos(Math.toRadians(it.toDouble())).toFloat() * reach }
            android.graphics.RectF(
                (xs.minOrNull() ?: 0f) - half,
                (ys.minOrNull() ?: 0f) - half,
                (xs.maxOrNull() ?: 0f) + half,
                (ys.maxOrNull() ?: 0f) + half,
            )
        }
        val left = (box.left - margin).roundToInt().coerceIn(0, metrics.width())
        val top = (box.top - margin).roundToInt().coerceIn(0, metrics.height())
        val right = (box.right + margin).roundToInt().coerceIn(left, metrics.width())
        val bottom = (box.bottom + margin).roundToInt().coerceIn(top, metrics.height())
        val side = (right - left).coerceAtLeast(1)
        val height = (bottom - top).coerceAtLeast(1)

        ringLeft = left
        ringTop = top
        state.open = true

        val params = WindowManager.LayoutParams(
            side,
            height,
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
                val current = store?.setup ?: return@setContent
                UncomplaceTheme {
                    OneHandedOverlayRing(
                        setup = current,
                        items = state.items,
                        outerItems = state.outerItems,
                        selected = state.selected,
                        outerSelected = state.outerSelected,
                        arc = arc?.copy(
                            centreX = arc.centreX - left,
                            centreY = arc.centreY - top,
                        ),
                        edgeBandPx = edgeBandPx,
                        progress = 1f,
                        colors = oneHandedRingColors(current),
                        ringName = ringNameOf(setup),
                        live = live,
                        form = form,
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
        val pick = pickAt(handleLeft + x, handleTop + y)
        val held = state.holdReady
        closeRing()
        runPick(pick, held)
    }

    /** The ring's own gesture, once it is the one taking touches. */
    private fun ringRelease(at: Offset) {
        val pick = pickAt(ringLeft + at.x, ringTop + at.y)
        val held = state.holdReady
        closeRing()
        runPick(pick, held)
    }

    /** A slice on either band runs, and a pick on neither closes the ring. */
    private fun runPick(pick: OneHandedGeometry.OneHandedPick, held: Boolean) {
        if (!pick.any) return
        if (pick.outer) runOuter(pick.index, held) else run(pick.index, held)
    }

    private fun drag(x: Float, y: Float) {
        val pick = pickAt(handleLeft + x, handleTop + y)
        val index = pick.index
        val outer = pick.outer && index >= 0
        if (index != state.selected || outer != (state.outerSelected >= 0)) {
            state.selected = if (outer) -1 else index
            state.outerSelected = if (outer) index else -1
            state.holdReady = false
            holdToken++
            val token = holdToken
            handler.postDelayed({
                if (token == holdToken && state.open &&
                    (state.selected == index || state.outerSelected == index)
                ) {
                    state.holdReady = true
                }
            }, HOLD_MS)
        }
        if (!pick.any) return
        // A slider is written while the finger is on it, the same as on the home screen.
        val list = if (pick.outer) state.outerItems else state.items
        val item = list.getOrNull(index)
        if (item is OneHandedItem.Slider) {
            val angle = angleOf(handleLeft + x, handleTop + y)
            val (start, end) = OneHandedGeometry.sliceBoundsDeg(
                index,
                list.size,
                state.layout.gapDeg,
                state.layout.startDeg,
                state.layout.sweepDeg,
            )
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

    /** What a screen point is over: a slice on either band, or nothing. */
    private fun pickAt(screenX: Float, screenY: Float): OneHandedGeometry.OneHandedPick =
        OneHandedGeometry.pick(
            state.layout,
            screenX,
            screenY,
            slackPx = 6f * density,
        )

    private fun angleOf(screenX: Float, screenY: Float): Float =
        OneHandedGeometry.angleDeg(screenX - state.layout.centreX, screenY - state.layout.centreY)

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
            // The three live slices are doors into their own module, where the buttons that
            // belong to them are.
            is OneHandedItem.NowPlaying,
            is OneHandedItem.Calendar,
            is OneHandedItem.CurrentApp ->
                OneHandedModuleItems.ringFor(item)?.let { openRing(it) }

            is OneHandedItem.SongPosition -> Unit
            is OneHandedItem.Event,
            is OneHandedItem.AppInfo,
            is OneHandedItem.AppNotifications ->
                say(OneHandedModuleItems.run(service, item, held))
            is OneHandedItem.Note -> Unit
            is OneHandedItem.Shortcut -> OneHandedLive.launchShortcut(service, item.shortcut.info)
            is OneHandedItem.OpenApp -> OneHandedLive.launchApp(service, item.packageName)
        }
    }

    /** A slice on the outer ring runs the same way one on the inner ring does. */
    private fun runOuter(index: Int, held: Boolean) {
        val item = state.outerItems.getOrNull(index) ?: return
        val ring = setup.ring(setup.outerRingId)
        val hold = OneHandedHolds.parse(ring?.slices?.getOrNull(index)?.hold.orEmpty())
        if (held && hold != null) {
            if (hold is OneHandedHold.Ring) {
                openRing(hold.ringId)
            } else {
                val component = (item as? OneHandedItem.App)?.app?.componentName?.flattenToString()
                say(OneHandedRuntime.runTarget(service, hold, component))
            }
            return
        }
        when (item) {
            is OneHandedItem.App -> {
                store?.recordLaunch(item.app.componentName)
                launch(item.app.componentName)
            }

            is OneHandedItem.Action -> say(OneHandedRuntime.run(service, item.action))
            is OneHandedItem.Ring -> openRing(item.ringId)
            else -> {
                val module = OneHandedModuleItems.ringFor(item)
                if (module != null) {
                    openRing(module)
                } else {
                    say(OneHandedModuleItems.run(service, item, held))
                }
            }
        }
    }

    /** A ring inside a ring: the same window, a different ring, still open. */
    private fun openRing(ringId: String) {
        state.ringId = ringId
        state.selected = -1
        state.outerSelected = -1
        state.holdReady = false
        state.items = itemsOf()
        state.outerItems = outerItemsOf()
        // A different ring holds a different number of slices, and a circle's first slice starts
        // half a slice before straight up, so the layout has to move with the count.
        state.layout = OneHandedLayouts.recount(
            state.layout,
            count = state.items.size,
            outerCount = state.outerItems.size,
        )
        refreshLive()
        val params = ringParams ?: return
        // The next gesture belongs to the ring, so it becomes touchable once the finger is gone.
        params.flags = params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        ringView?.let { runCatching { windowManager.updateViewLayout(it, params) } }
    }

    /** What a slice that needs a grant or cannot run says, in the one place the overlay can say it. */
    private fun say(result: OneHandedResult?) {
        when (result) {
            null, OneHandedResult.Done -> Unit
            is OneHandedResult.NeedsPermission -> {
                Toast.makeText(service, result.message, Toast.LENGTH_SHORT).show()
                result.intent?.let { intent -> runCatching { service.startActivity(intent) } }
            }

            is OneHandedResult.Unavailable ->
                Toast.makeText(service, result.message, Toast.LENGTH_SHORT).show()
        }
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
        // A module ring is resolved from the phone, not from the setup: what is playing and what
        // is next are not things a setup can hold.
        OneHandedModule.of(state.ringId)?.let { module ->
            return OneHandedModuleItems.of(service, module, live)
        }
        val ring = setup.ring(state.ringId)
            ?: setup.ring(setup.primaryRingId)
            ?: setup.rings.firstOrNull()
            ?: return emptyList()
        return resolve(service, setup, ring, apps, store.recent, live.recentPackages)
    }

    /** The outer ring's slices, if the setup named one. */
    private fun outerItemsOf(): List<OneHandedItem> {
        val store = store ?: return emptyList()
        if (setup.outerRingId.isBlank()) return emptyList()
        return ringItems(service, setup, setup.outerRingId, apps, store.recent, live)
    }

    /**
     * Read whatever this ring draws, after it is open. Every source is another app's binder, so
     * none of them is read before the ring is on screen.
     */
    private fun refreshLive() {
        val needs = needsOf(setup, state.ringId) or needsOf(setup, setup.outerRingId)
        if (!needs.any) return
        scope.launch {
            live.refresh(service, needs)
            state.items = itemsOf()
            state.outerItems = outerItemsOf()
        }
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
        var outerSelected by mutableIntStateOf(-1)
        var holdReady by mutableStateOf(false)
        var items by mutableStateOf<List<OneHandedItem>>(emptyList())
        var outerItems by mutableStateOf<List<OneHandedItem>>(emptyList())

        /** Where both bands are, which the drawing and the hit test both read. */
        var layout by mutableStateOf(
            OneHandedGeometry.OneHandedLayout(
                centreX = 0f,
                centreY = 0f,
                pathRadiusPx = 0f,
                bandPx = 0f,
                startDeg = 0f,
                sweepDeg = 360f,
                gapDeg = 3f,
                count = 0,
            ),
        )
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

    companion object {
        /**
         * Whether the service is drawing the handle right now.
         *
         * The home screen asks this before drawing its own layer: two handles over one screen is
         * a defect, and the overlay is the one that wins, because it is the one that can also
         * draw over other apps.
         */
        @Volatile
        var running: Boolean = false
            private set

        private const val HOLD_MS = 500L
    }
}

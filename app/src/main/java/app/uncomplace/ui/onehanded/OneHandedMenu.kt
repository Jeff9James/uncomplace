package app.uncomplace.ui.onehanded

import android.content.ComponentName
import android.content.Context
import android.content.res.Configuration
import android.graphics.Rect as AndroidRect
import android.widget.Toast
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedHold
import app.uncomplace.data.OneHandedHolds
import app.uncomplace.data.OneHandedRings
import app.uncomplace.onehanded.OneHandedAside
import app.uncomplace.data.OneHandedStepAside
import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedNeeds
import app.uncomplace.data.OneHandedRing
import app.uncomplace.data.OneHandedRingKind
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedShape
import app.uncomplace.data.OneHandedSide
import app.uncomplace.data.OneHandedSlider
import app.uncomplace.data.OneHandedSliceKind
import app.uncomplace.data.OneHandedCap
import app.uncomplace.data.OneHandedEdge
import app.uncomplace.data.OneHandedForms
import app.uncomplace.data.OneHandedHole
import app.uncomplace.data.OneHandedOutline
import app.uncomplace.data.OneHandedRingForm
import app.uncomplace.data.OneHandedTheme
import app.uncomplace.data.OneHandedTile
import app.uncomplace.onehanded.OneHandedCatalog
import app.uncomplace.onehanded.OneHandedGeometry
import app.uncomplace.onehanded.OneHandedHaptics
import app.uncomplace.onehanded.OneHandedSounds
import app.uncomplace.onehanded.OneHandedGroup
import app.uncomplace.onehanded.OneHandedEvent
import app.uncomplace.onehanded.OneHandedLive
import app.uncomplace.onehanded.OneHandedLiveState
import app.uncomplace.onehanded.OneHandedModule
import app.uncomplace.onehanded.OneHandedResult
import app.uncomplace.onehanded.OneHandedRuntime
import app.uncomplace.onehanded.drawAppGlyph
import app.uncomplace.onehanded.drawCalendarGlyph
import app.uncomplace.onehanded.drawClockGlyph
import app.uncomplace.onehanded.drawMusicGlyph
import app.uncomplace.onehanded.drawShortcutGlyph
import app.uncomplace.ui.systemBarsInsets
import app.uncomplace.ui.systemGestureInsets
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.Motion
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/** One slice, resolved to the thing the ring draws. */
sealed interface OneHandedItem {
    val label: String

    data class App(val app: InstalledApp) : OneHandedItem {
        override val label: String get() = app.label
    }

    data class Action(val action: OneHandedAction, override val label: String) : OneHandedItem

    data class Slider(val slider: OneHandedSlider, override val label: String) : OneHandedItem

    data class Ring(val ringId: String, override val label: String) : OneHandedItem

    /**
     * The track that is playing. Its arc fills with how far through the track it is and a drag
     * along that arc scrubs it, so the slice is the seek bar.
     */
    data class NowPlaying(override val label: String) : OneHandedItem

    /** The next thing in the calendar. */
    data class Calendar(override val label: String) : OneHandedItem

    /** The app in front. Choosing it opens a ring of that app's own shortcuts. */
    data class CurrentApp(override val label: String) : OneHandedItem

    /** Where the track has got to, as a value of its own. */
    data class SongPosition(override val label: String) : OneHandedItem

    /**
     * The app itself, when it publishes no shortcuts: the shortcut ring falls back to a ring of
     * one that opens the app, rather than opening empty and saying nothing.
     */
    data class OpenApp(val packageName: String, override val label: String) : OneHandedItem

    /** One of the foreground app's own shortcuts. */
    data class Shortcut(val shortcut: app.uncomplace.onehanded.OneHandedShortcut) : OneHandedItem {
        override val label: String get() = shortcut.label
    }

    /**
     * One thing in the calendar, from the calendar module: the next few days rather than only the
     * next thing. A tap opens it, and a hold joins the call when the event carries a link.
     */
    data class Event(val event: OneHandedEvent, override val label: String) : OneHandedItem

    /** The app in front's own info page. */
    data class AppInfo(val packageName: String, override val label: String) : OneHandedItem

    /** The app in front's notification settings. */
    data class AppNotifications(val packageName: String, override val label: String) : OneHandedItem

    /**
     * A module with nothing to show. It is a slice so the ring still opens and says why, rather
     * than opening empty and looking broken.
     */
    data class Note(override val label: String) : OneHandedItem
}

/**
 * The pie, on the home screen.
 *
 * A handle sits on the edge. Swipe inward and the ring opens beside it; slide onto a slice and
 * let go. The ring is centred beside the handle rather than under the finger so it does not jump
 * while the finger moves, and it opens fully on screen: Pie's ring can sit under the thumb
 * because it draws over every app, while this one is part of the home screen and has to fit in it.
 *
 * The opening gesture belongs to the handle, because Compose gives a pointer to the node hit at
 * touch-down: the ring can appear mid-gesture and still be driven by the finger that opened it.
 * Once the finger has lifted, the overlay takes the next gesture, which is what makes a ring
 * inside a ring usable.
 */
@Composable
fun OneHandedLayer(
    setup: OneHandedSetup,
    apps: List<InstalledApp>,
    recent: List<String>,
    onLaunch: (InstalledApp, AndroidRect) -> Unit,
    onRecordLaunch: (ComponentName) -> Unit,
    modifier: Modifier = Modifier,
    hintShown: Boolean = true,
    onHintSeen: () -> Unit = {},
    /**
     * The app in front, when the host knows it. The home screen is the app in front, so it passes
     * nothing; a host that draws the ring over other apps passes the real package and the
     * step-aside list starts doing its job.
     */
    foreground: String? = null,
    stepAside: List<String> = emptyList(),
) {
    if (!setup.enabled) return

    val context = LocalContext.current
    val density = LocalDensity.current
    val haptics = LocalHapticFeedback.current
    val reducedMotion = LocalReducedMotion.current
    val layoutDirection = LocalLayoutDirection.current
    // The reasons the ring keeps out of the way, decided once per composition from sources that
    // are readable here: the app in front (when the host knows it), the keyguard, and the phone's
    // own orientation. Full-screen video is the one Sensu reads and this cannot: a launcher sees
    // no other app's window state, so that answer stays with the overlay host and is passed as
    // false rather than guessed.
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    // Re-read whenever the screen comes back to the front: a keyguard answer taken once at
    // composition would outlive the lock and leave the ring dead, or open it on a locked phone.
    var keyguard by remember { mutableStateOf(context.isKeyguardLocked()) }
    androidx.lifecycle.compose.LifecycleEventEffect(androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
        keyguard = context.isKeyguardLocked()
    }
    val aside = OneHandedAside.of(
        foreground = foreground,
        chosen = stepAside,
        landscape = landscape,
        keyguard = keyguard,
        fullScreenVideo = false,
    )
    val bars = systemBarsInsets().asPaddingValues()
    val gestureEnd = systemGestureInsets().asPaddingValues()
        .calculateRightPadding(layoutDirection)

    var open by remember { mutableStateOf(false) }
    // Which ring is open, as a stack, so a ring inside a ring can come back to its parent.
    var ringStack by remember { mutableStateOf(OneHandedRings.open(setup.primaryRingId)) }
    val ringId = OneHandedRings.current(ringStack, setup.primaryRingId)
    var selected by remember { mutableIntStateOf(-1) }
    // The outer ring's own selection, so a finger on the second ring is never read as a finger on
    // the slice behind it.
    var outerSelected by remember { mutableIntStateOf(-1) }
    var holdReady by remember { mutableStateOf(false) }
    val progress = remember { Animatable(0f) }
    var center by remember { mutableStateOf(Offset.Zero) }

    // A module ring is not in the setup: it is resolved from the phone each time it opens, so the
    // same ring is the track playing now and the three buttons that belong to it.
    val module = OneHandedModule.of(ringId)
    val ring: OneHandedRing? = if (module != null) {
        null
    } else {
        setup.ring(ringId) ?: setup.ring(setup.primaryRingId) ?: setup.rings.firstOrNull()
    }
    val live = remember { OneHandedLiveState() }
    val items = remember(
        ringId,
        setup.rings,
        apps,
        recent,
        live.shortcuts,
        live.nowPlaying,
        live.events,
        live.foreground,
        live.recentPackages,
    ) {
        ringItems(context, setup, ringId, apps, recent, live)
    }
    // The second ring of buttons, if the setup named one. Its slices are resolved the same way,
    // so an outer ring can hold apps, actions, sliders, a module, anything a ring holds.
    val outerItems = remember(
        setup.outerRingId,
        setup.rings,
        apps,
        recent,
        live.shortcuts,
        live.nowPlaying,
        live.events,
        live.foreground,
        live.recentPackages,
    ) {
        if (setup.outerRingId.isBlank()) {
            emptyList()
        } else {
            ringItems(context, setup, setup.outerRingId, apps, recent, live)
        }
    }
    val needs = remember(ringId, setup.outerRingId, setup.rings) {
        needsOf(setup, ringId) or needsOf(setup, setup.outerRingId)
    }
    val liveItems by rememberUpdatedState(items)
    val liveOuterItems by rememberUpdatedState(outerItems)
    val liveRing by rememberUpdatedState(ring)
    val liveHold by rememberUpdatedState(holdReady)

    fun haptic(level: Int) {
        if (setup.haptic < level) return
        // The vibrator at the person's own strength, and the system's own feedback when the phone
        // will not give an amplitude: a tick that silently stops is worse than a coarser one.
        if (!OneHandedHaptics.tick(context, setup.hapticAmplitude, level)) {
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        }
        if (setup.sound) OneHandedSounds.play(setup.soundSet, level)
    }

    /**
     * Whether the gesture on the ring has written a seek. A drag along the now-playing arc scrubs,
     * and its release must not also count as a tap that pauses the track.
     */
    var seekWritten = false

    /** A slice that opens a module ring, which is a ring like any other once it is open. */
    fun descend(item: OneHandedItem) {
        val target = OneHandedModuleItems.ringFor(item) ?: return
        ringStack = OneHandedRings.descend(ringStack, target)
        selected = -1
        outerSelected = -1
        haptic(2)
    }

    /** One slice's own action, whichever band it was on. */
    fun runItem(item: OneHandedItem, held: Boolean, scrubbed: Boolean = false) {
        when (item) {
            is OneHandedItem.App -> {
                val halfTile = with(density) { TILE_DP.dp.toPx() / 2f }
                val bounds = AndroidRect(
                    (center.x - halfTile).roundToInt(),
                    (center.y - halfTile).roundToInt(),
                    (center.x + halfTile).roundToInt(),
                    (center.y + halfTile).roundToInt(),
                )
                onRecordLaunch(item.app.componentName)
                onLaunch(item.app, bounds)
            }

            is OneHandedItem.Action -> report(context, OneHandedRuntime.run(context, item.action))
            is OneHandedItem.Slider -> Unit
            is OneHandedItem.Ring -> {
                ringStack = OneHandedRings.descend(ringStack, item.ringId)
                selected = -1
                haptic(2)
            }

            // The three live slices are doors into their own module, which is where the buttons
            // that belong to them are. A drag along the now-playing arc is a scrub, not a tap.
            is OneHandedItem.NowPlaying -> if (!scrubbed) descend(item)

            is OneHandedItem.Calendar -> descend(item)

            is OneHandedItem.CurrentApp -> descend(item)

            is OneHandedItem.SongPosition -> Unit

            // A module's own slices: an event, the app's info page, its notification settings.
            is OneHandedItem.Event,
            is OneHandedItem.AppInfo,
            is OneHandedItem.AppNotifications ->
                OneHandedModuleItems.run(context, item, held)?.let { report(context, it) }

            is OneHandedItem.Note -> Unit

            is OneHandedItem.Shortcut -> OneHandedLive.launchShortcut(context, item.shortcut.info)

            is OneHandedItem.OpenApp -> OneHandedLive.launchApp(context, item.packageName)
        }
    }

    /** What a released slice does. A ring slice leaves the ring open on the ring it names. */
    fun run(index: Int, held: Boolean, scrubbed: Boolean = false) {
        val item = liveItems.getOrNull(index) ?: return
        val hold = OneHandedHolds.parse(liveRing?.slices?.getOrNull(index)?.hold.orEmpty())
        if (held && hold != null) {
            // A group's hold can open the ring it names instead of running anything; everything
            // else goes through the one place that knows how to run a target.
            if (hold is OneHandedHold.Ring) {
                ringStack = OneHandedRings.descend(ringStack, hold.ringId)
                selected = -1
                haptic(2)
            } else {
                val component = (item as? OneHandedItem.App)?.app?.componentName?.flattenToString()
                OneHandedRuntime.runTarget(context, hold, component)?.let { report(context, it) }
            }
            return
        }
        runItem(item, held, scrubbed)
    }

    /** A slice on the outer ring runs the same way one on the inner ring does. */
    fun runOuter(index: Int, held: Boolean) {
        val item = liveOuterItems.getOrNull(index) ?: return
        val ring = setup.ring(setup.outerRingId)
        val hold = OneHandedHolds.parse(ring?.slices?.getOrNull(index)?.hold.orEmpty())
        if (held && hold != null) {
            if (hold is OneHandedHold.Ring) {
                ringStack = OneHandedRings.descend(ringStack, hold.ringId)
            } else {
                val component = (item as? OneHandedItem.App)?.app?.componentName?.flattenToString()
                OneHandedRuntime.runTarget(context, hold, component)?.let { report(context, it) }
            }
            return
        }
        when (item) {
            is OneHandedItem.App -> {
                onRecordLaunch(item.app.componentName)
                val halfTile = with(density) { TILE_DP.dp.toPx() / 2f }
                onLaunch(
                    item.app,
                    AndroidRect(
                        (center.x - halfTile).roundToInt(),
                        (center.y - halfTile).roundToInt(),
                        (center.x + halfTile).roundToInt(),
                        (center.y + halfTile).roundToInt(),
                    ),
                )
            }

            is OneHandedItem.Action -> report(context, OneHandedRuntime.run(context, item.action))
            is OneHandedItem.Ring -> {
                ringStack = OneHandedRings.descend(ringStack, item.ringId)
                haptic(2)
            }

            else -> runItem(item, held)
        }
    }

    /** What a hold on the ring's own centre runs. A ring target descends; anything else runs. */
    fun runRingHold() {
        val hold = OneHandedHolds.parse(liveRing?.hold.orEmpty()) ?: return
        haptic(3)
        if (hold is OneHandedHold.Ring) {
            ringStack = OneHandedRings.descend(ringStack, hold.ringId)
            selected = -1
        } else {
            OneHandedRuntime.runTarget(context, hold, null)?.let { report(context, it) }
            open = false
        }
    }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val widthPx = constraints.maxWidth.toFloat()
        val heightPx = constraints.maxHeight.toFloat()
        val radiusPx = with(density) { setup.sizeDp.dp.toPx() / 2f }
        val holePx = with(density) { setup.holeDp.dp.toPx() }
        val handleLengthPx = with(density) { setup.handleLengthDp.dp.toPx() }
        val hitWidthPx = with(density) { HANDLE_HIT_DP.dp.toPx() }
        val marginPx = with(density) { 12.dp.toPx() }
        val topPx = with(density) { bars.calculateTopPadding().toPx() } + marginPx
        val bottomPx = with(density) { bars.calculateBottomPadding().toPx() } + marginPx
        // The handle belongs to the edge, not floating inward over the content: its outer edge
        // sits against the screen, far enough in to stay out of the system's back-gesture strip
        // and no further.
        val edgePx = with(density) { gestureEnd.toPx() }.coerceAtLeast(with(density) { 2.dp.toPx() })

        val bandPx = (heightPx - topPx - bottomPx - handleLengthPx).coerceAtLeast(0f)
        val handleTop = topPx + bandPx * setup.handlePosition.coerceIn(0f, 1f)
        val handleX = if (setup.side == OneHandedSide.LEFT) {
            edgePx
        } else {
            widthPx - edgePx - hitWidthPx
        }

        val desired = if (setup.side == OneHandedSide.LEFT) {
            Offset(handleX + hitWidthPx + marginPx + radiusPx, handleTop + handleLengthPx / 2f)
        } else {
            Offset(handleX - marginPx - radiusPx, handleTop + handleLengthPx / 2f)
        }
        center = Offset(
            x = desired.x.coerceIn(radiusPx + marginPx, (widthPx - radiusPx - marginPx)
                .coerceAtLeast(radiusPx + marginPx)),
            y = desired.y.coerceIn(
                topPx + radiusPx,
                (heightPx - bottomPx - radiusPx).coerceAtLeast(topPx + radiusPx),
            ),
        )

        // Hold on a slice and its second action is the one that runs.
        LaunchedEffect(selected, ringId, open) {
            holdReady = false
            if (open && selected >= 0) {
                delay(HOLD_MS)
                holdReady = true
                haptic(3)
            }
        }

        LaunchedEffect(open, ringId) {
            if (!open) {
                progress.snapTo(0f)
            } else if (setup.speedMs == 0 || reducedMotion) {
                progress.snapTo(1f)
            } else {
                progress.animateTo(1f, tween(setup.speedMs, easing = Motion.EaseOut))
            }
        }

        // The live slices are read after the ring is open, never before it: every one of them is
        // another app's binder, and none of them is worth a millisecond of the ring's own opening.
        var refreshToken by remember { mutableIntStateOf(0) }
        val calendarPermission = rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted ->
            if (granted) refreshToken++
        }
        LaunchedEffect(open, refreshToken, needs) {
            if (!open || !needs.any) return@LaunchedEffect
            live.refresh(context, needs)
            if (needs.calendar && !OneHandedLive.canReadCalendar(context)) {
                // Asked the moment the ring first needs it, never at start-up.
                calendarPermission.launch(OneHandedLive.CALENDAR_PERMISSION)
            }
        }
        LaunchedEffect(open, ringId) {
            val packageName = OneHandedLive.packageOfShortcutRing(ringId)
                ?: return@LaunchedEffect
            live.refreshShortcuts(context, packageName)
        }
        LaunchedEffect(open, needs.followsTheSession) {
            if (!open || !needs.followsTheSession) return@LaunchedEffect
            while (open) {
                live.tick(context)
                delay(1000)
            }
        }

        val colors = oneHandedRingColors(setup)
        val form = OneHandedForms.of(setup.ringTheme)

        // Where the ring is, in pixels, once. The drawing and the hit test both read this, so a
        // finger and a picture cannot disagree about which slice is where.
        val edgeBandPx = with(density) { (setup.sizeDp * OneHandedLayouts.EDGE_BAND_FRACTION).dp.toPx() }
        val arc = if (setup.edgeFill) {
            OneHandedGeometry.edgeArc(
                widthPx = widthPx,
                heightPx = heightPx,
                topPx = topPx,
                bottomPx = bottomPx,
                rightSide = setup.side == OneHandedSide.RIGHT,
                depthPx = edgeBandPx,
            )
        } else {
            null
        }
        val ringLayout = OneHandedLayouts.of(
            center = center,
            radiusPx = radiusPx,
            holePx = holePx,
            gapDeg = setup.gapDeg * form.gapScale,
            count = liveItems.size,
            form = form,
            outerCount = liveOuterItems.size,
            arc = arc,
            edgeBandPx = edgeBandPx,
        )
        val slackPx = with(density) { 6.dp.toPx() }

        /** What a point is over: an outer-band slice, an inner-band slice, or nothing. */
        fun pickAt(position: Offset): OneHandedGeometry.OneHandedPick {
            // The ring is a drag target: the whole slice answers, at any distance from the band's
            // centre line, so a thumb sliding out from the middle never crosses a dead ring. The
            // edge arc keeps the strict band test, because there the band really is a line.
            val pick = if (arc != null) {
                OneHandedGeometry.pick(ringLayout, position.x, position.y, slackPx)
            } else {
                OneHandedGeometry.pickSlide(ringLayout, position.x, position.y)
            }
            if (pick.any) {
                val list = if (pick.outer) liveOuterItems else liveItems
                val angle = OneHandedGeometry.angleDeg(
                    position.x - ringLayout.centreX,
                    position.y - ringLayout.centreY,
                )
                val (start, end) = OneHandedGeometry.sliceBoundsDeg(
                    pick.index,
                    list.size,
                    ringLayout.gapDeg,
                    ringLayout.startDeg,
                    ringLayout.sweepDeg,
                )
                when (val item = list.getOrNull(pick.index)) {
                    is OneHandedItem.Slider -> OneHandedRuntime.setSlider(
                        context,
                        item.slider,
                        OneHandedGeometry.valueForAngle(angle, start, end - start),
                    )

                    is OneHandedItem.NowPlaying ->
                        if (OneHandedLive.seekTo(OneHandedGeometry.valueForAngle(angle, start, end - start))) {
                            seekWritten = true
                        }

                    else -> Unit
                }
            }
            return pick
        }

        /** Whether a point is in the ring's hole, which is the centre and the way back. */
        fun inHole(position: Offset): Boolean {
            if (arc != null) return false
            return OneHandedGeometry.inHole(
                centreX = ringLayout.centreX,
                centreY = ringLayout.centreY,
                holePx = ringLayout.holePx,
                x = position.x,
                y = position.y,
            )
        }

        /** Keep the two bands' selections exclusive: a pick is on one of them or neither. */
        fun select(pick: OneHandedGeometry.OneHandedPick) {
            selected = if (pick.outer) -1 else pick.index
            outerSelected = if (pick.outer) pick.index else -1
        }

        if (open) {
            OneHandedRing(
                center = center,
                radiusPx = radiusPx,
                holePx = holePx,
                gapDeg = setup.gapDeg.toFloat(),
                items = items,
                selected = selected,
                progress = progress.value,
                colors = colors,
                ringName = if (module != null) {
                    context.getString(module.labelRes)
                } else {
                    ring?.let { ringName(context, it) }.orEmpty()
                },
                live = live,
                form = form,
                outerItems = outerItems,
                outerSelected = outerSelected,
                arc = arc,
                edgeBandPx = edgeBandPx,
                modifier = Modifier
                    .fillMaxSize()
                    .testTag(ONE_HANDED_RING_TAG)
                    .pointerInput(ringId, items.size, outerItems.size) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            down.consume()
                            seekWritten = false
                            val downAt = System.currentTimeMillis()
                            var at = down.position
                            // The ring is a drag target, so nothing locks under a thumb that lands
                            // and lifts: a slice only becomes the choice once the thumb has
                            // travelled past the slop. Eight dp is above the platform's own touch
                            // slop, so a resting thumb never fires a slice, and it is short enough
                            // that a deliberate slide locks within a few millimetres.
                            val lockPx = with(density) { SLIDE_LOCK_DP.dp.toPx() }
                            var locked = false
                            var last = OneHandedGeometry.OneHandedPick(outer = false, index = -1)
                            select(last)
                            var released = false
                            while (!released) {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                at = change.position
                                val travelled = OneHandedGeometry.distance(
                                    at.x - down.position.x,
                                    at.y - down.position.y,
                                )
                                val pick = pickAt(at)
                                if (!locked && travelled >= lockPx) {
                                    locked = true
                                    haptic(1)
                                }
                                // Until the thumb has moved, the ring shows no choice at all.
                                val choice = if (locked) pick else OneHandedGeometry.OneHandedPick(false, -1)
                                if (choice != last) {
                                    last = choice
                                    select(choice)
                                    haptic(2)
                                }
                                change.consume()
                                if (!change.pressed) released = true
                            }
                            val outerChoice = outerSelected
                            val choice = selected
                            val hole = choice < 0 && outerChoice < 0 && inHole(at)
                            val heldLongEnough = System.currentTimeMillis() - downAt >= HOLD_MS
                            when {
                                // The outer ring is a row of buttons around the ring: one runs,
                                // and the ring closes behind it.
                                outerChoice >= 0 -> {
                                    runOuter(outerChoice, liveHold)
                                    open = false
                                }

                                choice >= 0 -> {
                                    run(choice, liveHold, seekWritten)
                                    open = liveItems.getOrNull(choice).let { chosen ->
                                        chosen is OneHandedItem.Ring ||
                                            (chosen != null &&
                                                OneHandedModuleItems.ringFor(chosen) != null)
                                    }
                                }
                                // The centre is the way back: one tap goes up a level, and the
                                // ring stays open. Only the ring the handle opened closes.
                                hole && heldLongEnough && liveRing?.hold?.isNotBlank() == true ->
                                    runRingHold()

                                hole && OneHandedRings.canGoBack(ringStack) -> {
                                    ringStack = OneHandedRings.back(ringStack)
                                    selected = -1
                                    outerSelected = -1
                                    haptic(2)
                                }

                                // The centre names the ring, and on the ring the handle opened
                                // there is no level above it to go back to, so this tap used to
                                // close the ring and do nothing else. The label reads as a target
                                // and it is one now: the centre opens recents, which is what the
                                // reference ring's centre does. With the accessibility grant
                                // missing the report says so and opens the page that grants it,
                                // instead of a tap that looks broken.
                                hole -> {
                                    report(context, OneHandedRuntime.run(context, OneHandedAction.RECENTS))
                                    open = false
                                }

                                else -> open = false
                            }
                        }
                    },
            )
        }

        // The first time the home screen is shown with the pie on, say what the handle is for.
        // A handle nobody knows to drag is a feature that does not exist; it appears once, and
        // the next drag teaches itself.
        if (!hintShown) {
            LaunchedEffect(Unit) {
                delay(HINT_MS)
                onHintSeen()
            }
            Box(
                modifier = Modifier
                    .offset {
                        val shift = with(density) { 180.dp.toPx() }
                        val left = if (setup.side == OneHandedSide.RIGHT) handleX - shift else handleX
                        IntOffset(
                            left.coerceAtLeast(0f).roundToInt(),
                            (handleTop + handleLengthPx / 2f).roundToInt(),
                        )
                    }
                    .clip(MaterialTheme.shapes.small)
                    .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.92f))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.pie_hint),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }

        OneHandedHandle(
            setup = setup,
            widthPx = hitWidthPx,
            heightPx = handleLengthPx,
            x = handleX,
            y = handleTop,
            colors = colors,
            // Applied inside the handle, after the offset and the size, so the gesture's area is
            // the box that is drawn. Outside them it is a pointer node on a box that has not been
            // sized yet, and the touch is not routed to the mark at all.
            gesture = Modifier.pointerInput(
                setup.side,
                radiusPx,
                holePx,
                foreground,
                stepAside,
                aside,
            ) {
                // Steps aside where it should: in the apps it was told to, on the lock screen, and
                // on a phone held sideways. The handle still draws; the gesture does nothing.
                if (aside != null) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val origin = Offset(handleX, handleTop)
                    var dragging = false
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Main)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!dragging) {
                            val inward = if (setup.side == OneHandedSide.RIGHT) {
                                down.position.x - change.position.x
                            } else {
                                change.position.x - down.position.x
                            }
                            if (inward > with(density) { OneHandedSetup.OPEN_DISTANCE_DP.dp.toPx() }) {
                                dragging = true
                                ringStack = OneHandedRings.open(setup.primaryRingId)
                                selected = -1
                                open = true
                                haptic(1)
                            }
                        }
                        if (dragging) {
                            change.consume()
                            val pick = pickAt(origin + change.position)
                            if (pick.index != selected || pick.outer != (outerSelected >= 0)) {
                                select(pick)
                                haptic(2)
                            }
                            if (!change.pressed) {
                                // The ring latches open when the drag passes the threshold. It
                                // used to close the moment the finger came up, which made it
                                // unusable: a ring you have to hold open is a ring you cannot
                                // read. A slice is tapped from the open ring instead.
                                break
                            }
                        } else if (!change.pressed) {
                            // A tap on the handle opens the ring: there is no app underneath on
                            // the home screen to pass it through to. Recorded in docs/ONE-HANDED.md.
                            ringStack = OneHandedRings.open(setup.primaryRingId)
                            selected = -1
                            open = true
                            haptic(1)
                            break
                        }
                    }
                }
            },
        )
    }
}

/** Every slice of a ring, resolved: an app's own name and icon, or an action's own label. */
internal fun resolve(
    context: Context,
    setup: OneHandedSetup,
    ring: OneHandedRing,
    apps: List<InstalledApp>,
    recent: List<String>,
    usageRecent: List<String> = emptyList(),
): List<OneHandedItem> {
    if (ring.kind == OneHandedRingKind.RECENT) {
        // The whole phone's list when usage access is granted, and the launcher's own record when
        // it is not: the ring is never empty because a grant is missing.
        val order = if (usageRecent.isNotEmpty()) usageRecent else recent
        return order.mapNotNull { flattened ->
            apps.firstOrNull { it.componentName.flattenToString() == flattened }
                ?: apps.firstOrNull { it.componentName.packageName == flattened }
        }.distinctBy { it.componentName }.take(OneHandedSetup.MAX_SLICES).map { OneHandedItem.App(it) }
    }
    return ring.slices.mapNotNull { slice ->
        when (slice.kind) {
            OneHandedSliceKind.APP -> {
                val app = apps.firstOrNull {
                    it.componentName.flattenToString() == slice.value ||
                        it.componentName.packageName == slice.value
                }
                app?.let {
                    OneHandedItem.App(
                        if (slice.label.isBlank()) it else it.copy(label = slice.label),
                    )
                }
            }

            OneHandedSliceKind.ACTION -> OneHandedAction.of(slice.value)?.let {
                OneHandedItem.Action(
                    it,
                    slice.label.ifBlank { context.getString(it.labelRes) },
                )
            }

            OneHandedSliceKind.SLIDER -> OneHandedSlider.of(slice.value)?.let {
                OneHandedItem.Slider(it, slice.label.ifBlank { context.getString(it.labelRes) })
            }

            OneHandedSliceKind.RING -> setup.ring(slice.value)?.let {
                OneHandedItem.Ring(it.id, slice.label.ifBlank { ringName(context, it) })
            }

            OneHandedSliceKind.NOW_PLAYING -> OneHandedItem.NowPlaying(
                slice.label.ifBlank { context.getString(R.string.one_handed_now_playing) },
            )

            OneHandedSliceKind.CALENDAR -> OneHandedItem.Calendar(
                slice.label.ifBlank { context.getString(R.string.one_handed_calendar) },
            )

            OneHandedSliceKind.CURRENT_APP -> OneHandedItem.CurrentApp(
                slice.label.ifBlank { context.getString(R.string.one_handed_current_app) },
            )

            OneHandedSliceKind.SONG_POSITION -> OneHandedItem.SongPosition(
                slice.label.ifBlank { context.getString(R.string.one_handed_position) },
            )
        }
    }
}

private fun ringName(context: Context, ring: OneHandedRing): String =
    if (ring.nameRes != 0) context.getString(ring.nameRes) else ring.name

/** A permission the slice needs is one tap away: say what it is, then open the page that grants it. */
private fun report(context: Context, result: OneHandedResult) {
    when (result) {
        OneHandedResult.Done -> Unit
        is OneHandedResult.NeedsPermission -> {
            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
            result.intent?.let { intent ->
                runCatching { context.startActivity(intent) }
            }
        }

        is OneHandedResult.Unavailable -> {
            Toast.makeText(context, result.message, Toast.LENGTH_SHORT).show()
        }
    }
}

internal data class OneHandedColors(
    val slice: Color,
    val selected: Color,
    val tile: Color,
    val selectedTile: Color,
    val hole: Color,
    val ink: Color,
    val selectedInk: Color,
    val handle: Color,
    /** The theme's accent, which is what the handle is drawn in so it reads on any wallpaper. */
    val accent: Color,
)

@Composable
internal fun pieColors(setup: OneHandedSetup): OneHandedColors {
    val scheme = MaterialTheme.colorScheme
    return when (setup.theme) {
        OneHandedTheme.AMOLED -> OneHandedColors(
            slice = Color.Black.copy(alpha = 0.92f),
            selected = Color.White.copy(alpha = 0.28f),
            tile = Color.White.copy(alpha = 0.08f),
            selectedTile = Color.White.copy(alpha = 0.9f),
            hole = Color.Black,
            ink = Color.White,
            selectedInk = Color.Black,
            handle = Color.White,
            accent = Color.White,
        )

        // The wallpaper's own colours, and the tonal palette when the phone cannot say: a ring
        // drawn in nothing at all is worse than one drawn in the theme.
        OneHandedTheme.WALLPAPER -> wallpaperColors(LocalContext.current)
            ?: pieColors(setup.copy(theme = OneHandedTheme.TONAL))

        OneHandedTheme.CUSTOM -> {
            val base = Color(setup.color ?: scheme.primary.value.toInt())
            val dark = base.luminance() < 0.4f
            OneHandedColors(
                slice = base.copy(alpha = 0.9f),
                selected = if (dark) Color.White.copy(alpha = 0.3f) else Color.Black.copy(alpha = 0.25f),
                tile = if (dark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.1f),
                selectedTile = if (dark) Color.White else Color.Black,
                hole = base,
                ink = if (dark) Color.White else Color.Black,
                selectedInk = if (dark) Color.Black else Color.White,
                handle = base,
                accent = base,
            )
        }

        OneHandedTheme.TONAL -> OneHandedColors(
            slice = scheme.surfaceContainerHigh.copy(alpha = 0.94f),
            selected = scheme.primary.copy(alpha = 0.9f),
            tile = scheme.surfaceContainerLowest.copy(alpha = 0.9f),
            selectedTile = scheme.primary,
            hole = scheme.surfaceContainerLow.copy(alpha = 0.96f),
            ink = scheme.onSurface,
            selectedInk = scheme.onPrimary,
            handle = scheme.onSurface,
            accent = scheme.primary,
        )
    }
}

/** The handle: a small mark on the edge, in one of eight shapes. */
@Composable
private fun OneHandedHandle(
    setup: OneHandedSetup,
    widthPx: Float,
    heightPx: Float,
    x: Float,
    y: Float,
    colors: OneHandedColors,
    modifier: Modifier = Modifier,
    gesture: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val handleDescription = stringResource(R.string.pie_handle)
    Box(
        modifier = modifier
            .offset { IntOffset(x.roundToInt(), y.roundToInt()) }
            .size(with(density) { widthPx.toDp() }, with(density) { heightPx.toDp() })
            // The handle sits close to the edge, inside the strip the system keeps for its own
            // back gesture, and a horizontal drag that starts there belongs to the system before
            // the app ever sees it. This claims the handle's own box back, and it follows the box
            // through every placement and rotation because it is the node's bounds, not a rect
            // copied somewhere and left to go stale. A tap is delivered either way.
            .systemGestureExclusion()
            // After the size, so the touch area is the box that is drawn and not the parent's.
            .then(gesture)
            // A name in the tree, so the handle can be found and touched by something other than
            // a hand-derived coordinate, and so TalkBack says what the edge control is.
            .testTag(ONE_HANDED_HANDLE_TAG)
            .semantics { contentDescription = handleDescription },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // A translucent white capsule on a photograph is invisible, which is the whole reason
            // the ring never opened for him. The handle is the theme's accent with a rim in the
            // theme's ink, so it reads on a light wallpaper and on a dark one, and the opacity
            // setting can only make it quieter down to a floor that still reads.
            val alpha = setup.handleOpacity.coerceAtLeast(HANDLE_MIN_OPACITY)
            drawHandle(setup.shape, colors.handle.copy(alpha = alpha * 0.45f), thicknessDp = HANDLE_RIM_DP, outerRight = setup.side == OneHandedSide.RIGHT)
            drawHandle(setup.shape, colors.accent.copy(alpha = alpha), thicknessDp = HANDLE_MARK_DP, outerRight = setup.side == OneHandedSide.RIGHT)
        }
    }
}

internal fun DrawScope.drawHandle(
    shape: OneHandedShape,
    color: Color,
    thicknessDp: Float = 6f,
    outerRight: Boolean = true,
    boxWidth: Float = size.width,
    boxHeight: Float = size.height,
) {
    val w = boxWidth
    val h = boxHeight
    val thickness = thicknessDp.dp.toPx()
    val left = if (outerRight) w - thickness else 0f
    when (shape) {
        OneHandedShape.SEMICIRCLE -> {
            // A half disc against the edge: the flat side on the screen edge, the curve into the
            // screen, so the curve is the part a thumb lands on. The rim sets the outer size, as
            // wide as the strip it is given, and a thinner strip draws a smaller disc inside it,
            // which is what leaves the rim visible as an edge rather than a shadow of the accent.
            val cap = minOf(h * 0.5f, w * 0.98f)
            val radius = cap * (thickness / HANDLE_RIM_DP.dp.toPx()).coerceAtMost(1f)
            val cx = if (outerRight) w else 0f
            val cy = h / 2f
            val path = Path().apply {
                moveTo(cx, cy - radius)
                arcTo(
                    Rect(cx - radius, cy - radius, cx + radius, cy + radius),
                    -90f,
                    if (outerRight) -180f else 180f,
                    false,
                )
                close()
            }
            drawPath(path, color = color)
        }

        OneHandedShape.CAPSULE -> drawRoundRect(
            color = color,
            topLeft = Offset(left, 0f),
            size = Size(thickness, h),
            cornerRadius = CornerRadius(thickness / 2f),
        )

        OneHandedShape.LINE -> drawLine(
            color = color,
            start = Offset(left + thickness / 2f, h * 0.1f),
            end = Offset(left + thickness / 2f, h * 0.9f),
            strokeWidth = 2.dp.toPx(),
            cap = StrokeCap.Round,
        )

        OneHandedShape.DOT -> drawCircle(
            color = color,
            radius = 4.dp.toPx(),
            center = Offset(left + thickness / 2f, h / 2f),
        )

        OneHandedShape.NOTCH -> {
            val segment = h * 0.34f
            listOf(0f, h - segment).forEach { top ->
                drawRoundRect(
                    color = color,
                    topLeft = Offset(left, top),
                    size = Size(thickness, segment),
                    cornerRadius = CornerRadius(thickness / 2f),
                )
            }
        }

        OneHandedShape.TAB -> drawRoundRect(
            color = color,
            topLeft = Offset(left - thickness / 2f, h * 0.18f),
            size = Size(thickness * 2f, h * 0.64f),
            cornerRadius = CornerRadius(3.dp.toPx()),
        )

        OneHandedShape.CHEVRON -> {
            val step = 5.dp.toPx()
            val cx = left + thickness / 2f
            val path = Path().apply {
                moveTo(cx + step, h * 0.42f)
                lineTo(cx - step, h * 0.5f)
                lineTo(cx + step, h * 0.58f)
            }
            drawPath(path, color = color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
        }

        OneHandedShape.WEDGE -> {
            val path = Path().apply {
                moveTo(left, h * 0.16f)
                lineTo(left + thickness * 1.6f, h * 0.5f)
                lineTo(left, h * 0.84f)
                close()
            }
            drawPath(path, color = color)
        }

        OneHandedShape.PILL -> {
            val pillWidth = thickness * 1.6f
            drawRoundRect(
                color = color,
                topLeft = Offset(left - pillWidth / 2f, 0f),
                size = Size(pillWidth, h),
                cornerRadius = CornerRadius(pillWidth / 2f),
            )
        }
    }
}

/**
 * The ring: one arc per slice on a canvas, and a tile per slice as a composable, because an arc
 * is a shape and a slice of a ring is not a box.
 *
 * Two layouts share this drawing. A circle is the ring as it has always been drawn: slice 0
 * straight up, the band between the middle and the outer edge, the hole carrying the label. Filled
 * to the edge, the same slices are spread along a bow whose chord is the screen's edge, which is
 * how a ring can hold a dozen slices and still have each one under a thumb. [arc] is that bow, and
 * it is null for the circle.
 *
 * [outerItems] is the second ring of buttons around the first, Sensu's outer ring. It is drawn on
 * its own band outside the inner one, with its own selection, so a tap on it can never be read as
 * a tap on a slice behind it.
 */
@Composable
internal fun OneHandedRing(
    center: Offset,
    radiusPx: Float,
    holePx: Float,
    gapDeg: Float,
    items: List<OneHandedItem>,
    selected: Int,
    progress: Float,
    colors: OneHandedColors,
    ringName: String,
    live: OneHandedLiveState = remember { OneHandedLiveState() },
    form: OneHandedRingForm = OneHandedForms.expressive,
    modifier: Modifier = Modifier,
    outerItems: List<OneHandedItem> = emptyList(),
    outerSelected: Int = -1,
    arc: OneHandedGeometry.OneHandedArc? = null,
    edgeBandPx: Float = 0f,
) {
    // The theme's form, resolved once per composition: how much of the setup's gap survives, how
    // thick the band is, and how its ends are cut. Nothing here is per-frame work.
    val gap = (gapDeg * form.gapScale).coerceIn(0f, 24f)
    val layout = OneHandedLayouts.of(
        center = center,
        radiusPx = radiusPx,
        holePx = holePx,
        gapDeg = gap,
        count = items.size,
        form = form,
        outerCount = outerItems.size,
        arc = arc,
        edgeBandPx = edgeBandPx,
    )
    val ringCentre = Offset(layout.centreX, layout.centreY)

    // The circle grows out of its middle as it always has: the outer edge moves, the hole does
    // not. The arc keeps its radius and thickens instead, because moving its radius would slide
    // the whole bow across the screen while it opened.
    val smallestMiddle = holePx * 0.25f
    val middle = if (arc == null) {
        (holePx * form.holeScale).coerceIn(smallestMiddle, maxOf(smallestMiddle, radiusPx * 0.9f))
    } else {
        0f
    }
    val radius = if (arc == null) radiusPx * progress else layout.pathRadiusPx
    val band = if (arc == null) {
        (radius - middle).coerceAtLeast(1f)
    } else {
        (layout.bandPx * progress).coerceAtLeast(1f)
    }
    val pathRadius = if (arc == null) middle + band / 2f else layout.pathRadiusPx
    val outerBand = if (arc == null) (layout.outerBandPx * progress) else layout.outerBandPx * progress
    val cap = if (form.cap == OneHandedCap.ROUND) StrokeCap.Round else StrokeCap.Butt
    val outlinePx = with(LocalDensity.current) { form.outlineWidthDp.dp.toPx() }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            if (items.isEmpty()) return@Canvas
            if (arc == null && radius <= holePx) return@Canvas
            items.indices.forEach { index ->
                val (start, end) = OneHandedGeometry.sliceBoundsDeg(
                    index,
                    items.size,
                    gap,
                    layout.startDeg,
                    layout.sweepDeg,
                )
                drawArc(
                    color = if (index == selected) colors.selected else colors.slice,
                    startAngle = start - 90f,
                    sweepAngle = end - start,
                    useCenter = false,
                    topLeft = Offset(ringCentre.x - pathRadius, ringCentre.y - pathRadius),
                    size = Size(pathRadius * 2f, pathRadius * 2f),
                    style = Stroke(width = band, cap = cap),
                )
                // Printed line art: the wedge is laid down in ink first, then filled in paper
                // inset by the outline's width, so the ink shows as a rim along both curved edges
                // and the gap between wedges is the printed rule between them. Drawing the rim as
                // two thin arcs instead left the fill covering it.
                if (form.outline == OneHandedOutline.INK && band > outlinePx * 3f) {
                    drawArc(
                        color = colors.ink,
                        startAngle = start - 90f,
                        sweepAngle = end - start,
                        useCenter = false,
                        topLeft = Offset(ringCentre.x - pathRadius, ringCentre.y - pathRadius),
                        size = Size(pathRadius * 2f, pathRadius * 2f),
                        style = Stroke(width = band, cap = cap),
                    )
                    drawArc(
                        color = if (index == selected) colors.selected else colors.slice,
                        startAngle = start - 90f,
                        sweepAngle = end - start,
                        useCenter = false,
                        topLeft = Offset(ringCentre.x - pathRadius, ringCentre.y - pathRadius),
                        size = Size(pathRadius * 2f, pathRadius * 2f),
                        style = Stroke(width = band - outlinePx * 2f, cap = cap),
                    )
                }
                // The now-playing slice is the seek bar: the arc fills as the track plays, and a
                // finger dragged along it writes the position.
                if (items[index] is OneHandedItem.NowPlaying) {
                    val fraction = live.nowPlaying?.fraction ?: 0f
                    if (fraction > 0f) {
                        drawArc(
                            color = colors.selected,
                            startAngle = start - 90f,
                            sweepAngle = (end - start) * fraction,
                            useCenter = false,
                            topLeft = Offset(ringCentre.x - pathRadius, ringCentre.y - pathRadius),
                            size = Size(pathRadius * 2f, pathRadius * 2f),
                            style = Stroke(width = band, cap = StrokeCap.Butt),
                        )
                    }
                }
            }

            // The outer ring: the same wedges on a band of their own, outside the first.
            if (outerItems.isNotEmpty() && outerBand > 1f) {
                outerItems.indices.forEach { index ->
                    val (start, end) = OneHandedGeometry.sliceBoundsDeg(
                        index,
                        outerItems.size,
                        gap,
                        layout.startDeg,
                        layout.sweepDeg,
                    )
                    drawArc(
                        color = if (index == outerSelected) colors.selected else colors.slice,
                        startAngle = start - 90f,
                        sweepAngle = end - start,
                        useCenter = false,
                        topLeft = Offset(
                            ringCentre.x - layout.outerPathRadiusPx,
                            ringCentre.y - layout.outerPathRadiusPx,
                        ),
                        size = Size(layout.outerPathRadiusPx * 2f, layout.outerPathRadiusPx * 2f),
                        style = Stroke(width = outerBand, cap = cap),
                    )
                }
            }

            // A hairline along both rims, so a slab that reaches the edge still reads as a shape
            // rather than as a piece of the wallpaper. A bow has no middle to rim.
            if (form.edge == OneHandedEdge.HAIRLINE) {
                val rim = colors.ink.copy(alpha = 0.22f)
                drawCircle(rim, radius = radius, center = ringCentre, style = Stroke(width = 2f))
                if (arc == null) {
                    drawCircle(rim, radius = middle, center = ringCentre, style = Stroke(width = 2f))
                }
            }
        }

        if (progress > 0.2f) {
            OneHandedBandTiles(
                centre = ringCentre,
                pathRadius = pathRadius,
                band = band,
                items = items,
                selected = selected,
                layout = layout,
                colors = colors,
                live = live,
                form = form,
            )
            if (outerItems.isNotEmpty() && outerBand > 1f) {
                OneHandedBandTiles(
                    centre = ringCentre,
                    pathRadius = layout.outerPathRadiusPx,
                    band = outerBand,
                    items = outerItems,
                    selected = outerSelected,
                    layout = layout,
                    colors = colors,
                    live = live,
                    form = form,
                )
            }
        }

        if (progress > 0.6f) {
            val chosen = items.getOrNull(selected)?.let { liveLabel(it, live) }
                ?: outerItems.getOrNull(outerSelected)?.let { liveLabel(it, live) }
                ?: ringName
            if (arc == null) {
                val filled = form.hole == OneHandedHole.FILLED
                val shown = form.label(chosen)
                // The hole is a disc on the ring's own centre, and the label is centred in it. The
                // text used to be given the whole hole as its own size, and a Text laid out at
                // that size draws its lines from the top of it, so the label sat against the top
                // edge of the disc with the middle empty. It takes the width and not the height
                // now, which leaves the box's own centring to do the work, and a ring with
                // nothing to say draws the disc and no text at all.
                // The disc's radius, not its diameter: the shipped middle floats inside the band
                // at half the band's inner radius, and a theme whose middle is one piece with its
                // band takes the whole of it. Drawn as a diameter before, so every theme that
                // filled its middle still showed a ring of wallpaper between the two.
                val disc = middle * form.holeDiscScale
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (ringCentre.x - disc).roundToInt(),
                                (ringCentre.y - disc).roundToInt(),
                            )
                        }
                        .size(with(LocalDensity.current) { (disc * 2f).toDp() })
                        .then(
                            if (filled) {
                                Modifier.clip(CircleShape).background(colors.hole)
                            } else {
                                Modifier
                            },
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    if (shown.isNotBlank()) {
                        Text(
                            text = shown,
                            color = colors.ink,
                            fontSize = form.labelSizeSp.sp,
                            lineHeight = (form.labelSizeSp + 2f).sp,
                            fontWeight = if (form.labelBold) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = form.labelTrackingSp.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth(0.82f),
                        )
                    }
                }
            } else {
                // A bow has no hole, so its label sits on the apex: the one point on the arc that
                // is not one of its slices, and the point nearest the thumb that opened it.
                val apex = OneHandedLayouts.edgeApex(arc, layout.bandPx)
                val labelWidth = 96.dp
                val labelHeight = 26.dp
                val shown = form.label(chosen)
                // Nothing to say draws nothing, the same as the circle's label.
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (apex.x - labelWidth.toPx() / 2f).roundToInt(),
                                (apex.y - labelHeight.toPx() / 2f).roundToInt(),
                            )
                        }
                        .size(labelWidth, labelHeight),
                    contentAlignment = Alignment.Center,
                ) {
                    if (shown.isNotBlank()) {
                        Text(
                            text = shown,
                            color = colors.ink,
                            fontSize = form.labelSizeSp.sp,
                            fontWeight = if (form.labelBold) FontWeight.Bold else FontWeight.Medium,
                            letterSpacing = form.labelTrackingSp.sp,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

/** One band's tiles, at the angles the layout says its slices point. */
@Composable
private fun OneHandedBandTiles(
    centre: Offset,
    pathRadius: Float,
    band: Float,
    items: List<OneHandedItem>,
    selected: Int,
    layout: OneHandedGeometry.OneHandedLayout,
    colors: OneHandedColors,
    live: OneHandedLiveState,
    form: OneHandedRingForm,
) {
    val tilePx = band * form.tileScale
    // A glyph with no tile behind it sits in the band, so it is a third of the band rather than
    // half: half of a thick band is a mark the size of the ring's whole thickness.
    val glyphPx = band * 0.34f
    items.forEachIndexed { index, item ->
        val angleDeg = OneHandedGeometry.sliceCenterDeg(
            index,
            items.size,
            layout.startDeg,
            layout.sweepDeg,
        )
        val radians = angleDeg * DEGREES_TO_RADIANS
        val x = centre.x + sin(radians) * pathRadius
        val y = centre.y - cos(radians) * pathRadius
        val on = index == selected
        if (form.tile == OneHandedTile.CIRCLE) {
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (x - tilePx / 2f).roundToInt(),
                            (y - tilePx / 2f).roundToInt(),
                        )
                    }
                    .size(with(LocalDensity.current) { tilePx.toDp() })
                    .clip(CircleShape)
                    .background(if (on) colors.selectedTile else colors.tile),
                contentAlignment = Alignment.Center,
            ) {
                OneHandedSliceGlyph(
                    item = item,
                    color = if (on) colors.selectedInk else colors.ink,
                    live = live,
                    modifier = Modifier.fillMaxSize(0.6f),
                )
            }
        } else {
            // No tile: the glyph is carved into the band itself, which is what makes a
            // theme read as one mass instead of a row of buttons on a curve.
            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            (x - glyphPx / 2f).roundToInt(),
                            (y - glyphPx / 2f).roundToInt(),
                        )
                    }
                    .size(with(LocalDensity.current) { glyphPx.toDp() }),
                contentAlignment = Alignment.Center,
            ) {
                OneHandedSliceGlyph(
                    item = item,
                    color = if (on) colors.selectedInk else colors.ink,
                    live = live,
                    modifier = Modifier.fillMaxSize(),
                )
            }
        }
    }
}

/**
 * What the hole in the middle says. A live slice's own label is a description of the slice - "Now
 * playing" - and what the person wants to read is the thing itself.
 */
private fun liveLabel(item: OneHandedItem, live: OneHandedLiveState): String = when (item) {
    is OneHandedItem.NowPlaying -> live.nowPlaying?.label?.ifBlank { null } ?: item.label
    is OneHandedItem.Calendar -> live.eventLabel.ifBlank { item.label }
    is OneHandedItem.CurrentApp -> live.foreground?.label ?: item.label
    is OneHandedItem.SongPosition -> live.nowPlaying
        ?.let { OneHandedLive.formatMillis(it.positionMs) }
        ?: item.label

    else -> item.label
}

@Composable
private fun OneHandedSliceGlyph(
    item: OneHandedItem,
    color: Color,
    live: OneHandedLiveState,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    when (item) {
        is OneHandedItem.App -> Image(
            bitmap = item.app.icon,
            contentDescription = item.app.label,
            modifier = modifier,
        )

        is OneHandedItem.Action -> {
            val on = OneHandedRuntime.isOn(context, item.action) == true
            Canvas(modifier = modifier) { drawActionGlyph(item.action, color, on) }
        }

        is OneHandedItem.Slider -> Canvas(modifier = modifier) { drawSliderGlyph(color) }
        is OneHandedItem.Ring -> Canvas(modifier = modifier) { drawRingGlyph(color) }

        // The cover art, then the playing app's own icon, then the drawn mark: whatever the
        // session published, and a glyph when it published nothing.
        is OneHandedItem.NowPlaying -> {
            val art = live.nowPlaying?.artwork ?: live.nowPlaying?.appIcon
            when {
                art != null -> Image(
                    bitmap = art,
                    contentDescription = item.label,
                    modifier = modifier,
                )
                // Nothing published: the drawn mark, and the bars when the track is moving.
                live.nowPlaying?.playing == true -> OneHandedVisualiser(
                    color = color,
                    modifier = modifier,
                )
                else -> Canvas(modifier = modifier) { drawMusicGlyph(color) }
            }
        }

        is OneHandedItem.Calendar -> Canvas(modifier = modifier) { drawCalendarGlyph(color) }
        is OneHandedItem.SongPosition -> Canvas(modifier = modifier) { drawClockGlyph(color) }
        is OneHandedItem.Event -> Canvas(modifier = modifier) { drawCalendarGlyph(color) }
        is OneHandedItem.AppInfo -> Canvas(modifier = modifier) { drawInfoGlyph(color) }
        is OneHandedItem.AppNotifications -> Canvas(modifier = modifier) { drawBellGlyph(color) }
        is OneHandedItem.Note -> Canvas(modifier = modifier) { drawInfoGlyph(color) }

        is OneHandedItem.CurrentApp -> {
            val icon = live.foreground?.icon
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = item.label,
                    modifier = modifier,
                )
            } else {
                Canvas(modifier = modifier) { drawAppGlyph(color) }
            }
        }

        is OneHandedItem.OpenApp -> {
            val icon = live.foreground?.icon
            if (icon != null && live.foreground?.packageName == item.packageName) {
                Image(
                    bitmap = icon,
                    contentDescription = item.label,
                    modifier = modifier,
                )
            } else {
                Canvas(modifier = modifier) { drawAppGlyph(color) }
            }
        }

        is OneHandedItem.Shortcut -> {
            val icon = item.shortcut.icon
            if (icon != null) {
                Image(
                    bitmap = icon,
                    contentDescription = item.shortcut.label,
                    modifier = modifier,
                )
            } else {
                Canvas(modifier = modifier) { drawShortcutGlyph(color) }
            }
        }
    }
}

private fun DrawScope.drawActionGlyph(action: OneHandedAction, color: Color, on: Boolean) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.12f).coerceAtLeast(1.5f)
    when (action) {
        OneHandedAction.FLASHLIGHT -> {
            val path = Path().apply {
                moveTo(w * 0.58f, 0f)
                lineTo(w * 0.2f, h * 0.56f)
                lineTo(w * 0.46f, h * 0.56f)
                lineTo(w * 0.4f, h)
                lineTo(w * 0.8f, h * 0.42f)
                lineTo(w * 0.52f, h * 0.42f)
                close()
            }
            drawPath(path, color = color)
            // The torch's state is the one this app last set, so an on slice is marked.
            if (on) {
                drawCircle(
                    color = color,
                    radius = w * 0.1f,
                    center = Offset(w * 0.86f, h * 0.12f),
                )
            }
        }

        OneHandedAction.AUTO_ROTATE -> {
            drawArc(
                color = color,
                startAngle = 40f,
                sweepAngle = 280f,
                useCenter = false,
                topLeft = Offset(w * 0.12f, h * 0.12f),
                size = Size(w * 0.76f, h * 0.76f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            val head = Path().apply {
                moveTo(w * 0.88f, h * 0.32f)
                lineTo(w * 0.88f, h * 0.06f)
                lineTo(w * 0.62f, h * 0.2f)
                close()
            }
            drawPath(head, color = color)
        }

        OneHandedAction.DO_NOT_DISTURB -> {
            drawCircle(
                color = color,
                radius = w * 0.38f,
                center = Offset(w / 2f, h / 2f),
                style = Stroke(width = stroke),
            )
            drawLine(
                color = color,
                start = Offset(w * 0.24f, h * 0.76f),
                end = Offset(w * 0.76f, h * 0.24f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        OneHandedAction.WIFI -> {
            // Three arcs from one centre near the bottom, so they read as one signal.
            val cx = w / 2f
            val baseY = h * 0.84f
            (0..2).forEach { ring ->
                val radius = w * (0.18f + ring * 0.16f)
                drawArc(
                    color = color,
                    startAngle = 215f,
                    sweepAngle = 110f,
                    useCenter = false,
                    topLeft = Offset(cx - radius, baseY - radius),
                    size = Size(radius * 2f, radius * 2f),
                    style = Stroke(width = stroke, cap = StrokeCap.Round),
                )
            }
            drawCircle(color = color, radius = w * 0.08f, center = Offset(cx, baseY))
        }

        OneHandedAction.SETTINGS -> {
            drawCircle(
                color = color,
                radius = w * 0.3f,
                center = Offset(w / 2f, h / 2f),
                style = Stroke(width = stroke),
            )
            drawCircle(color = color, radius = w * 0.1f, center = Offset(w / 2f, h / 2f))
        }

        OneHandedAction.BACK -> {
            val path = Path().apply {
                moveTo(w * 0.6f, h * 0.2f)
                lineTo(w * 0.3f, h * 0.5f)
                lineTo(w * 0.6f, h * 0.8f)
            }
            drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
            drawLine(
                color = color,
                start = Offset(w * 0.32f, h * 0.5f),
                end = Offset(w * 0.8f, h * 0.5f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        OneHandedAction.HOME -> {
            val path = Path().apply {
                moveTo(w * 0.5f, h * 0.18f)
                lineTo(w * 0.86f, h * 0.5f)
                lineTo(w * 0.76f, h * 0.5f)
                lineTo(w * 0.76f, h * 0.82f)
                lineTo(w * 0.24f, h * 0.82f)
                lineTo(w * 0.24f, h * 0.5f)
                lineTo(w * 0.14f, h * 0.5f)
                close()
            }
            drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
        }

        OneHandedAction.RECENTS -> {
            val barWidth = w * 0.2f
            listOf(0.16f, 0.4f, 0.64f).forEach { top ->
                drawRoundRect(
                    color = color,
                    topLeft = Offset(0f, h * top),
                    size = Size(barWidth, h * 0.2f),
                    cornerRadius = CornerRadius(stroke),
                    style = Stroke(width = stroke),
                )
            }
            drawLine(
                color = color,
                start = Offset(w * 0.3f, h * 0.5f),
                end = Offset(w, h * 0.5f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        OneHandedAction.NOTIFICATIONS -> {
            // The shade: a short bar at the top and three lines under it.
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.2f, h * 0.12f),
                size = Size(w * 0.6f, h * 0.12f),
                cornerRadius = CornerRadius(stroke),
            )
            listOf(0.42f, 0.6f, 0.78f).forEach { y ->
                drawLine(
                    color = color,
                    start = Offset(w * 0.14f, h * y),
                    end = Offset(w * 0.86f, h * y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
            }
        }

        OneHandedAction.QUICK_SETTINGS -> {
            listOf(0.3f to 0.62f, 0.7f to 0.38f).forEach { (y, knob) ->
                drawLine(
                    color = color,
                    start = Offset(w * 0.1f, h * y),
                    end = Offset(w * 0.9f, h * y),
                    strokeWidth = stroke,
                    cap = StrokeCap.Round,
                )
                drawCircle(color = color, radius = stroke * 1.5f, center = Offset(w * knob, h * y))
            }
        }

        OneHandedAction.POWER_MENU -> {
            drawArc(
                color = color,
                startAngle = 120f,
                sweepAngle = 300f,
                useCenter = false,
                topLeft = Offset(w * 0.16f, h * 0.2f),
                size = Size(w * 0.68f, w * 0.68f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
            drawLine(
                color = color,
                start = Offset(w * 0.5f, h * 0.1f),
                end = Offset(w * 0.5f, h * 0.46f),
                strokeWidth = stroke,
                cap = StrokeCap.Round,
            )
        }

        OneHandedAction.LOCK_SCREEN -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.22f, h * 0.46f),
                size = Size(w * 0.56f, h * 0.4f),
                cornerRadius = CornerRadius(stroke * 1.5f),
                style = Stroke(width = stroke),
            )
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(w * 0.3f, h * 0.16f),
                size = Size(w * 0.4f, w * 0.4f),
                style = Stroke(width = stroke, cap = StrokeCap.Round),
            )
        }

        OneHandedAction.SCREENSHOT -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.12f, h * 0.2f),
                size = Size(w * 0.76f, h * 0.6f),
                cornerRadius = CornerRadius(stroke * 1.5f),
                style = Stroke(width = stroke),
            )
            drawCircle(
                color = color,
                radius = w * 0.14f,
                center = Offset(w * 0.5f, h * 0.5f),
                style = Stroke(width = stroke),
            )
        }

        // Everything the catalog added. The transport actions get their own marks because they
        // are the group a thumb reaches for; the rest are drawn by their group, so a settings
        // page reads as a settings page and a toggle reads as a switch.
        else -> drawOneHandedGlyph(action, color, stroke, w, h)
    }
}

private fun DrawScope.drawOneHandedGlyph(
    action: OneHandedAction,
    color: Color,
    stroke: Float,
    w: Float,
    h: Float,
) {
    when (action) {
        OneHandedAction.PLAY_PAUSE -> drawPath(mediaTriangle(w, h, 0.3f, false), color = color)

        // A skip is a short triangle against a heavy end bar. The bar is deliberately thicker
        // than the glyph stroke and the triangle shorter than the others: at ring size a thin
        // bar beside a long triangle read the same as the system chevron next to it.
        OneHandedAction.NEXT_TRACK -> {
            drawPath(mediaTriangle(w, h, 0.14f, false, width = 0.42f, top = 0.16f, bottom = 0.84f), color = color)
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.74f, h * 0.16f),
                size = Size(w * 0.12f, h * 0.68f),
                cornerRadius = CornerRadius(w * 0.03f),
            )
        }

        OneHandedAction.PREVIOUS_TRACK -> {
            drawRoundRect(
                color = color,
                topLeft = Offset(w * 0.14f, h * 0.16f),
                size = Size(w * 0.12f, h * 0.68f),
                cornerRadius = CornerRadius(w * 0.03f),
            )
            drawPath(mediaTriangle(w, h, 0.44f, true, width = 0.42f, top = 0.16f, bottom = 0.84f), color = color)
        }

        OneHandedAction.STOP_MEDIA -> drawRoundRect(
            color = color,
            topLeft = Offset(w * 0.28f, h * 0.28f),
            size = Size(w * 0.44f, h * 0.44f),
            cornerRadius = CornerRadius(stroke),
        )

        OneHandedAction.FAST_FORWARD -> {
            drawPath(mediaTriangle(w, h, 0.06f, false), color = color)
            drawPath(mediaTriangle(w, h, 0.44f, false), color = color)
        }

        OneHandedAction.REWIND -> {
            drawPath(mediaTriangle(w, h, 0.06f, true), color = color)
            drawPath(mediaTriangle(w, h, 0.44f, true), color = color)
        }

        else -> when (OneHandedCatalog.group(action)) {
            OneHandedGroup.System -> {
                // A chevron: "go on from here". Longer arms and a lighter line than any
                // transport mark, so it cannot be read as a skip.
                val path = Path().apply {
                    moveTo(w * 0.34f, h * 0.14f)
                    lineTo(w * 0.66f, h * 0.5f)
                    lineTo(w * 0.34f, h * 0.86f)
                }
                drawPath(
                    path,
                    color = color,
                    style = Stroke(
                        width = (stroke * 0.8f).coerceAtLeast(1f),
                        cap = StrokeCap.Round,
                    ),
                )
            }

            OneHandedGroup.ThisApp -> {
                // A screen cut in two: a tall panel over a short one, which is the shape split
                // screen leaves behind. Deliberately not the four squares the app launches wear.
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.14f, h * 0.12f),
                    size = Size(w * 0.72f, h * 0.34f),
                    cornerRadius = CornerRadius(stroke),
                    style = Stroke(width = stroke),
                )
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.14f, h * 0.56f),
                    size = Size(w * 0.72f, h * 0.32f),
                    cornerRadius = CornerRadius(stroke),
                    style = Stroke(width = stroke),
                )
            }

            OneHandedGroup.Media -> drawPath(mediaTriangle(w, h, 0.3f, false), color = color)

            OneHandedGroup.Toggles -> {
                // A switch thrown to the right: a pill, and the knob at the end it sits on. The
                // outline is thinner than the glyph's stroke so the knob does not merge into it
                // at the size the ring draws.
                drawRoundRect(
                    color = color,
                    topLeft = Offset(w * 0.08f, h * 0.3f),
                    size = Size(w * 0.84f, h * 0.4f),
                    cornerRadius = CornerRadius(h * 0.2f),
                    style = Stroke(width = (stroke * 0.85f).coerceAtLeast(1f)),
                )
                drawCircle(color = color, radius = h * 0.12f, center = Offset(w * 0.7f, h * 0.5f))
            }

            OneHandedGroup.Apps -> {
                val side = w * 0.3f
                listOf(0.1f to 0.1f, 0.6f to 0.1f, 0.1f to 0.6f, 0.6f to 0.6f).forEach { (x, y) ->
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(w * x, h * y),
                        size = Size(side, side),
                        cornerRadius = CornerRadius(stroke),
                        style = Stroke(width = stroke),
                    )
                }
            }

            OneHandedGroup.SettingsPages -> {
                // A cog with six teeth and a hollow middle. Eight or ten teeth turn into a blur
                // at the size the ring draws a slice; six still read as a cog.
                val cx = w / 2f
                val cy = h / 2f
                val rim = w * 0.26f
                val line = (stroke * 0.9f).coerceAtLeast(1f)
                drawCircle(
                    color = color,
                    radius = rim,
                    center = Offset(cx, cy),
                    style = Stroke(width = line),
                )
                repeat(6) { tooth ->
                    val radians = Math.toRadians(tooth * 60.0)
                    val cos = cos(radians).toFloat()
                    val sin = sin(radians).toFloat()
                    drawLine(
                        color = color,
                        start = Offset(cx + cos * rim * 0.95f, cy + sin * rim * 0.95f),
                        end = Offset(cx + cos * w * 0.42f, cy + sin * h * 0.42f),
                        strokeWidth = line,
                        cap = StrokeCap.Round,
                    )
                }
                drawCircle(
                    color = color,
                    radius = w * 0.09f,
                    center = Offset(cx, cy),
                    style = Stroke(width = (stroke * 0.8f).coerceAtLeast(1f)),
                )
            }
        }
    }
}

/** A filled triangle for the transport marks. [left] is where it starts, [flip] points it back. */
private fun mediaTriangle(
    w: Float,
    h: Float,
    left: Float,
    flip: Boolean,
    width: Float = 0.44f,
    top: Float = 0.18f,
    bottom: Float = 0.82f,
): Path {
    val start = if (flip) left + width else left
    val end = if (flip) left else left + width
    return Path().apply {
        moveTo(w * start, h * top)
        lineTo(w * end, h * 0.5f)
        lineTo(w * start, h * bottom)
        close()
    }
}



/** The info mark: a ring with an i in it, for the app's own page and for a module's note. */
private fun DrawScope.drawInfoGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.1f).coerceAtLeast(1.5f)
    drawCircle(
        color = color,
        radius = w * 0.4f,
        center = Offset(w / 2f, h / 2f),
        style = Stroke(width = stroke),
    )
    drawCircle(color = color, radius = stroke * 0.8f, center = Offset(w / 2f, h * 0.3f))
    drawLine(
        color = color,
        start = Offset(w / 2f, h * 0.44f),
        end = Offset(w / 2f, h * 0.72f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
}

/** A bell: the app's notification settings. */
private fun DrawScope.drawBellGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.1f).coerceAtLeast(1.5f)
    val path = Path().apply {
        moveTo(w * 0.2f, h * 0.68f)
        lineTo(w * 0.28f, h * 0.56f)
        lineTo(w * 0.28f, h * 0.42f)
        lineTo(w * 0.72f, h * 0.42f)
        lineTo(w * 0.72f, h * 0.56f)
        lineTo(w * 0.8f, h * 0.68f)
        close()
    }
    drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    drawLine(
        color = color,
        start = Offset(w * 0.42f, h * 0.82f),
        end = Offset(w * 0.58f, h * 0.82f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
}

/**
 * The three bars a playing track draws when its session published no art.
 *
 * A triangle wave rather than a sine: the bars only have to look alive, and a wave made of
 * additions and a modulo has no Double in it to get wrong.
 */
@Composable
private fun OneHandedVisualiser(color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "now-playing")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 3f,
        animationSpec = infiniteRepeatable(animation = tween(durationMillis = 900)),
        label = "bars",
    )
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val barWidth = w * 0.12f
        val peak = floatArrayOf(0.55f, 1f, 0.7f)
        peak.forEachIndexed { index, top ->
            val at = (phase + index.toFloat()) % 3f
            val wave = if (at < 1.5f) at / 1.5f else (3f - at) / 1.5f
            val barHeight = h * (0.3f + 0.5f * wave) * top
            drawRoundRect(
                color = color,
                topLeft = Offset(w * (0.12f + index.toFloat() * 0.34f), h - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(barWidth / 2f),
            )
        }
    }
}

private fun DrawScope.drawSliderGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.11f).coerceAtLeast(1.5f)
    listOf(0.24f to 0.66f, 0.5f to 0.36f, 0.76f to 0.58f).forEach { (y, knob) ->
        drawLine(
            color = color,
            start = Offset(0f, h * y),
            end = Offset(w, h * y),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawCircle(color = color, radius = stroke * 1.4f, center = Offset(w * knob, h * y))
    }
}

private fun DrawScope.drawRingGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.1f).coerceAtLeast(1.5f)
    drawCircle(
        color = color,
        radius = w * 0.38f,
        center = Offset(w / 2f, h / 2f),
        style = Stroke(width = stroke),
    )
    drawCircle(
        color = color,
        radius = w * 0.14f,
        center = Offset(w / 2f, h / 2f),
        style = Stroke(width = stroke),
    )
}

/** The touch strip is wider than the mark it draws: the mark is the hint, the strip is the target. */
private val HANDLE_HIT_DP = 28

/**
 * How wide the drawn mark is, in dp. A 6 dp mark is decoration: too thin to aim at, and "I cannot
 * hit it" and "it does nothing" look the same from the other side of the phone. The mark is drawn
 * at the outer edge of the [HANDLE_HIT_DP] box, which is still the thing that takes the touch.
 */
private val HANDLE_MARK_DP = 14f

/** The mark plus 3 dp of ink on each side, so it reads on a light or a dark wallpaper. */
private val HANDLE_RIM_DP = HANDLE_MARK_DP + 6f

/** The handle's name in the semantics tree, so a test can click the real one. */
internal const val ONE_HANDED_HANDLE_TAG = "pie_handle"

/** The open ring's name in the semantics tree, so a test can see whether the handle opened it. */
internal const val ONE_HANDED_RING_TAG = "pie_ring"

/** How long the first-look hint stays up. */
private const val HINT_MS = 6000L

/** The quietest the handle is allowed to get: below this it stops being findable on a photo. */
internal const val HANDLE_MIN_OPACITY = 0.9f

/** The tile a slice's icon sits in, at the largest ring. */
private const val TILE_DP = 44

/** How long a slice has to be held before its second action is the one that runs. */
private const val HOLD_MS = 500L

/** How far a thumb travels before a slice locks, in dp. */
private const val SLIDE_LOCK_DP = 8f

/** A degree in radians, as a Float: the tile positions are a rotation and nothing else. */
private const val DEGREES_TO_RADIANS = 0.017453292f

/**
 * Whether the phone is locked right now. An unreadable answer counts as unlocked: the ring shows
 * nothing private, so the wrong "locked" would only take the ring away from the person.
 */
private fun Context.isKeyguardLocked(): Boolean {
    val keyguard = getSystemService(android.app.KeyguardManager::class.java) ?: return false
    return runCatching { keyguard.isKeyguardLocked || keyguard.isDeviceLocked }.getOrDefault(false)
}

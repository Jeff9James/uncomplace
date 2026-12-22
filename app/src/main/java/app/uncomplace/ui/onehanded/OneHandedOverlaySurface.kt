package app.uncomplace.ui.onehanded

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.uncomplace.data.OneHandedRingForm
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSide
import app.uncomplace.onehanded.OneHandedGeometry
import app.uncomplace.onehanded.OneHandedLiveState

/**
 * The handle and the ring as the overlay draws them: the same marks the home screen draws, in
 * windows of their own.
 *
 * They are two composables rather than one layer because an overlay window takes every touch that
 * lands inside it. A window the size of the screen would swallow taps meant for the app underneath,
 * so the handle gets a window the size of the handle and the ring gets one the size of the ring.
 * Everything outside them is somebody else's.
 *
 * The handle owns the gesture that opens the ring, because the window that received the touch-down
 * keeps the finger until it lifts. The ring draws what that finger is doing and, once the finger is
 * gone, takes the next gesture itself.
 */

/** The strip along the edge that takes the touch, in dp. Wider than the mark it draws. */
internal val OVERLAY_HANDLE_HIT_DP = 28

/** The mark itself: the rim, then the accent inside it. The same two the home screen draws. */
private const val OVERLAY_HANDLE_MARK_DP = 14f
private const val OVERLAY_HANDLE_RIM_DP = OVERLAY_HANDLE_MARK_DP + 6f

@Composable
internal fun OneHandedOverlayHandle(
    setup: OneHandedSetup,
    colors: OneHandedColors,
    onOpen: () -> Unit,
    onDrag: (Float, Float) -> Unit,
    onRelease: (Float, Float, Boolean) -> Unit,
    onTap: (Float, Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current
    val openDistance = with(density) { OneHandedSetup.OPEN_DISTANCE_DP.dp.toPx() }
    val liveOpen = rememberUpdatedState(onOpen)
    val liveDrag = rememberUpdatedState(onDrag)
    val liveRelease = rememberUpdatedState(onRelease)
    val liveTap = rememberUpdatedState(onTap)
    // Inward is negative x on the right edge and positive x on the left, so one number says how
    // far the finger has come and in which direction it had to come.
    val inward = if (setup.side == OneHandedSide.RIGHT) -1f else 1f

    Box(
        modifier = modifier.pointerInput(setup.side, openDistance) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                down.consume()
                var opened = false
                var last = down.position
                while (true) {
                    val event = awaitPointerEvent()
                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                    last = change.position
                    if (!opened && (last.x - down.position.x) * inward >= openDistance) {
                        opened = true
                        liveOpen.value()
                    }
                    if (opened) {
                        change.consume()
                        liveDrag.value(last.x, last.y)
                    }
                    if (!change.pressed) break
                }
                if (opened) {
                    liveRelease.value(last.x, last.y, true)
                } else {
                    liveTap.value(down.position.x, down.position.y)
                }
            }
        },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawHandle(
                shape = setup.shape,
                color = colors.handle.copy(alpha = 0.45f),
                thicknessDp = OVERLAY_HANDLE_RIM_DP,
                outerRight = setup.side == OneHandedSide.RIGHT,
            )
            drawHandle(
                shape = setup.shape,
                color = colors.accent,
                thicknessDp = OVERLAY_HANDLE_MARK_DP,
                outerRight = setup.side == OneHandedSide.RIGHT,
            )
        }
    }
}

/**
 * The ring, in its own window.
 *
 * [onRelease] gets the point the finger lifted on, in the ring's own coordinates, and the overlay
 * turns that into a slice. While the opening finger is still down this window is not touchable at
 * all, so it cannot take the gesture from the handle.
 */
@Composable
internal fun OneHandedOverlayRing(
    setup: OneHandedSetup,
    items: List<OneHandedItem>,
    selected: Int,
    progress: Float,
    colors: OneHandedColors,
    ringName: String,
    live: OneHandedLiveState,
    form: OneHandedRingForm,
    onRelease: (Offset) -> Unit,
    modifier: Modifier = Modifier,
    outerItems: List<OneHandedItem> = emptyList(),
    outerSelected: Int = -1,
    arc: OneHandedGeometry.OneHandedArc? = null,
    edgeBandPx: Float = 0f,
) {
    val liveRelease = rememberUpdatedState(onRelease)
    val density = LocalDensity.current
    val radiusPx = with(density) { setup.sizeDp.dp.toPx() / 2f }
    val holePx = with(density) { setup.holeDp.dp.toPx() }
    BoxWithConstraints(modifier = modifier) {
        OneHandedRing(
            center = Offset(constraints.maxWidth / 2f, constraints.maxHeight / 2f),
            radiusPx = radiusPx,
            holePx = holePx,
            gapDeg = setup.gapDeg.toFloat(),
            items = items,
            selected = selected,
            progress = progress,
            colors = colors,
            ringName = ringName,
            live = live,
            form = form,
            outerItems = outerItems,
            outerSelected = outerSelected,
            // The overlay hands this in already moved to the window's own origin: a window draws
            // from (0, 0), and the arc's centre is a screen coordinate.
            arc = arc,
            edgeBandPx = edgeBandPx,
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(items.size) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        down.consume()
                        var last = down.position
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            last = change.position
                            change.consume()
                            if (!change.pressed) break
                        }
                        liveRelease.value(last)
                    }
                },
        )
    }
}

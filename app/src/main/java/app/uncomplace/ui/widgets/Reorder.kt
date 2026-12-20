package app.uncomplace.ui.widgets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * A column whose rows are reordered by dragging them, and whose rows open a menu on a hold.
 *
 * One gesture, two outcomes, and no mode to be in or out of: press and hold a row and the row
 * lifts. Move and it is dragged; let go without moving and its menu opens. There is no Move
 * action anywhere, so a widget changes its place only by being dragged, on the home screen, on the
 * app drawer and inside a stack.
 *
 * While the finger is down the row is the finger: the translation is written straight from the
 * drag delta, with no easing, no duration and no spring, because anything smoothing the track
 * phase makes the row trail the finger. On release the motion is handed to a spring that carries
 * the row into the slot it was dragged to, and only then does the list reorder, so the row lands
 * where it was let go instead of jumping.
 */
/**
 * One row's share of the gesture, for row content that reads touches itself.
 *
 * A hosted widget cannot be dragged from Compose, because its view keeps the press. The view that
 * does read it hands the same four moments back here, so the row moves exactly as a Compose row
 * would: lift, move, drop, or menu.
 */
class ReorderHandle internal constructor(
    val lift: () -> Unit,
    val move: (dy: Float) -> Unit,
    val drop: (dy: Float) -> Unit,
    val menu: () -> Unit,
)

@Composable
fun <T> DragReorderColumn(
    items: List<T>,
    key: (T) -> Any,
    onReorder: (from: Int, to: Int) -> Unit,
    onLongPress: (index: Int) -> Unit,
    modifier: Modifier = Modifier,
    /**
     * False when the row content reads the gesture itself, so the same press is not handled twice.
     */
    composeGesture: Boolean = true,
    row: @Composable (T, ReorderHandle) -> Unit,
) {
    val heights = remember(items.size) { mutableMapOf<Int, Int>() }
    val scope = rememberCoroutineScope()
    var lifted by remember { mutableStateOf<Int?>(null) }
    var moving by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val settle = remember { Animatable(0f) }

    Column(modifier = modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            val isLifted = lifted == index
            val translation = when {
                !isLifted -> 0f
                moving -> dragOffset
                else -> settle.value
            }
            val handle = remember(index, items.size) {
                ReorderHandle(
                    lift = {
                        lifted = index
                        moving = true
                        dragOffset = 0f
                    },
                    move = { dy -> dragOffset = dy },
                    drop = { dy ->
                        val from = index
                        val to = dropTarget(from, dy, items.size, heights)
                        val landing = distanceBetween(from, to, heights)
                        moving = false
                        scope.launch {
                            settle.snapTo(dy)
                            settle.animateTo(
                                landing.toFloat(),
                                spring(
                                    dampingRatio = Spring.DampingRatioNoBouncy,
                                    stiffness = Spring.StiffnessMediumLow,
                                ),
                            )
                            lifted = null
                            settle.snapTo(0f)
                            if (to != from) onReorder(from, to)
                        }
                    },
                    menu = {
                        lifted = null
                        onLongPress(index)
                    },
                )
            }
            val scale by animateFloatAsState(
                targetValue = if (isLifted) LIFT_SCALE else 1f,
                animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy),
                label = "rowLift",
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isLifted) 1f else 0f)
                    .graphicsLayer {
                        translationY = translation
                        scaleX = scale
                        scaleY = scale
                    }
                    .onGloballyPositioned { heights[index] = it.size.height }
                    .pointerInput(key(item), items.size, composeGesture) {
                        if (!composeGesture) return@pointerInput
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            // A hold is what starts this: a plain drag stays a scroll, so the
                            // list still moves under a quick swipe.
                            val hold = awaitLongPressOrCancellation(down.id)
                                ?: return@awaitEachGesture
                            lifted = index
                            moving = false
                            dragOffset = 0f
                            var moved = 0f
                            while (true) {
                                val event = awaitPointerEvent()
                                val change = event.changes.firstOrNull { it.id == hold.id } ?: break
                                if (change.changedToUp()) {
                                    change.consume()
                                    break
                                }
                                val dy = change.positionChange().y
                                moved += dy
                                if (!moving && abs(moved) > viewConfiguration.touchSlop) {
                                    moving = true
                                }
                                if (moving) {
                                    dragOffset += dy
                                    change.consume()
                                }
                            }
                            val from = lifted
                            val wasMoving = moving
                            val distance = dragOffset
                            moving = false
                            if (from == null) return@awaitEachGesture
                            if (!wasMoving) {
                                // A hold that never moved is a request for the row's menu.
                                lifted = null
                                scope.launch { settle.snapTo(0f) }
                                onLongPress(from)
                                return@awaitEachGesture
                            }
                            val to = dropTarget(from, distance, items.size, heights)
                            val landing = distanceBetween(from, to, heights)
                            scope.launch {
                                // Release: the spring finishes the motion, fast, so a drop that
                                // goes nowhere snaps back instead of disagreeing slowly.
                                settle.snapTo(distance)
                                settle.animateTo(
                                    landing.toFloat(),
                                    spring(
                                        dampingRatio = Spring.DampingRatioNoBouncy,
                                        stiffness = Spring.StiffnessMediumLow,
                                    ),
                                )
                                lifted = null
                                settle.snapTo(0f)
                                if (to != from) onReorder(from, to)
                            }
                        }
                    },
            ) {
                row(item, handle)
            }
        }
    }
}

/** The lift a held row gets, so the hold answers before anything moves. */
private const val LIFT_SCALE = 1.02f

/** The furthest neighbour whose midpoint the row has been dragged past. */
private fun dropTarget(from: Int, travelled: Float, count: Int, heights: Map<Int, Int>): Int {
    if (travelled == 0f) return from
    var target = from
    if (travelled > 0) {
        var accumulated = 0f
        for (index in from + 1 until count) {
            val height = (heights[index] ?: 0).toFloat()
            accumulated += height
            if (travelled > accumulated - height / 2f) target = index
        }
    } else {
        var accumulated = 0f
        for (index in from - 1 downTo 0) {
            val height = (heights[index] ?: 0).toFloat()
            accumulated -= height
            if (travelled < accumulated + height / 2f) target = index
        }
    }
    return target
}

/** How far the row has to travel, in pixels, to sit in the slot at [to]. */
private fun distanceBetween(from: Int, to: Int, heights: Map<Int, Int>): Int {
    if (to == from) return 0
    return if (to > from) {
        (from until to).sumOf { heights[it] ?: 0 }
    } else {
        -((to until from).sumOf { heights[it] ?: 0 })
    }
}

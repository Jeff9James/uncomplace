package app.uncomplace.ui.widgets

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import kotlinx.coroutines.launch

/**
 * A column whose rows are reordered by dragging them.
 *
 * There is no move action anywhere in this launcher: a widget changes its place by being dragged,
 * on the home screen, on the app drawer and inside a stack.
 *
 * While the finger is down the row is the finger: the translation is written straight from the
 * drag delta, with no easing, no duration and no spring, because anything smoothing the track
 * phase makes the row trail the finger. On release the motion is handed to a spring that carries
 * the row the rest of the way into the slot it was dragged to, and only then does the list
 * reorder, so the row lands where it was let go instead of jumping.
 */
@Composable
fun <T> DragReorderColumn(
    items: List<T>,
    key: (T) -> Any,
    onReorder: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
    row: @Composable (T) -> Unit,
) {
    val heights = remember(items.size) { mutableMapOf<Int, Int>() }
    val scope = rememberCoroutineScope()
    var lifted by remember { mutableStateOf<Int?>(null) }
    var dragging by remember { mutableStateOf(false) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val settle = remember { Animatable(0f) }

    Column(modifier = modifier.fillMaxWidth()) {
        items.forEachIndexed { index, item ->
            val isLifted = lifted == index
            val translation = when {
                !isLifted -> 0f
                dragging -> dragOffset
                else -> settle.value
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .zIndex(if (isLifted) 1f else 0f)
                    .graphicsLayer { translationY = translation }
                    .onGloballyPositioned { heights[index] = it.size.height }
                    .pointerInput(key(item), items.size) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = {
                                lifted = index
                                dragging = true
                                dragOffset = 0f
                            },
                            onDrag = { _, delta -> dragOffset += delta.y },
                            onDragEnd = {
                                val from = lifted
                                val travelled = dragOffset
                                dragging = false
                                if (from == null) return@detectDragGesturesAfterLongPress
                                val to = dropTarget(from, travelled, items.size, heights)
                                val landing = distanceBetween(from, to, heights)
                                scope.launch {
                                    // Release: the spring finishes the motion, fast, so a drop
                                    // that goes nowhere snaps back instead of disagreeing slowly.
                                    settle.snapTo(travelled)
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
                            onDragCancel = {
                                val from = lifted
                                dragging = false
                                if (from != null) {
                                    scope.launch {
                                        settle.snapTo(dragOffset)
                                        settle.animateTo(
                                            0f,
                                            spring(
                                                dampingRatio = Spring.DampingRatioNoBouncy,
                                                stiffness = Spring.StiffnessMedium,
                                            ),
                                        )
                                        lifted = null
                                        settle.snapTo(0f)
                                    }
                                }
                            },
                        )
                    },
            ) {
                row(item)
            }
        }
    }
}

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

package app.uncomplace.ui.widgets

import android.appwidget.AppWidgetHost
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.uncomplace.data.WidgetSlot

/**
 * One slot: a single widget, or a stack of them with one showing.
 *
 * The widget is the whole slot. No title row, no buttons, no card behind it: the app's own view is
 * what he sees, and its controls are reached by holding the widget, which opens the slot's menu.
 *
 * A stack is swiped through horizontally, the way One UI does it. The swipe changes which widget
 * is on top, and the store remembers that, so a stack comes back the way it was left. The dots
 * under a stack are the only mark this launcher puts on a widget, and only a stack has them.
 */
@Composable
fun WidgetSlotView(
    slot: WidgetSlot,
    host: AppWidgetHost,
    onActiveChange: (Int) -> Unit,
    handle: ReorderHandle,
    modifier: Modifier = Modifier,
) {
    val active = slot.active ?: return
    val threshold = with(LocalDensity.current) { 56.dp.toPx() }
    var drag by remember(slot.id) { mutableFloatStateOf(0f) }

    Column(modifier = modifier.fillMaxWidth()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                // A stack is swiped, not tapped: the widget itself keeps its own touches, so the
                // drag is read here and only a real horizontal travel changes what is showing.
                .pointerInput(slot.id, slot.widgets.size) {
                    if (slot.widgets.size < 2) return@pointerInput
                    detectHorizontalDragGestures(
                        onDragStart = { drag = 0f },
                        onHorizontalDrag = { _, amount -> drag += amount },
                        onDragEnd = {
                            when {
                                drag <= -threshold ->
                                    onActiveChange((slot.activeIndex + 1) % slot.widgets.size)

                                drag >= threshold -> onActiveChange(
                                    (slot.activeIndex - 1 + slot.widgets.size) % slot.widgets.size,
                                )
                            }
                            drag = 0f
                        },
                    )
                },
        ) {
            LauncherWidgetView(
                host = host,
                widget = active,
                handle = handle,
                modifier = Modifier.fillMaxWidth(),
            )
        }

        if (slot.isStack) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                slot.widgets.indices.forEach { index ->
                    Box(
                        modifier = Modifier
                            .padding(horizontal = 3.dp)
                            .size(if (index == slot.activeIndex) 7.dp else 5.dp)
                            .background(
                                color = if (index == slot.activeIndex) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.outline
                                },
                                shape = CircleShape,
                            ),
                    )
                }
            }
        }
    }
}

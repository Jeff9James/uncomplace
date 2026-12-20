package app.uncomplace.ui.widgets

import android.appwidget.AppWidgetHost
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import app.uncomplace.data.WidgetSlot

/**
 * The widgets of one surface, in order, draggable, each holding open its own menu.
 *
 * Drag is the only way a widget moves: there is no Move action in any menu. A hold that does not
 * move opens the slot's menu instead, so one gesture covers both. The gesture is read on the
 * slot's own Compose content; a widget's own view can consume touches inside itself, which is a
 * limit of hosting another app's view rather than a choice.
 */
@Composable
fun WidgetArea(
    slots: List<WidgetSlot>,
    host: AppWidgetHost,
    onActiveChange: (WidgetSlot, Int) -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
    onLongPress: (WidgetSlot) -> Unit,
    modifier: Modifier = Modifier,
) {
    DragReorderColumn(
        items = slots,
        key = { it.id },
        onReorder = onReorder,
        onLongPress = { index -> slots.getOrNull(index)?.let(onLongPress) },
        modifier = modifier,
        // The widget's own view keeps the press, so its row reads the gesture itself.
        composeGesture = false,
    ) { slot, handle ->
        WidgetSlotView(
            slot = slot,
            host = host,
            onActiveChange = { active -> onActiveChange(slot, active) },
            handle = handle,
            modifier = Modifier.testTag("widget-slot"),
        )
    }
}

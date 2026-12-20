package app.uncomplace.ui.widgets

import android.appwidget.AppWidgetHost
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.uncomplace.data.PlacedWidget
import app.uncomplace.data.WidgetSlot

/**
 * The widgets of one surface, in order, draggable.
 *
 * Drag is the only way a widget moves: there is no Move action in any menu. The drag is read on the
 * slot's own Compose content, which includes the header row above the widget. A widget's own view
 * can consume touches inside itself, so the header is the reliable place to grab one; that is a
 * limit of hosting another app's view, not a choice.
 */
@Composable
fun WidgetArea(
    slots: List<WidgetSlot>,
    host: AppWidgetHost,
    onRemove: (PlacedWidget) -> Unit,
    onAddToStack: (WidgetSlot) -> Unit,
    onEditStack: (WidgetSlot) -> Unit,
    onActiveChange: (WidgetSlot, Int) -> Unit,
    onReorder: (from: Int, to: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    DragReorderColumn(
        items = slots,
        key = { it.id },
        onReorder = onReorder,
        modifier = modifier,
    ) { slot ->
        WidgetSlotView(
            slot = slot,
            host = host,
            onRemove = onRemove,
            onAddToStack = onAddToStack,
            onEditStack = onEditStack,
            onActiveChange = { active -> onActiveChange(slot, active) },
        )
    }
}

package app.uncomplace.ui.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlDialogButton
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.R
import app.uncomplace.data.WidgetSlot
import app.uncomplace.ui.panel.PanelSectionStrip

/**
 * Editing a stack: the order of its widgets, and getting one out of it.
 *
 * A stack is only worth having if it can be undone, so this is where a widget leaves the stack
 * and becomes a slot of its own again, and where the order it is swiped through is dragged.
 */
@Composable
fun StackEditorDialog(
    slot: WidgetSlot,
    onMove: (from: Int, to: Int) -> Unit,
    onPullOut: (widget: app.uncomplace.data.PlacedWidget) -> Unit,
    onDismiss: () -> Unit,
) {
    ControlDialogFrame(
        onDismiss = onDismiss,
        title = stringResource(R.string.widget_stack_title),
        content = {
            // The list opens the way every band in the app opens: a bracketed strip that says
            // what the list is, then the rows themselves.
            PanelSectionStrip(
                label = "Order",
                strong = true,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            // The order is dragged, like everywhere else: no move buttons.
            DragReorderColumn(
                items = slot.widgets,
                key = { it.appWidgetId },
                onReorder = onMove,
                // A row in this dialog has one control of its own; a hold that does not move
                // has nothing to open here.
                onLongPress = {},
            ) { widget, _ ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = widget.label,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f),
                    )
                    ControlDialogButton(onClick = { onPullOut(widget) }) {
                        Text(stringResource(R.string.widget_pull_out))
                    }
                }
            }
        },
        confirmSlot = {
            ControlDialogButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
        },
    )
}

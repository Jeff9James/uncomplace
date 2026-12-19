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
import app.uncomplace.R
import app.uncomplace.data.WidgetSlot

/**
 * Editing a stack: the order of its widgets, and getting one out of it.
 *
 * A stack is only worth having if it can be undone, so this is where a widget leaves the stack
 * and becomes a slot of its own again, or moves up and down in the order it is swiped through.
 */
@Composable
fun StackEditorDialog(
    slot: WidgetSlot,
    onMove: (from: Int, to: Int) -> Unit,
    onPullOut: (widget: app.uncomplace.data.PlacedWidget) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.widget_stack_title)) },
        text = {
            Column(modifier = Modifier.fillMaxWidth()) {
                slot.widgets.forEachIndexed { index, widget ->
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
                        TextButton(
                            onClick = { if (index > 0) onMove(index, index - 1) },
                            enabled = index > 0,
                        ) {
                            Text(stringResource(R.string.widget_move_up))
                        }
                        TextButton(
                            onClick = { if (index < slot.widgets.lastIndex) onMove(index, index + 1) },
                            enabled = index < slot.widgets.lastIndex,
                        ) {
                            Text(stringResource(R.string.widget_move_down))
                        }
                        TextButton(onClick = { onPullOut(widget) }) {
                            Text(stringResource(R.string.widget_pull_out))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.back)) }
        },
    )
}

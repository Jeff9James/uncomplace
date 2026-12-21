package app.uncomplace.ui.widgets

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlSheet
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.R

/**
 * What holding a widget opens: Remove, and Stack. Nothing else.
 *
 * The widget itself carries no controls, so this sheet is where they live. It is the same kind of
 * sheet an app icon opens, reached the same way.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetSlotSheet(
    onRemove: () -> Unit,
    onStack: () -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ControlSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().padding(bottom = 24.dp)) {
            ControlRow(
                modifier = Modifier.clickable {
                    onStack()
                    onDismiss()
                },
                leading = {
                    Icon(painter = painterResource(R.drawable.ic_widgets), contentDescription = null)
                },
            ) {
                Text(stringResource(R.string.widget_add_to_stack))
            }
            ControlRow(
                modifier = Modifier.clickable {
                    onRemove()
                    onDismiss()
                },
                leading = {
                    Icon(painter = painterResource(R.drawable.ic_delete), contentDescription = null)
                },
            ) {
                Text(stringResource(R.string.widget_remove))
            }
        }
    }
}

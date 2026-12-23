package app.uncomplace.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExposedDropdownMenuAnchorType
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/**
 * One setting with a handful of values, as the platform draws it.
 *
 * Two or three values are a segmented button row: every value visible, one of them chosen, nothing
 * that can wrap. Four or more are a dropdown, because four chips at his width take a second line
 * and a choice that breaks across two lines reads as two choices.
 *
 * Nothing here is themed: this is Material 3, and Settings is not a piece of the launcher.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsChoice(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
    note: String? = null,
) {
    val current = options.firstOrNull { it.first == selected }?.second
        ?: options.firstOrNull()?.second
        ?: ""
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        if (options.size in 1..3) {
            if (label.isNotBlank()) Text(label, style = MaterialTheme.typography.titleSmall)
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth().padding(top = 8.dp)) {
                options.forEachIndexed { index, (id, text) ->
                    SegmentedButton(
                        selected = id == selected,
                        onClick = { onSelect(id) },
                        shape = SegmentedButtonDefaults.itemShape(index, options.size),
                    ) {
                        Text(text, maxLines = 1)
                    }
                }
            }
        } else {
            // Four or more: a real exposed dropdown, with the current value, a chevron and the menu
            // on tap. A lone chip with nothing to open it is a broken control.
            var open by remember { mutableStateOf(false) }
            ExposedDropdownMenuBox(
                expanded = open,
                onExpandedChange = { open = !open },
                modifier = Modifier.padding(top = 8.dp),
            ) {
                OutlinedTextField(
                    value = current,
                    onValueChange = {},
                    readOnly = true,
                    label = if (label.isBlank()) null else {
                        { Text(label) }
                    },
                    supportingText = if (note == null) null else {
                        { Text(note) }
                    },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .menuAnchor(ExposedDropdownMenuAnchorType.PrimaryNotEditable),
                )
                androidx.compose.material3.DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                    options.forEach { (id, text) ->
                        DropdownMenuItem(
                            text = { Text(text) },
                            onClick = {
                                onSelect(id)
                                open = false
                            },
                        )
                    }
                }
            }
        }
    }
}

/** A row of values that can be held at once, as checkable chips, one line, no wrapping. */
@Composable
fun SettingsMultiChoice(
    label: String,
    options: List<Pair<String, String>>,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.titleSmall)
        Row(
            modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { (id, text) ->
                androidx.compose.material3.FilterChip(
                    selected = selected.contains(id),
                    onClick = { onToggle(id) },
                    label = { Text(text, maxLines = 1) },
                )
            }
        }
    }
}

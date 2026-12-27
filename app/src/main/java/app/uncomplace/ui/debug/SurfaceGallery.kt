package app.uncomplace.ui.debug

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.uncomplace.data.Control
import app.uncomplace.ui.components.ControlButton
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.ControlSheet
import app.uncomplace.ui.components.ControlSwitch

/**
 * One surface, alone, at its real size, so it can be measured.
 *
 * A control surface cannot be certified inside a settings page: the page is a different height
 * every time, the row above it moves, and a frame of it is a frame of the page. This screen draws
 * exactly one surface, through the same component the app draws it with, on the theme's own
 * ground. Started with `--es surface_gallery <control id>`, so the smoke can take the same frame
 * twice: once with the material and once with `hide_glass`.
 *
 * The label at the top is the surface's own id and the size the material reported for it, so a
 * frame cannot be filed under the wrong surface.
 */
@Composable
fun SurfaceGallery(id: String) {
    var dismissed by remember { mutableStateOf(false) }
    val ground = MaterialTheme.colorScheme.background
    Box(modifier = Modifier.fillMaxSize().background(ground)) {
        Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
            Text(
                text = "SURFACE // " + id.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(16.dp))
            when (id) {
                Control.PRIMARY_BUTTON.id, Control.SECONDARY_BUTTON.id -> ControlButton(
                    label = "Continue",
                    primary = id == Control.PRIMARY_BUTTON.id,
                    onClick = {},
                    modifier = Modifier.fillMaxWidth(),
                )
                Control.SETTINGS_ROW.id, Control.SETTINGS_HUB_ROW.id, Control.ROW_ACTION.id ->
                    ControlRow(
                        supporting = {
                            Text(
                                text = "The second line a row carries, at its own size.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                    ) {
                        Text(
                            text = "A row's headline",
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                Control.TOGGLE.id -> ControlSwitch(checked = true, onCheckedChange = {})
                Control.DIALOG.id -> ControlDialogFrame(
                    title = "A dialog's own title",
                    onDismiss = { dismissed = true },
                    confirmSlot = { Text("Confirm", style = MaterialTheme.typography.bodyLarge) },
                ) {
                    Text(
                        text = "A dialog's body text, on the dialog's own ground, at the size the " +
                            "theme sets for it.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Control.SHEET.id -> ControlSheet(onDismiss = { dismissed = true }) {
                    Text(
                        text = "A sheet's own heading",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "The sheet's body, at its own size, on the sheet's own ground.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Spacer(Modifier.height(24.dp))
                }
                else -> Text(
                    text = "No gallery for \"" + id + "\": nothing in the app draws that surface yet.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

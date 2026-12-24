package app.uncomplace.ui.flow

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlDialogButton
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.LauncherRepository
import app.uncomplace.flow.FlowAction
import app.uncomplace.flow.FlowPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Records a stroke and binds it to one action, which is what makes a gesture rule without anyone
 * writing JSON.
 *
 * The points are stored as fractions of the pad, so the same shape drawn on a bigger pad, or on a
 * phone with a different screen, still matches. What it saves is a normal rule: it appears in the
 * list beside the ones that were pasted in, and it can be edited, disabled or deleted there.
 */
@Composable
fun GestureRecorderDialog(
    onDismiss: () -> Unit,
    onSave: (name: String, points: List<FlowPoint>, action: FlowAction) -> Unit,
) {
    val context = LocalContext.current
    var name by remember { mutableStateOf("") }
    var points by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var normalised by remember { mutableStateOf<List<FlowPoint>>(emptyList()) }
    var chosenGlobal by remember { mutableStateOf("back") }
    var chosenApp by remember { mutableStateOf<InstalledApp?>(null) }
    // Beyond a system action and opening an app, the runner already has the rest of these. The
    // recorder only ever offered two of them, so a rule could be written by hand for a URL or a
    // scroll and never recorded.
    var chosenExtra by remember { mutableStateOf<String?>(null) }
    var extraValue by remember { mutableStateOf("") }
    var pickingApp by remember { mutableStateOf(false) }

    val apps by produceState(initialValue = emptyList<InstalledApp>()) {
        value = withContext(Dispatchers.IO) { LauncherRepository(context).loadApps() }
    }

    val action: FlowAction? = when {
        chosenApp != null -> FlowAction(FlowAction.TYPE_LAUNCH, target = chosenApp!!.packageName)
        chosenExtra != null -> when (chosenExtra) {
            "url" -> extraValue.takeIf { it.isNotBlank() }
                ?.let { FlowAction(FlowAction.TYPE_URL, target = it) }
            "scroll" -> FlowAction(FlowAction.TYPE_SCROLL, target = extraValue.ifBlank { "down" })
            "rotate" -> FlowAction(FlowAction.TYPE_ROTATE, target = extraValue.ifBlank { "auto" })
            "copy" -> FlowAction(FlowAction.TYPE_COPY, target = extraValue)
            "wait" -> FlowAction(FlowAction.TYPE_WAIT, value = extraValue.ifBlank { "1" })
            else -> null
        }
        else -> FlowAction(FlowAction.TYPE_GLOBAL, target = chosenGlobal)
    }
    val canSave = normalised.size > 1 && action != null

    ControlDialogFrame(
        onDismiss = onDismiss,
        title = "Record a gesture",
        content = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(12.dp))
                val ink = MaterialTheme.colorScheme.primary
                val surface = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f)
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(140.dp)
                        .background(surface, RoundedCornerShape(16.dp))
                        .pointerInput(Unit) {
                            detectDragGestures(
                                onDragStart = { points = listOf(it) },
                                onDragEnd = {
                                    // Normalised here, where the pad's own size is known, so a
                                    // stroke drawn on this pad matches the same shape drawn on a
                                    // pad of any other size.
                                    val width = size.width.toFloat().coerceAtLeast(1f)
                                    val height = size.height.toFloat().coerceAtLeast(1f)
                                    normalised = points.map { FlowPoint(it.x / width, it.y / height) }
                                },
                                onDragCancel = { points = emptyList(); normalised = emptyList() },
                            ) { change, _ -> points = points + change.position }
                        },
                ) {
                    if (points.size > 1) {
                        val path = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            points.drop(1).forEach { lineTo(it.x, it.y) }
                        }
                        drawPath(path, ink, style = Stroke(width = 6f))
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End,
                ) {
                    ControlDialogButton(onClick = { points = emptyList(); normalised = emptyList() }) {
                        Text("Clear")
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text("Action", style = MaterialTheme.typography.titleSmall)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    ControlChip(
                label = "System",
                selected = chosenApp == null,
                onClick = { chosenApp = null; pickingApp = false },
            )
                    ControlChip(
                label = chosenApp?.label ?: "Open an app",
                selected = chosenApp != null,
                onClick = { pickingApp = true; chosenExtra = null },
            )
                    ControlChip(
                label = chosenExtra?.let { EXTRA_LABELS[it] } ?: "More",
                selected = chosenExtra != null,
                onClick = { chosenExtra = if (chosenExtra == null) "url" else null; chosenApp = null },
            )
                }
                if (chosenExtra != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        EXTRA_LABELS.keys.forEach { key ->
                            ControlChip(
                                label = EXTRA_LABELS.getValue(key),
                                selected = chosenExtra == key,
                                onClick = { chosenExtra = key },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = extraValue,
                        onValueChange = { extraValue = it },
                        label = {
                            Text(
                                when (chosenExtra) {
                                    "url" -> "The link to open"
                                    "scroll" -> "up, down, top or bottom"
                                    "rotate" -> "auto, portrait or landscape"
                                    "copy" -> "The text to copy"
                                    else -> "Seconds to wait"
                                },
                            )
                        },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                if (chosenApp == null) {
                    LazyColumn(modifier = Modifier.heightIn(max = 180.dp)) {
                        items(FlowAction.GLOBAL_NAMES, key = { it }) { global ->
                            ControlRow(
                                modifier = Modifier.clickable { chosenGlobal = global },
                                trailing = {
                                    if (chosenGlobal == global) {
                                        Text("✓", style = MaterialTheme.typography.titleMedium)
                                    }
                                },
                            ) {
                                Text(
                                    text = FlowAction.GLOBAL_LABELS[global] ?: global,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                    }
                }
                if (pickingApp) {
                    LazyColumn(modifier = Modifier.heightIn(max = 220.dp)) {
                        items(apps, key = { it.packageName }) { app ->
                            ControlRow(
                                modifier = Modifier.clickable {
                                    chosenApp = app
                                    pickingApp = false
                                },
                                supporting = {
                                    Text(
                                        text = app.packageName,
                                        style = MaterialTheme.typography.bodySmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            ) {
                                Text(app.label, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                }
            }
        },
        confirmSlot = {
            ControlDialogButton(
                enabled = canSave,
                onClick = {
                    val chosen = action ?: return@ControlDialogButton
                    onSave(
                        name.ifBlank { "Gesture" },
                        normalised,
                        chosen,
                    )
                },
            ) { Text("Save") }
        },
        dismissSlot = {
            ControlDialogButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/** The actions the recorder offers beyond a system action and opening an app. */
private val EXTRA_LABELS = linkedMapOf(
    "url" to "Open a link",
    "scroll" to "Scroll",
    "rotate" to "Rotate",
    "copy" to "Copy text",
    "wait" to "Wait",
)

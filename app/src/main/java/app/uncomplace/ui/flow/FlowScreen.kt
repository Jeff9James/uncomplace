package app.uncomplace.ui.flow

import app.uncomplace.ui.components.ControlTopBar
import app.uncomplace.ui.components.ControlDialogButton
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlSlider
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.ui.settings.PermissionBanner
import app.uncomplace.permissions.Access
import app.uncomplace.ui.settings.rememberAccessGranted
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.theme.PixelType
import app.uncomplace.R
import app.uncomplace.ui.components.ControlSwitch
import app.uncomplace.data.SettingsStore
import app.uncomplace.flow.ClipboardHistory
import app.uncomplace.flow.FlowAccessibilityService
import app.uncomplace.flow.FlowRule
import app.uncomplace.flow.FlowTrigger
import app.uncomplace.flow.FlowOverlayService
import app.uncomplace.flow.FlowRuntime
import app.uncomplace.flow.FlowStore
import app.uncomplace.ui.systemBarsInsets

/**
 * The Flow page: whether it runs, what the edge handle looks like, and every rule.
 *
 * The rules are the same JSON the store keeps. A model can write one, it is pasted here, and it
 * is live the moment it parses; the same list comes back out as JSON. The switches and the
 * delete buttons are the parts that do not need JSON to be usable.
 */
/** The page in plain Material 3: settings is not a piece of the launcher. */
@Composable
fun FlowScreen(onBack: () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        app.uncomplace.ui.components.LocalPlainMaterial provides true,
    ) {
        FlowScreenBody(onBack)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FlowScreenBody(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val store = remember(context) { FlowStore(context) }
    val history = remember(context) { ClipboardHistory(context) }
    val bars = systemBarsInsets()
    val barsPadding = bars.asPaddingValues()

    var pasting by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var showingSchema by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var recording by remember { mutableStateOf(false) }
    // Read through the shared permission state, so a grant made in the system settings app
    // clears this the moment the page is back in front instead of only after a restart.
    val overlayGranted = rememberAccessGranted(Access.OVERLAY)
    var accessibilityOn by remember { mutableStateOf(accessibilityEnabled(context)) }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ControlTopBar(
                title = stringResource(R.string.flow_title),
                backLabel = stringResource(R.string.back),
                onBack = onBack,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = barsPadding.calculateBottomPadding() + 24.dp),
        ) {
            // The overlay grant is a status row further down this page; a banner here offered the
            // same permission a second time.
            item {
                ControlRow(
                    supporting = {
                        Text(
                            text = stringResource(R.string.flow_master_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            // The switch had no accessible name: a screen reader announced a
                            // switch with no idea what it switches, and nothing outside the app
                            // could find it either. It is named for what it does.
                            modifier = Modifier
                                .testTag("action_center_switch")
                                .semantics {
                                    contentDescription = "Action Center switch"
                                    role = androidx.compose.ui.semantics.Role.Switch
                                },
                            checked = store.enabled,
                            onCheckedChange = { on ->
                                // Turning Flow on is the moment the service is first needed, so
                                // the disclosure is shown here if it has not been answered. The
                                // switch does not move until the person has answered it.
                                val answered = SettingsStore(context).accessibilityConsent !=
                                    SettingsStore.CONSENT_UNASKED
                                if (on && !answered) {
                                    app.uncomplace.ui.AccessibilityDisclosureRequest.request()
                                    return@ControlSwitch
                                }
                                store.updateEnabled(on)
                                if (on && overlayGranted) {
                                    FlowOverlayService.start(context)
                                } else {
                                    FlowOverlayService.stop(context)
                                }
                            },
                        )
                    },
                ) {
                    Text(stringResource(R.string.flow_master), style = MaterialTheme.typography.bodyLarge)
                }
            }

            // Permission state is read from the system every time this page opens, so it is the
            // phone's answer rather than a flag this app set for itself.
            item {
                StatusRow(
                    label = stringResource(R.string.flow_overlay),
                    granted = overlayGranted,
                    grantedText = stringResource(R.string.flow_granted),
                    missingText = stringResource(R.string.flow_not_granted),
                    onClick = {
                        val intent = Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}"),
                        )
                        runCatching { context.startActivity(intent) }
                    },
                )
            }
            item {
                StatusRow(
                    label = stringResource(R.string.flow_accessibility),
                    granted = accessibilityOn,
                    grantedText = stringResource(R.string.flow_granted),
                    missingText = stringResource(R.string.flow_not_granted),
                    onClick = {
                        runCatching { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                    },
                )
            }
            item {
                ControlRow(
                    supporting = {
                        Text(
                            text = stringResource(R.string.flow_clipboard_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            checked = history.enabled,
                            onCheckedChange = history::updateEnabled,
                        )
                    },
                ) {
                    Text(stringResource(R.string.flow_clipboard), style = MaterialTheme.typography.bodyLarge)
                }
            }

            item { FlowSectionHeader(stringResource(R.string.flow_handle)) }
            item {
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    Text(stringResource(R.string.flow_edge), style = MaterialTheme.typography.bodyLarge)
                    Spacer(Modifier.height(8.dp))
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = store.edge == "left",
                            onClick = { store.updateEdge("left") },
                            shape = SegmentedButtonDefaults.itemShape(0, 2),
                        ) { Text(stringResource(R.string.flow_edge_left), maxLines = 1) }
                        SegmentedButton(
                            selected = store.edge == "right",
                            onClick = { store.updateEdge("right") },
                            shape = SegmentedButtonDefaults.itemShape(1, 2),
                        ) { Text(stringResource(R.string.flow_edge_right), maxLines = 1) }
                    }
                }
            }
            item {
                FlowSlider(
                    label = stringResource(R.string.flow_handle_height),
                    value = store.handleHeightDp,
                    range = FlowStore.MIN_HANDLE_HEIGHT..FlowStore.MAX_HANDLE_HEIGHT,
                    onChange = store::updateHandleHeightDp,
                )
            }
            item {
                FlowSlider(
                    label = stringResource(R.string.flow_handle_width),
                    value = store.handleWidthDp,
                    range = FlowStore.MIN_HANDLE_WIDTH..FlowStore.MAX_HANDLE_WIDTH,
                    onChange = store::updateHandleWidthDp,
                )
            }
            item {
                FlowSlider(
                    label = stringResource(R.string.flow_handle_position),
                    value = store.offsetPercent,
                    range = 0..100,
                    suffix = "%",
                    onChange = store::updateOffsetPercent,
                )
            }

            // The drawer's own ground: how dark it is, how much it blurs what is behind it, and
            // how far it dims the app underneath. Three numbers the person owns now.
            item { FlowSectionHeader("The drawer's ground") }
            item {
                FlowSlider(
                    label = "Darkness",
                    value = store.drawerOpacity,
                    range = 0..100,
                    suffix = "%",
                    onChange = store::updateDrawerOpacity,
                )
            }
            item {
                FlowSlider(
                    label = "Blur behind it",
                    value = store.drawerBlur,
                    range = 0..60,
                    suffix = " dp",
                    onChange = store::updateDrawerBlur,
                )
            }
            item {
                FlowSlider(
                    label = "Dim the app behind it",
                    value = store.drawerDim,
                    range = 0..100,
                    suffix = "%",
                    onChange = store::updateDrawerDim,
                )
            }

            item { FlowSectionHeader(stringResource(R.string.flow_rules)) }
            item {
                // Four actions on one line squeezed the last label until it broke one letter
                // per line down the edge, and a row that scrolls still cuts a label in half at
                // the edge. They wrap instead: every label is whole, on one line, and nothing
                // sits off screen waiting to be found.
                FlowRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    ControlDialogButton(onClick = { recording = true }) {
                        Text(stringResource(R.string.flow_record_gesture), maxLines = 1, softWrap = false)
                    }
                    ControlDialogButton(onClick = { pasting = true }) {
                        Text(stringResource(R.string.flow_paste), maxLines = 1, softWrap = false)
                    }
                    ControlDialogButton(onClick = {
                        clipboard.setText(AnnotatedString(store.export()))
                        message = context.getString(R.string.flow_copied)
                    }) {
                        Text(stringResource(R.string.flow_copy), maxLines = 1, softWrap = false)
                    }
                    ControlDialogButton(onClick = { showingSchema = true }) {
                        Text(stringResource(R.string.flow_schema), maxLines = 1, softWrap = false)
                    }
                }
            }
            items(store.rules, key = { it.id }) { rule ->
                ControlRow(
                    modifier = Modifier.clickable {
                        FlowRuntime.runNow(context, rule)
                        message = context.getString(R.string.flow_ran, rule.name)
                    },
                    supporting = {
                        Text(
                            text = rule.summary(),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            // Each control says which rule it belongs to: a row of switches and
                            // bins with one shared "Delete rule" tells nobody which is which.
                            ControlSwitch(
                                checked = rule.enabled,
                                onCheckedChange = { on -> store.setEnabled(rule.id, on) },
                                modifier = Modifier.semantics {
                                    contentDescription = rule.name
                                },
                            )
                            IconButton(onClick = { store.remove(rule.id) }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_delete),
                                    contentDescription = stringResource(
                                        R.string.flow_delete_named,
                                        rule.name,
                                    ),
                                )
                            }
                        }
                    },
                ) {
                    Text(rule.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
            if (store.rules.isEmpty()) {
                item {
                    Text(
                        text = stringResource(R.string.flow_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                    )
                }
            }

            message?.let { text ->
                item {
                    Text(
                        text = text,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                    )
                }
            }

            item { HorizontalDivider(modifier = Modifier.padding(top = 16.dp)) }
            item {
                Text(
                    text = stringResource(R.string.flow_permissions_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    if (recording) {
        GestureRecorderDialog(
            onDismiss = { recording = false },
            onSave = { name, points, action ->
                store.put(
                    FlowRule(
                        id = "gesture-" + System.currentTimeMillis(),
                        name = name,
                        trigger = FlowTrigger.Stroke(points),
                        actions = listOf(action),
                    ),
                )
                message = context.getString(R.string.flow_gesture_saved, name)
                recording = false
            },
        )
    }

    if (pasting) {
        ControlDialogFrame(
            onDismiss = { pasting = false },
            title = stringResource(R.string.flow_paste),
            content = {
                Column {
                    Text(
                        text = stringResource(R.string.flow_paste_note),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pasted,
                        onValueChange = { pasted = it },
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = PixelType.family),
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                    )
                }
            },
            confirmSlot = {
                ControlDialogButton(onClick = {
                    store.import(pasted).fold(
                        onSuccess = { rules ->
                            message = context.resources.getQuantityString(
                                R.plurals.flow_imported,
                                rules.size,
                                rules.size,
                            )
                            pasting = false
                            pasted = ""
                        },
                        onFailure = { error -> message = error.message },
                    )
                }) { Text(stringResource(R.string.flow_import)) }
            },
            dismissSlot = {
                ControlDialogButton(onClick = { pasting = false }) { Text(stringResource(R.string.flow_cancel)) }
            },
        )
    }

    if (showingSchema) {
        ControlDialogFrame(
            onDismiss = { showingSchema = false },
            title = stringResource(R.string.flow_schema),
            content = {
                OutlinedTextField(
                    value = store.schema(),
                    onValueChange = {},
                    readOnly = true,
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = PixelType.family),
                    modifier = Modifier.fillMaxWidth().height(320.dp),
                )
            },
            confirmSlot = {
                ControlDialogButton(onClick = {
                    clipboard.setText(AnnotatedString(store.schema()))
                    showingSchema = false
                }) { Text(stringResource(R.string.flow_copy)) }
            },
        )
    }
}

@Composable
private fun StatusRow(
    label: String,
    granted: Boolean,
    grantedText: String,
    missingText: String,
    onClick: () -> Unit,
) {
    ControlRow(
        modifier = Modifier.clickable(onClick = onClick),
        supporting = {
            Text(
                text = if (granted) grantedText else missingText,
                style = MaterialTheme.typography.bodySmall,
                color = if (granted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
            )
        },
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun FlowSlider(
    label: String,
    value: Int,
    range: IntRange,
    suffix: String = " dp",
    onChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = "$value$suffix",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        androidx.compose.material3.Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
private fun FlowSectionHeader(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 8.dp),
    )
}

/** Whether this app's accessibility service is the one the system has enabled. */
private fun accessibilityEnabled(context: Context): Boolean {
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ).orEmpty()
    val expected = "${context.packageName}/${FlowAccessibilityService::class.java.name}"
    return enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}

package app.uncomplace.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.json.Capability
import app.uncomplace.json.JsonDocs
import app.uncomplace.json.JsonItem
import app.uncomplace.json.JsonKind
import app.uncomplace.json.JsonModel
import app.uncomplace.json.JsonResult
import app.uncomplace.json.JsonStore
import app.uncomplace.json.JsonWidgetView
import app.uncomplace.json.PromptBook
import app.uncomplace.json.Severity
import app.uncomplace.json.rememberJsonFacts
import app.uncomplace.ui.systemBarsInsets
import androidx.compose.foundation.layout.asPaddingValues

/**
 * The JSON library: everything that was pasted in, the way in, and the way out.
 *
 * Two doors, because the app is the one holding the vocabulary. Paste takes a document a model
 * wrote; Get a prompt writes the request that a model can answer, with the exact schema this
 * build accepts inside it. Both end in the same place: a document that has been checked, shown,
 * and applied to this install, with one tap to undo it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun JsonScreen(
    store: JsonStore,
    settings: SettingsStore,
    themes: ThemesetStore?,
    appsCount: Int,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val bars = systemBarsInsets()
    val navBarBottom = bars.asPaddingValues().calculateBottomPadding()

    var pasting by remember { mutableStateOf(false) }
    var prompting by remember { mutableStateOf(false) }
    var capabilitiesFor by remember { mutableStateOf<JsonItem?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var previewItem by remember { mutableStateOf<JsonItem?>(null) }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.json_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = navBarBottom + 24.dp),
        ) {
            item {
                Text(
                    text = stringResource(R.string.json_intro),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    TextButton(onClick = { pasting = true }) { Text(stringResource(R.string.json_paste)) }
                    TextButton(onClick = { prompting = true }) { Text(stringResource(R.string.json_get_prompt)) }
                }
            }
            if (store.canUndo()) {
                item {
                    ListItem(
                        modifier = Modifier.clickable {
                            if (store.undo()) message = context.getString(R.string.json_undo_done, store.undoLabel ?: "")
                        },
                        supportingContent = {
                            Text(
                                text = store.undoLabel ?: "",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = { Text(stringResource(R.string.json_undo), color = MaterialTheme.colorScheme.primary) },
                    ) {
                        Text(stringResource(R.string.json_undo_row), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            PromptBook.kinds.forEach { kind ->
                val items = store.of(kind)
                item { SectionTitle(kind.title + "s", items.size) }
                if (items.isEmpty()) {
                    item {
                        Text(
                            text = emptyNote(kind),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                        )
                    }
                }
                items(items, key = { it.key() }) { item ->
                    JsonItemRow(
                        item = item,
                        store = store,
                        onPreview = { previewItem = item },
                        onCapabilities = { capabilitiesFor = item },
                        onRemove = {
                            store.remove(item)
                            message = "Removed " + item.name
                        },
                    )
                }
            }

            item { HorizontalDivider(modifier = Modifier.padding(top = 16.dp)) }
            item {
                Text(
                    text = stringResource(R.string.json_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    if (pasting) {
        PasteDialog(
            onDismiss = { pasting = false },
            onApply = { item, result ->
                store.put(item, "Applied " + item.name)
                val model = result.model
                if (model is JsonModel.Theme) {
                    // A theme is applied through the reader that already owns themes, so there is
                    // one theme pipeline and not two.
                    val imported = themes?.import(item.json)
                    message = imported?.fold(
                        onSuccess = { context.getString(R.string.json_applied, it.name) },
                        onFailure = { context.getString(R.string.json_kept_theme_refused, it.message) },
                    ) ?: "Kept " + item.name
                } else {
                    message = "Applied " + item.name
                }
                pasting = false
            },
        )
    }

    if (prompting) {
        PromptDialog(
            onDismiss = { prompting = false },
            onCopy = { text ->
                clipboard.setText(AnnotatedString(text))
                message = context.getString(R.string.json_prompt_copied)
                prompting = false
            },
        )
    }

    capabilitiesFor?.let { item ->
        val model = JsonDocs.validate(item.json).model as? JsonModel.App
        if (model == null) {
            capabilitiesFor = null
        } else {
            CapabilityDialog(
                item = item,
                model = model,
                store = store,
                onDismiss = { capabilitiesFor = null },
                onMessage = { message = it },
            )
        }
    }

    previewItem?.let { item ->
        val facts = rememberJsonFacts(appsCount, store.state(item.id))
        AlertDialog(
            onDismissRequest = { previewItem = null },
            title = { Text(item.name) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    val model = JsonDocs.validate(item.json).model
                    when (model) {
                        is JsonModel.Widget -> JsonWidgetView(
                            item = item,
                            facts = facts,
                            onAction = { actions ->
                                message = context.getString(R.string.json_preview_no_actions, actions.size)
                            },
                        )
                        is JsonModel.Feature -> Text(
                            stringResource(R.string.json_actions, model.actions.joinToString(", ") { it.javaClass.simpleName }),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        is JsonModel.Mod -> Text(
                            stringResource(R.string.json_operations, model.ops.size),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        is JsonModel.Theme -> Text(
                            stringResource(R.string.json_theme_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        is JsonModel.App -> Text(
                            stringResource(R.string.json_screens, model.screens.joinToString(", ") { it.id }),
                            style = MaterialTheme.typography.bodySmall,
                        )
                        null -> Text(stringResource(R.string.json_no_longer_reads))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { previewItem = null }) { Text(stringResource(R.string.json_close)) }
            },
        )
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = { TextButton(onClick = { message = null }) { Text(stringResource(R.string.json_ok)) } },
            text = { Text(text) },
        )
    }
}

@Composable
private fun SectionTitle(title: String, count: Int) {
    Text(
        text = title.uppercase() + if (count > 0) " · " + count else "",
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 4.dp),
    )
}

@Composable
private fun emptyNote(kind: JsonKind): String = stringResource(
    when (kind) {
        JsonKind.FEATURE -> R.string.json_empty_feature
        JsonKind.WIDGET -> R.string.json_empty_widget
        JsonKind.THEME -> R.string.json_empty_theme
        JsonKind.MOD -> R.string.json_empty_mod
        JsonKind.APP -> R.string.json_empty_app
    },
)

@Composable
private fun JsonItemRow(
    item: JsonItem,
    store: JsonStore,
    onPreview: () -> Unit,
    onCapabilities: () -> Unit,
    onRemove: () -> Unit,
) {
    ListItem(
        modifier = Modifier.clickable(onClick = onPreview),
        supportingContent = {
            Text(
                text = item.kind.id + " · " + item.id,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        leadingContent = {
            Switch(
                checked = item.enabled,
                onCheckedChange = { store.setEnabled(item, it) },
            )
        },
        trailingContent = {
            Row {
                if (item.kind == JsonKind.APP) {
                    TextButton(onClick = onCapabilities) { Text(stringResource(R.string.json_access)) }
                }
                TextButton(onClick = onRemove) { Text(stringResource(R.string.json_delete)) }
            }
        },
    ) {
        Text(item.name, style = MaterialTheme.typography.bodyLarge)
    }
}

/**
 * The paste flow: check first, then apply.
 *
 * Checking is a separate button on purpose. A document that is wrong should say what is wrong at
 * the field it is wrong at, before anything on the phone changes, and the Apply button stays off
 * until there is nothing left to fix.
 */
@Composable
internal fun PasteDialog(
    onDismiss: () -> Unit,
    onApply: (JsonItem, JsonResult) -> Unit,
) {
    var text by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<JsonResult?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.json_paste_title)) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        result = null
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    placeholder = { Text("{\"kind\":\"widget\", ...}") },
                )
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { result = JsonDocs.validate(text) }) {
                    Text(stringResource(R.string.json_check))
                }
                result?.let { checked ->
                    Text(checked.summary, style = MaterialTheme.typography.titleSmall)
                    (checked.errors + checked.warnings).take(12).forEach { issue ->
                        Text(
                            text = (if (issue.severity == Severity.ERROR) "✕ " else "· ") + issue.render(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (issue.severity == Severity.ERROR) {
                                MaterialTheme.colorScheme.error
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    val model = checked.model
                    if (model != null) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = model.kind.title + " · " + model.name,
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Text(
                            text = PromptBook.applyNote(model.kind),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (model is JsonModel.Feature) {
                            model.actions.forEach { action ->
                                Text("· " + describe(action), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                        if (model is JsonModel.App) {
                            Text(
                                stringResource(R.string.json_capabilities, model.capabilities.joinToString(", ") { it.id }),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            val checked = result
            TextButton(
                enabled = checked != null && checked.ok,
                onClick = {
                    val model = checked?.model ?: return@TextButton
                    onApply(
                        JsonItem(id = model.id, name = model.name, kind = model.kind, json = text),
                        checked,
                    )
                },
            ) { Text(stringResource(R.string.json_apply)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.json_cancel)) }
        },
    )
}

@Composable
private fun describe(action: app.uncomplace.json.JsonAction): String = when (action) {
    is app.uncomplace.json.JsonAction.Launch ->
        stringResource(R.string.json_action_launch, action.packageName)
    is app.uncomplace.json.JsonAction.Open -> stringResource(R.string.json_action_open, action.url)
    is app.uncomplace.json.JsonAction.OpenSettings ->
        stringResource(R.string.json_action_settings, action.screen)
    is app.uncomplace.json.JsonAction.ApplyTheme ->
        stringResource(R.string.json_action_theme, action.id)
    is app.uncomplace.json.JsonAction.SetSetting ->
        stringResource(R.string.json_action_setting, action.key, action.value)
    is app.uncomplace.json.JsonAction.Toast -> stringResource(R.string.json_action_toast, action.text)
    is app.uncomplace.json.JsonAction.Notify ->
        stringResource(R.string.json_action_notify, action.title)
    is app.uncomplace.json.JsonAction.SetState -> stringResource(R.string.json_action_state, action.key)
    is app.uncomplace.json.JsonAction.Navigate ->
        stringResource(R.string.json_action_nav, action.screen)
    app.uncomplace.json.JsonAction.Close -> stringResource(R.string.json_action_close)
}

/** The prompt side: pick the case, say what you want, copy what comes out. */
@Composable
internal fun PromptDialog(
    onDismiss: () -> Unit,
    onCopy: (String) -> Unit,
) {
    var kind by remember { mutableStateOf(JsonKind.FEATURE) }
    var wish by remember { mutableStateOf("") }
    val prompt = remember(kind, wish) { PromptBook.prompt(kind, wish) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.json_get_prompt)) },
        text = {
            PromptBody(
                kind = kind,
                wish = wish,
                prompt = prompt,
                onKind = { kind = it },
                onWish = { wish = it },
            )
        },
        confirmButton = {
            TextButton(onClick = { onCopy(prompt) }) { Text(stringResource(R.string.json_copy_prompt)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.json_cancel)) }
        },
    )
}

/**
 * The body of the prompt dialog: the case, the user's words, and the prompt that comes out.
 *
 * It is its own composable so the screenshot test can render the real thing: a dialog is a
 * separate window, and a window cannot be captured from the same rule that draws the screen.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PromptBody(
    kind: JsonKind,
    wish: String,
    prompt: String,
    onKind: (JsonKind) -> Unit,
    onWish: (String) -> Unit,
    onCopy: () -> Unit = {},
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
    ) {
        // Five cases do not fit one 360dp line: a row would push "App" off the edge and cut
        // "Modification" in half, so the chips wrap instead.
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            PromptBook.kinds.forEach { option ->
                FilterChip(
                    selected = option == kind,
                    onClick = { onKind(option) },
                    label = { Text(option.title) },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(PromptBook.blurb(kind), style = MaterialTheme.typography.bodySmall)
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = wish,
            onValueChange = onWish,
            modifier = Modifier.fillMaxWidth(),
            label = { Text(stringResource(R.string.json_what_i_want)) },
            minLines = 2,
        )
        Spacer(Modifier.height(12.dp))
        // The prompt is the thing you came here to take away, so it is a cell with a label and
        // its own copy action, not a wall of mono that happens to sit under the form.
        Surface(
            color = MaterialTheme.colorScheme.surfaceContainer,
            shape = MaterialTheme.shapes.small,
        ) {
            Column(modifier = Modifier.padding(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(R.string.json_prompt_cell),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onCopy) {
                        Text(stringResource(R.string.json_copy_prompt))
                    }
                }
                Text(
                    text = prompt,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontFamily = FontFamily.Monospace,
                    ),
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        }
    }
}

/**
 * What an app may do, granted one capability at a time.
 *
 * The second line of each capability is the honest part: a capability that needs an Android
 * permission says so, and turning it on asks Android through uncomplace. The app never holds it.
 */
@Composable
private fun CapabilityDialog(
    item: JsonItem,
    model: JsonModel.App,
    store: JsonStore,
    onDismiss: () -> Unit,
    onMessage: (String) -> Unit,
) {
    val context = LocalContext.current
    val granted = store.granted(model.id)
    val notificationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { allowed ->
        if (allowed) {
            store.grant(model.id, Capability.NOTIFY)
            onMessage(context.getString(R.string.json_notifications_allowed, model.name))
        } else {
            onMessage(context.getString(R.string.json_notifications_refused))
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(model.name) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(
                        R.string.json_declared,
                        model.capabilities.joinToString(", ") { it.id },
                    ),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                model.capabilities.forEach { capability ->
                    ListItem(
                        leadingContent = {
                            Switch(
                                checked = capability.id in granted,
                                onCheckedChange = { wanted ->
                                    if (!wanted) {
                                        store.revoke(model.id, capability)
                                        return@Switch
                                    }
                                    val permission = capability.osPermission
                                    if (permission == null || Build.VERSION.SDK_INT < 33) {
                                        store.grant(model.id, capability)
                                    } else if (context.checkSelfPermission(permission) ==
                                        android.content.pm.PackageManager.PERMISSION_GRANTED
                                    ) {
                                        store.grant(model.id, capability)
                                    } else {
                                        notificationPermission.launch(permission)
                                    }
                                },
                            )
                        },
                        supportingContent = {
                            Text(capability.detail, style = MaterialTheme.typography.bodySmall)
                        },
                    ) {
                        Text(capability.title, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(8.dp))
                TextButton(
                    onClick = {
                        store.revokeAll(model.id)
                        store.clearState(model.id)
                        onMessage(context.getString(R.string.json_access_cleared, model.name))
                    },
                ) { Text(stringResource(R.string.json_clear_access)) }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.json_done)) } },
    )
}

/** Kept for the theme row's subtitle: the applied theme's name, or nothing. */
internal fun themeName(themes: ThemesetStore?): String =
    themes?.current?.name ?: Themeset.Default.name

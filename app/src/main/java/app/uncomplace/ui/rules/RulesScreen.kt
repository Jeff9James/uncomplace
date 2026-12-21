package app.uncomplace.ui.rules

import app.uncomplace.ui.settings.PermissionBanner
import app.uncomplace.permissions.Access
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import kotlinx.coroutines.Dispatchers
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.withContext
import app.uncomplace.R
import app.uncomplace.ui.components.ControlSwitch
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.LauncherRepository
import app.uncomplace.notify.RuleService
import app.uncomplace.rules.Action
import app.uncomplace.rules.ActionType
import app.uncomplace.rules.Conditions
import app.uncomplace.rules.Filter
import app.uncomplace.rules.MatchOp
import app.uncomplace.rules.QuickRules
import app.uncomplace.rules.Rule
import app.uncomplace.rules.RuleJson
import app.uncomplace.rules.RuleStore
import app.uncomplace.rules.TimeWindow

/**
 * The notification rules: the list, the editor, the JSON and the history.
 *
 * Everything on this page is one store, [RuleStore], which is the same store the listener service
 * reads, so a rule edited here is live on the next notification. Nothing on this page is invented:
 * a rule's line says which apps and phrases it holds, which is exactly what the rule holds.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RulesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val store = remember { RuleStore(context) }
    var accessOn by remember { mutableStateOf(RuleService.isEnabled(context)) }
    var editing by remember { mutableStateOf<Rule?>(null) }
    var showJson by remember { mutableStateOf(false) }
    var showHistory by remember { mutableStateOf(false) }
    var showAppPicker by remember { mutableStateOf(false) }
    var showActivity by remember { mutableStateOf(false) }
    var copied by remember { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        accessOn = RuleService.isEnabled(context)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.rules_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResource(R.string.back),
                        )
                    }
                },
                actions = {
                    IconButton(onClick = { showJson = true }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_info),
                            contentDescription = stringResource(R.string.rules_json),
                        )
                    }
                    IconButton(onClick = {
                        val rule = RuleStore.newRule()
                        store.add(rule)
                        editing = rule
                    }) {
                        Icon(
                            painter = painterResource(R.drawable.ic_add),
                            contentDescription = stringResource(R.string.rules_add),
                        )
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item { PermissionBanner(access = Access.NOTIFICATIONS, feature = "Notification rules") }
            item {
                // The action sits under the paragraph, not beside it. Beside it, the notice got a
                // narrow column and wrapped to seven short lines while the button floated in the
                // gap: a sentence set that badly is harder to read than the permission it
                // explains.
                Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                    Text(
                        text = if (accessOn) {
                            stringResource(R.string.rules_access_on)
                        } else {
                            stringResource(R.string.rules_access_off)
                        },
                        style = MaterialTheme.typography.titleMedium,
                    )
                    if (!accessOn) {
                        Text(
                            text = stringResource(R.string.rules_access_off_note),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                        TextButton(
                            onClick = {
                                // Android's own page: the switch that lets this app see
                                // notifications cannot be flipped from inside the app.
                                context.startActivity(
                                    Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")
                                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            },
                            modifier = Modifier.padding(top = 4.dp),
                        ) {
                            Text(stringResource(R.string.rules_access_action))
                        }
                    }
                }
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.rules_mute_mode)) },
                    supportingContent = {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = store.muteMode != RuleStore.MUTE_HIGH,
                                onClick = { store.updateMuteMode(RuleStore.MUTE_DEFAULT) },
                                label = { Text(stringResource(R.string.rules_mute_default)) },
                            )
                            FilterChip(
                                selected = store.muteMode == RuleStore.MUTE_HIGH,
                                onClick = { store.updateMuteMode(RuleStore.MUTE_HIGH) },
                                label = { Text(stringResource(R.string.rules_mute_high)) },
                            )
                        }
                    },
                )
            }

            item {
                // The first rule anyone wants, in one tap: this app, ten minutes, then off.
                ListItem(
                    headlineContent = { Text(stringResource(R.string.rules_quick_mute)) },
                    supportingContent = {
                        Text(
                            stringResource(R.string.rules_quick_mute_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().clickable { showAppPicker = true },
                )
            }

            item { HorizontalDivider() }

            if (store.rules.isEmpty()) {
                item {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.rules_empty)) },
                    )
                }
            }

            items(store.rules, key = { it.id }) { rule ->
                ListItem(
                    headlineContent = { Text(rule.name) },
                    supportingContent = { Text(summary(rule), style = MaterialTheme.typography.bodySmall) },
                    trailingContent = {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            TextButton(onClick = { editing = rule }) {
                                Text(stringResource(R.string.rules_json))
                            }
                            ControlSwitch(
                                checked = rule.isOn(System.currentTimeMillis()),
                                onCheckedChange = { on -> store.setEnabled(rule.id, on) },
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider()
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.rules_activity)) },
                    supportingContent = {
                        Text(
                            if (store.skipped.isEmpty()) {
                                stringResource(R.string.rules_activity_empty)
                            } else {
                                "${store.skipped.size} · ${stringResource(R.string.rules_activity_note)}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    modifier = Modifier.fillMaxWidth().clickable { showActivity = true },
                )
            }

            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.rules_history)) },
                    supportingContent = {
                        Text(
                            if (store.history.isEmpty()) {
                                stringResource(R.string.rules_history_empty)
                            } else {
                                "${store.history.size}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (store.history.isNotEmpty()) {
                item {
                    TextButton(
                        onClick = { showHistory = true },
                        modifier = Modifier.padding(horizontal = 16.dp),
                    ) {
                        Text(stringResource(R.string.rules_history))
                    }
                }
            }
        }
    }

    if (showAppPicker) {
        var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
        LaunchedEffect(Unit) {
            apps = withContext(Dispatchers.IO) { LauncherRepository(context).loadApps() }
        }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            confirmButton = {
                TextButton(onClick = { showAppPicker = false }) {
                    Text(stringResource(R.string.rules_cancel))
                }
            },
            title = { Text(stringResource(R.string.rules_quick_mute)) },
            text = {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    apps.forEach { app ->
                        ListItem(
                            headlineContent = { Text(app.label) },
                            supportingContent = {
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                            },
                            modifier = Modifier.fillMaxWidth().clickable {
                                val now = System.currentTimeMillis()
                                val rule = QuickRules.muteApp(app.packageName, app.label, QuickRules.TEN_MINUTES, now)
                                if (store.rule(rule.id) == null) store.add(rule) else store.update(rule)
                                showAppPicker = false
                            },
                        )
                    }
                }
            },
        )
    }

    editing?.let { rule ->
        RuleEditorDialog(
            rule = rule,
            onDismiss = { editing = null },
            onSave = { updated ->
                store.update(updated)
                editing = null
            },
            onDelete = {
                store.delete(rule.id)
                editing = null
            },
        )
    }

    if (showJson) {
        JsonDialog(
            initial = store.exportJson(),
            schema = store.schema(),
            onDismiss = { showJson = false },
            onImport = { text ->
                store.importText(text).isSuccess
            },
            onCopy = { text ->
                clipboard.setText(AnnotatedString(text))
                copied = true
            },
            copied = copied,
        )
    }

    if (showActivity) {
        val clockFormat = remember { SimpleDateFormat("HH:mm", Locale.getDefault()) }
        AlertDialog(
            onDismissRequest = { showActivity = false },
            confirmButton = {
                TextButton(onClick = { store.clearSkipped(); showActivity = false }) {
                    Text(stringResource(R.string.rules_clear_history))
                }
            },
            dismissButton = {
                TextButton(onClick = { showActivity = false }) {
                    Text(stringResource(R.string.rules_cancel))
                }
            },
            title = { Text(stringResource(R.string.rules_activity)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                ) {
                    store.skipped.forEach { entry ->
                        Text(
                            "${clockFormat.format(Date(entry.at))} · ${entry.ruleName}",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(entry.why, style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    }
                }
            },
        )
    }

    if (showHistory) {
        AlertDialog(
            onDismissRequest = { showHistory = false },
            confirmButton = {
                TextButton(onClick = { store.clearHistory(); showHistory = false }) {
                    Text(stringResource(R.string.rules_clear_history))
                }
            },
            dismissButton = {
                TextButton(onClick = { showHistory = false }) {
                    Text(stringResource(R.string.rules_cancel))
                }
            },
            title = { Text(stringResource(R.string.rules_history)) },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                ) {
                    store.history.forEach { entry ->
                        Text(entry.ruleName, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "${entry.appLabel}: ${entry.title}",
                            style = MaterialTheme.typography.bodySmall,
                        )
                        Text(entry.what, style = MaterialTheme.typography.bodySmall)
                        HorizontalDivider(Modifier.padding(vertical = 6.dp))
                    }
                }
            },
        )
    }
}

/** One line that says what a rule actually holds, in the rule's own values. */
private fun summary(rule: Rule): String {
    val parts = ArrayList<String>()
    val conditions = rule.conditions
    parts += if (conditions.packages.isEmpty()) "every app" else conditions.packages.joinToString(", ")
    conditions.schedule?.let { parts += it.describe() }
    if (conditions.contacts.isNotEmpty()) parts += "from " + conditions.contacts.joinToString(", ")
    conditions.filter?.let { parts += phraseSummary(it) }
    parts += rule.actions.joinToString(", ") { it.type.json }
    return parts.joinToString(" · ")
}

private fun phraseSummary(filter: Filter): String = when (filter) {
    is Filter.Text -> "\"${filter.text}\""
    is Filter.Words -> filter.op.json + "(" + filter.children.joinToString(", ") { phraseSummary(it) } + ")"
}

@Composable
private fun RuleEditorDialog(
    rule: Rule,
    onDismiss: () -> Unit,
    onSave: (Rule) -> Unit,
    onDelete: () -> Unit,
) {
    var name by remember { mutableStateOf(rule.name) }
    var apps by remember { mutableStateOf(rule.conditions.packages.joinToString(", ")) }
    var phrases by remember { mutableStateOf(phrasesOf(rule.conditions.filter)) }
    var contacts by remember { mutableStateOf(rule.conditions.contacts.joinToString(", ")) }
    var hours by remember { mutableStateOf(rule.conditions.schedule?.let { "${TimeWindow.hhmm(it.startMinute)}-${TimeWindow.hhmm(it.endMinute)}" } ?: "") }
    var actions by remember { mutableStateOf(rule.actions.map { it.type }.toSet()) }
    var json by remember { mutableStateOf(RuleJson.ruleTo(rule).toString(2)) }
    var jsonError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val fromJson = runCatching { RuleJson.rulesFrom(json).firstOrNull() }.getOrNull()
                if (fromJson == null) {
                    jsonError = "That is not a rule"
                    return@TextButton
                }
                onSave(
                    fromJson.copy(
                        name = name.ifBlank { fromJson.name },
                        conditions = fromJson.conditions.copy(
                            packages = splitList(apps),
                            contacts = splitList(contacts),
                            filter = phraseFilter(phrases) ?: fromJson.conditions.filter,
                            schedule = TimeWindow.parse(hours) ?: fromJson.conditions.schedule,
                        ),
                        actions = if (actions.isEmpty()) {
                            fromJson.actions
                        } else {
                            actions.map { Action(it) }
                        },
                    ),
                )
            }) {
                Text(stringResource(R.string.rules_save))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onDelete) { Text(stringResource(R.string.rules_delete)) }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.rules_cancel)) }
            }
        },
        title = { Text(rule.name) },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.rules_name)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = apps,
                    onValueChange = { apps = it },
                    label = { Text(stringResource(R.string.rules_apps)) },
                )
                OutlinedTextField(
                    value = phrases,
                    onValueChange = { phrases = it },
                    label = { Text(stringResource(R.string.rules_phrases)) },
                )
                OutlinedTextField(
                    value = contacts,
                    onValueChange = { contacts = it },
                    label = { Text(stringResource(R.string.rules_contacts)) },
                )
                OutlinedTextField(
                    value = hours,
                    onValueChange = { hours = it },
                    label = { Text(stringResource(R.string.rules_schedule)) },
                    singleLine = true,
                )
                Text(stringResource(R.string.rules_actions), style = MaterialTheme.typography.titleSmall)
                Column {
                    ActionType.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { type ->
                                FilterChip(
                                    selected = type in actions,
                                    onClick = {
                                        actions = if (type in actions) actions - type else actions + type
                                    },
                                    label = { Text(type.json, style = MaterialTheme.typography.labelSmall) },
                                )
                            }
                        }
                    }
                }
                OutlinedTextField(
                    value = json,
                    onValueChange = { json = it; jsonError = null },
                    label = { Text(stringResource(R.string.rules_json)) },
                    minLines = 6,
                )
                jsonError?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
    )
}

@Composable
private fun JsonDialog(
    initial: String,
    schema: String,
    copied: Boolean,
    onDismiss: () -> Unit,
    onImport: (String) -> Boolean,
    onCopy: (String) -> Unit,
) {
    var text by remember { mutableStateOf(initial) }
    var error by remember { mutableStateOf<String?>(null) }
    var showSchema by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                if (onImport(text)) onDismiss() else error = "That JSON has no rules in it"
            }) {
                Text(stringResource(R.string.rules_import))
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { onCopy(text) }) {
                    Text(if (copied) "Copied" else stringResource(R.string.rules_export))
                }
                TextButton(onClick = { showSchema = !showSchema }) {
                    Text(stringResource(R.string.rules_schema))
                }
            }
        },
        title = { Text(stringResource(R.string.rules_json)) },
        text = {
            Column(modifier = Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                if (showSchema) {
                    Text(schema, style = MaterialTheme.typography.bodySmall)
                } else {
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it; error = null },
                        minLines = 12,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                }
            }
        },
    )
}

private fun splitList(text: String): List<String> =
    text.split(',').map { it.trim() }.filter { it.isNotEmpty() }

/** The phrases field becomes one "contains all of" group, which is what a comma list means. */
private fun phraseFilter(text: String): Filter? {
    val phrases = splitList(text)
    if (phrases.isEmpty()) return null
    if (phrases.size == 1) return Filter.Text(phrases.first())
    return Filter.Words(MatchOp.AllOf, phrases.map { Filter.Text(it) })
}

private fun phrasesOf(filter: Filter?): String = when (filter) {
    null -> ""
    is Filter.Text -> filter.text
    is Filter.Words -> filter.children.filterIsInstance<Filter.Text>().joinToString(", ") { it.text }
}

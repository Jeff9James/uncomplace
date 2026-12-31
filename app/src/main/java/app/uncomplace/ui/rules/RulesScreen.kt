package app.uncomplace.ui.rules

import app.uncomplace.ui.components.ControlTopBar
import app.uncomplace.ui.components.ControlDialogButton
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.ui.settings.PermissionBanner
import app.uncomplace.permissions.Access
import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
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
import app.uncomplace.rules.Place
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
            ControlTopBar(
                title = stringResource(R.string.rules_title),
                backLabel = stringResource(R.string.back),
                onBack = onBack,
            ) {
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
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(bottom = 24.dp),
        ) {
            item { PermissionBanner(access = Access.NOTIFICATIONS, feature = "Notification rules") }
            // The list opens the way every other band in the app opens.
            item {
                app.uncomplace.ui.panel.PanelSectionStrip(
                    label = "Rules",
                    strong = true,
                    modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                )
            }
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
                        ControlDialogButton(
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
                ControlRow(
                    headline = { Text(stringResource(R.string.rules_mute_mode)) },
                    supporting = {
                        // A choice's name is never cut short: the row scrolls sideways and every
                        // chip keeps its whole label on one line.
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(vertical = 2.dp),
                        ) {
                            ControlChip(
                                label = stringResource(R.string.rules_mute_default),
                                selected = store.muteMode != RuleStore.MUTE_HIGH,
                                onClick = { store.updateMuteMode(RuleStore.MUTE_DEFAULT) },
                            )
                            ControlChip(
                                label = stringResource(R.string.rules_mute_high),
                                selected = store.muteMode == RuleStore.MUTE_HIGH,
                                onClick = { store.updateMuteMode(RuleStore.MUTE_HIGH) },
                            )
                        }
                    },
                )
            }

            item {
                // The first rule anyone wants, in one tap: this app, ten minutes, then off.
                ControlRow(
                    headline = { Text(stringResource(R.string.rules_quick_mute)) },
                    supporting = {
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
                    ControlRow(
                        headline = { Text(stringResource(R.string.rules_empty)) },
                    )
                }
            }

            // Folders, in the order their first rule appears, then the rules with no folder.
            // The field has been written by the model since rules existed and the screen ignored
            // it, so a rule could belong to a folder nobody could see. A folder is a heading over
            // its own rules, not a second screen: the list is short and hiding rules behind a tap
            // would be a worse answer than a line of text.
            val folded = store.rules.groupBy { it.folder.trim() }
            val folderNames = folded.keys.filter { it.isNotEmpty() }
            folderNames.forEach { folder ->
                item(key = "folder_$folder") {
                    app.uncomplace.ui.panel.PanelSectionStrip(
                        label = folder,
                        strong = true,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
                items(folded.getValue(folder), key = { it.id }) { rule -> RuleRow(rule, store, onEdit = { editing = rule }) }
            }
            val loose = folded[""].orEmpty()
            if (loose.isNotEmpty() && folderNames.isNotEmpty()) {
                item(key = "folder_none") {
                    app.uncomplace.ui.panel.PanelSectionStrip(
                        label = "No folder",
                        strong = true,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
            }
            items(loose, key = { it.id }) { rule -> RuleRow(rule, store, onEdit = { editing = rule }) }

            item {
                // BuzzKill keeps its own exports; here every rule write leaves one behind, so a
                // set of rules can be got back after a reinstall or a mistake. This row is the
                // one place a person can see that the backups exist and put one back.
                val backups = remember(store.rules) { store.backups() }
                ControlRow(
                    headline = { Text("Rule backups") },
                    supporting = {
                        Text(
                            text = if (backups.isEmpty()) {
                                "None yet. One is written every time a rule changes."
                            } else {
                                "${backups.size} kept, newest ${backups.last().name}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        if (backups.isNotEmpty()) {
                            TextButton(shape = MaterialTheme.shapes.small, onClick = { store.restore(backups.last()) }) {
                                Text("Restore newest")
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
                HorizontalDivider()
            }

            item {
                ControlRow(
                    headline = { Text(stringResource(R.string.rules_activity)) },
                    supporting = {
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
                ControlRow(
                    headline = { Text(stringResource(R.string.rules_history)) },
                    supporting = {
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
                    ControlDialogButton(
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
        ControlDialogFrame(
            onDismiss = { showAppPicker = false },
            confirmSlot = {
                ControlDialogButton(onClick = { showAppPicker = false }) {
                    Text(stringResource(R.string.rules_cancel))
                }
            },
            title = stringResource(R.string.rules_quick_mute),
            content = {
                Column(modifier = Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    apps.forEach { app ->
                        ControlRow(
                            headline = { Text(app.label) },
                            supporting = {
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
        ControlDialogFrame(
            onDismiss = { showActivity = false },
            confirmSlot = {
                ControlDialogButton(onClick = { store.clearSkipped(); showActivity = false }) {
                    Text(stringResource(R.string.rules_clear_history))
                }
            },
            dismissSlot = {
                ControlDialogButton(onClick = { showActivity = false }) {
                    Text(stringResource(R.string.rules_cancel))
                }
            },
            title = stringResource(R.string.rules_activity),
            content = {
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
        ControlDialogFrame(
            onDismiss = { showHistory = false },
            confirmSlot = {
                ControlDialogButton(onClick = { store.clearHistory(); showHistory = false }) {
                    Text(stringResource(R.string.rules_clear_history))
                }
            },
            dismissSlot = {
                ControlDialogButton(onClick = { showHistory = false }) {
                    Text(stringResource(R.string.rules_cancel))
                }
            },
            title = stringResource(R.string.rules_history),
            content = {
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
    conditions.wifi?.let { parts += "on Wi-Fi $it" }
    conditions.bluetooth?.let { parts += "with $it connected" }
    conditions.place?.let { parts += it.describe() }
    if (conditions.contacts.isNotEmpty()) parts += "from " + conditions.contacts.joinToString(", ")
    conditions.filter?.let { parts += phraseSummary(it) }
    parts += rule.actions.joinToString(", ") { it.type.json }
    return parts.joinToString(" · ")
}

private fun phraseSummary(filter: Filter): String = when (filter) {
    is Filter.Text -> "\"${filter.text}\""
    is Filter.Words -> filter.op.json + "(" + filter.children.joinToString(", ") { phraseSummary(it) } + ")"
}

/** One rule in the list: its name, what it does in a line, its JSON and its switch. */
@Composable
private fun RuleRow(
    rule: app.uncomplace.rules.Rule,
    store: app.uncomplace.rules.RuleStore,
    onEdit: () -> Unit,
) {
    ControlRow(
        headline = { Text(rule.name) },
        supporting = { Text(summary(rule), style = MaterialTheme.typography.bodySmall) },
        trailing = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                ControlDialogButton(onClick = onEdit) {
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
    // The network and place conditions, written the way the other fields are: plain text, empty
    // meaning the rule does not care.
    var wifi by remember { mutableStateOf(rule.conditions.wifi ?: "") }
    var bluetooth by remember { mutableStateOf(rule.conditions.bluetooth ?: "") }
    var place by remember {
        mutableStateOf(
            rule.conditions.place?.let {
                "${it.latitude}, ${it.longitude}, ${it.radiusMetres}"
            } ?: "",
        )
    }
    var placeError by remember { mutableStateOf(false) }
    var actions by remember { mutableStateOf(rule.actions.map { it.type }.toSet()) }
    var json by remember { mutableStateOf(RuleJson.ruleTo(rule).toString(2)) }
    var jsonError by remember { mutableStateOf<String?>(null) }

    ControlDialogFrame(
        onDismiss = onDismiss,
        confirmSlot = {
            ControlDialogButton(onClick = {
                val fromJson = runCatching { RuleJson.rulesFrom(json).firstOrNull() }.getOrNull()
                if (fromJson == null) {
                    jsonError = "That is not a rule"
                    return@ControlDialogButton
                }
                // A place that cannot be read is refused rather than dropped: saving a rule that
                // silently lost its location would leave a rule that fires everywhere.
                val parsedPlace = parsePlace(place)
                if (place.isNotBlank() && parsedPlace == null) {
                    placeError = true
                    return@ControlDialogButton
                }
                onSave(
                    fromJson.copy(
                        name = name.ifBlank { fromJson.name },
                        conditions = fromJson.conditions.copy(
                            packages = splitList(apps),
                            contacts = splitList(contacts),
                            filter = phraseFilter(phrases) ?: fromJson.conditions.filter,
                            schedule = TimeWindow.parse(hours) ?: fromJson.conditions.schedule,
                            wifi = wifi.trim().takeIf { it.isNotEmpty() },
                            bluetooth = bluetooth.trim().takeIf { it.isNotEmpty() },
                            place = parsedPlace,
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
        dismissSlot = {
            Row {
                ControlDialogButton(onClick = onDelete) { Text(stringResource(R.string.rules_delete)) }
                ControlDialogButton(onClick = onDismiss) { Text(stringResource(R.string.rules_cancel)) }
            }
        },
        title = rule.name,
        content = {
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
                OutlinedTextField(
                    value = wifi,
                    onValueChange = { wifi = it },
                    label = { Text(stringResource(R.string.rules_wifi)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = bluetooth,
                    onValueChange = { bluetooth = it },
                    label = { Text(stringResource(R.string.rules_bluetooth)) },
                    singleLine = true,
                )
                OutlinedTextField(
                    value = place,
                    onValueChange = {
                        place = it
                        placeError = false
                    },
                    label = { Text(stringResource(R.string.rules_place)) },
                    isError = placeError,
                    supportingText = if (placeError) {
                        { Text(stringResource(R.string.rules_place_bad)) }
                    } else {
                        null
                    },
                    singleLine = true,
                )
                Text(stringResource(R.string.rules_actions), style = MaterialTheme.typography.titleSmall)
                Column {
                    ActionType.entries.chunked(3).forEach { row ->
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            row.forEach { type ->
                                ControlChip(
                label = type.json,
                selected = type in actions,
                onClick = {
                                        actions = if (type in actions) actions - type else actions + type
                                    },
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

    ControlDialogFrame(
        onDismiss = onDismiss,
        confirmSlot = {
            ControlDialogButton(onClick = {
                if (onImport(text)) onDismiss() else error = "That JSON has no rules in it"
            }) {
                Text(stringResource(R.string.rules_import))
            }
        },
        dismissSlot = {
            Row {
                ControlDialogButton(onClick = { onCopy(text) }) {
                    Text(if (copied) "Copied" else stringResource(R.string.rules_export))
                }
                ControlDialogButton(onClick = { showSchema = !showSchema }) {
                    Text(stringResource(R.string.rules_schema))
                }
            }
        },
        title = stringResource(R.string.rules_json),
        content = {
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

/** "18.9220, 72.8347, 150" into a place. Null when it cannot be read. */
private fun parsePlace(text: String): Place? {
    if (text.isBlank()) return null
    val pieces = text.split(',').map { it.trim() }
    if (pieces.size < 2) return null
    val latitude = pieces[0].toDoubleOrNull() ?: return null
    val longitude = pieces[1].toDoubleOrNull() ?: return null
    if (latitude !in -90.0..90.0 || longitude !in -180.0..180.0) return null
    val radius = pieces.getOrNull(2)?.toIntOrNull() ?: 150
    if (radius <= 0) return null
    return Place(latitude = latitude, longitude = longitude, radiusMetres = radius)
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

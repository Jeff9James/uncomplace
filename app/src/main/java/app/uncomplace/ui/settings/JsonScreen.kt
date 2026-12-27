package app.uncomplace.ui.settings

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
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.DialogAction
import app.uncomplace.json.Capability
import app.uncomplace.json.JsonItem
import app.uncomplace.json.JsonModel
import app.uncomplace.json.JsonResult
import app.uncomplace.json.JsonStore
import app.uncomplace.json.JsonDocs

/**
 * The way in for a document.
 *
 * Every JSON feature in this app was reachable only from a model's imagination until now: the
 * strings for this page existed and nothing referenced them, so there was no screen on which a
 * person could paste one. This is that screen, and it does the four things the feature needs and
 * nothing else. Paste a document. Check it, which reads it exactly the way the launcher will.
 * Add it, which keeps the document as pasted and lists it below. And remove it, with one undo step
 * for the last change, because a library that can only grow is a library nobody tries anything in.
 *
 * A document that will not read says what is wrong in one line rather than failing quietly: the
 * first error's own text, which already names the field it is about.
 */
@Composable
fun JsonScreen(onBack: () -> Unit, initialPaste: String? = null) {
    val context = LocalContext.current
    val store = remember { JsonStore(context) }
    // A document handed in by the caller is the field's first value, not something written into
    // it after the first frame. The first attempt did it in a LaunchedEffect, and on 0.9.190 the
    // page came up with its header and footer drawn and its body empty on every launch through
    // that route: a state write during the first composition of this page is not worth the risk
    // when the same thing can be the initial value and nothing has to run at all.
    var pasted by remember { mutableStateOf(initialPaste ?: "") }
    android.util.Log.i("uncomplace", "json field initial length=" + pasted.length)
    var result by remember { mutableStateOf<JsonResult?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    val noLongerReads = stringResource(R.string.json_no_longer_reads)
    // A document that declares capabilities is asked about, once, here. The store could always
    // hold a grant and nothing ever wrote one, so a pasted app that asked for app.state got
    // nothing, silently, and its own screen simply refused. The answer is stored with the app.
    var pendingGrants by remember { mutableStateOf<List<Capability>>(emptyList()) }
    var pendingApp by remember { mutableStateOf<JsonModel.App?>(null) }

    LazyColumn(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("json_page"),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = 8.dp,
            bottom = 32.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        item {
            Text(
                text = stringResource(R.string.json_intro),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        item {
            OutlinedTextField(
                value = pasted,
                onValueChange = {
                    pasted = it
                    // The verdict belongs to the text that was checked, not to the next thing
                    // typed: a stale "Valid." over a changed document is a lie about it.
                    result = null
                    notice = null
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 140.dp, max = 280.dp)
                    .testTag("json_paste_field"),
                textStyle = MaterialTheme.typography.bodySmall,
                label = { Text(stringResource(R.string.json_paste)) },
                // Not a document. The placeholder used to be a real Habits header, and a person
                // tapping the empty field to paste saw it fill with someone else's document and
                // read it as a stored draft. A placeholder says what to do here; an example
                // belongs in the note below, where it cannot be mistaken for content.
                placeholder = { Text(stringResource(R.string.json_paste_here)) },
            )
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(
                    onClick = {
                        result = if (pasted.isBlank()) {
                            null
                        } else {
                            JsonDocs.validate(pasted)
                        }
                        notice = null
                    },
                    modifier = Modifier.testTag("json_check"),
                ) { Text(stringResource(R.string.theme_validate)) }

                TextButton(
                    onClick = {
                        val check = JsonDocs.validate(pasted)
                        result = check
                        val model = check.model
                        if (!check.ok || model == null) {
                            // One line, the first thing wrong, and nothing else. A screen that
                            // prints twelve errors at a person who pasted one document is a
                            // screen they stop reading.
                            notice = check.errors.firstOrNull()?.render() ?: noLongerReads
                            return@TextButton
                        }
                        store.put(
                            JsonItem(
                                id = model.id,
                                name = model.name,
                                kind = model.kind,
                                json = pasted,
                            ),
                            label = "Added ${model.name}",
                        )
                        notice = context.getString(R.string.json_added, model.name)
                        pasted = ""
                        result = null
                        if (model is JsonModel.App) {
                            val asking = model.capabilities.filterNot {
                                it.id in store.granted(model.id)
                            }
                            if (asking.isNotEmpty()) {
                                pendingApp = model
                                pendingGrants = asking
                            }
                        }
                    },
                    enabled = pasted.isNotBlank(),
                    modifier = Modifier.testTag("json_add"),
                ) { Text(stringResource(R.string.json_add)) }
            }
        }

        // The verdict, and the one line that says what is wrong.
        val verdict = result
        if (verdict != null || notice != null) {
            item {
                Column(modifier = Modifier.fillMaxWidth().testTag("json_verdict")) {
                    if (verdict != null) {
                        Text(
                            text = verdict.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        // Every problem, with its path and its reason, under the count. The count
                        // alone told a person their document was bad and gave them nothing to fix:
                        // "1 problem." with nothing under it is the same refusal as a prompt that
                        // says no. A warning is listed too, and not only the first one, because a
                        // document with three notes was showing one of them.
                        verdict.errors.forEach { issue ->
                            Text(
                                text = "\u00b7 " + issue.render(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                            )
                        }
                        verdict.warnings.forEach { issue ->
                            Text(
                                text = "\u00b7 " + issue.render(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(start = 12.dp, top = 2.dp),
                            )
                        }
                    }
                    notice?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.json_note),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (store.items.isNotEmpty()) {
            item {
                Text(
                    text = stringResource(R.string.json_installed),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }
            items(store.items, key = { it.key() }) { item ->
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                )
                ListItem(
                    headlineContent = { Text(item.name) },
                    supportingContent = { Text(item.kind.title) },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Switch(
                                checked = item.enabled,
                                onCheckedChange = { on -> store.setEnabled(item, on) },
                                modifier = Modifier.testTag("json_switch_${item.key()}"),
                            )
                            TextButton(onClick = { store.remove(item) }) {
                                Text(stringResource(R.string.json_remove))
                            }
                        }
                    },
                )
            }
        }

        if (store.canUndo()) {
            item {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                )
                ListItem(
                    headlineContent = { Text(stringResource(R.string.json_undo_row)) },
                    supportingContent = store.undoLabel?.let { { Text(it) } },
                    trailingContent = {
                        TextButton(
                            onClick = {
                                if (store.undo()) {
                                    notice = null
                                }
                            },
                            modifier = Modifier.testTag("json_undo"),
                        ) { Text(stringResource(R.string.json_undo)) }
                    },
                )
            }
        }
    }

    // The ask sits inside the page's own composable: a dialog declared after the page's closing
    // brace is a top-level statement, which does not compile.
    pendingApp?.let { app ->
        ControlDialogFrame(
            title = "${app.name} asks for",
            onDismiss = { pendingApp = null; pendingGrants = emptyList(); pasted = "" },
            confirm = DialogAction("Allow these") {
                pendingGrants.forEach { store.grant(app.id, it) }
                // The page says what it just recorded. Without this the same sentence came up
                // whether the answer was Allow or Not now, and only the app's own screen knew.
                notice = "Added ${app.name}. It may " +
                    pendingGrants.joinToString(", ") { it.title.lowercase() } + "."
                pendingApp = null
                pendingGrants = emptyList()
                pasted = ""
            },
            dismiss = DialogAction("Not now") {
                notice = "Added ${app.name}. Nothing was granted, so its capability is refused."
                pendingApp = null
                pendingGrants = emptyList()
                pasted = ""
            },
        ) {
            pendingGrants.forEach { capability ->
                Text(
                    text = capability.title,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = capability.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Nothing is granted until you say so, and the app says what it holds on " +
                    "its own screen.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }

}

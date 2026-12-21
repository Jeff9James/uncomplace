package app.uncomplace.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.uncomplace.capsule.CapsuleAction
import app.uncomplace.capsule.CapsuleTarget
import app.uncomplace.capsule.CapsuleTargets

/**
 * The three actions that point at something, and the picker each one needs.
 *
 * A gesture is only as useful as its target, so the target is chosen at the moment the action is:
 * picking "Open an app" and then having to find a second screen to say which app is the thing that
 * makes a gesture feel unfinished.
 */
/**
 * Whether choosing this action needs a target picked as well, which is the moment the picker opens.
 */
fun CapsuleAction.takesTarget(): Boolean =
    this == CapsuleAction.OpenApp ||
        this == CapsuleAction.Call ||
        this == CapsuleAction.OpenWebsite

@Composable
fun CapsuleTargetEditor(
    action: CapsuleAction,
    targets: CapsuleTargets,
    onDismiss: () -> Unit,
) {
    when (action) {
        CapsuleAction.OpenApp -> AppPicker(action, targets, onDismiss)
        CapsuleAction.Call -> ContactPicker(action, targets, onDismiss)
        CapsuleAction.OpenWebsite -> WebsitePicker(action, targets, onDismiss)
        else -> Unit
    }
}

/** What the three targets are now, so the page can show them without opening a picker. */
@Composable
fun CapsuleTargetSection(targets: CapsuleTargets, onEdit: (CapsuleAction) -> Unit) {
    listOf(CapsuleAction.OpenApp, CapsuleAction.Call, CapsuleAction.OpenWebsite)
        .forEach { action ->
            val target = targets.targetFor(action)
            ListItem(
                supportingContent = {
                    Text(
                        text = if (target.isSet) target.label.ifBlank { target.value } else "Not chosen",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailingContent = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (target.isSet) {
                            TextButton(onClick = { targets.clearTarget(action) }) {
                                Text("Clear")
                            }
                        }
                        TextButton(onClick = { onEdit(action) }) { Text("Choose") }
                    }
                },
            ) {
                Text(action.label, style = MaterialTheme.typography.bodyLarge)
            }
        }
}

@Composable
private fun AppPicker(action: CapsuleAction, targets: CapsuleTargets, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val apps = remember { appsToChoose(context) }
    var query by remember { mutableStateOf("") }
    val shown = apps.filter { query.isBlank() || it.label.contains(query, ignoreCase = true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open an app") },
        text = {
            Column {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                LazyColumn(modifier = Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.packageName }) { app ->
                        ListItem(
                            headlineContent = { Text(app.label) },
                            supportingContent = {
                                Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                            },
                            modifier = Modifier.clickable {
                                targets.setTarget(action, CapsuleTarget(app.packageName, app.label))
                                onDismiss()
                            },
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun WebsitePicker(action: CapsuleAction, targets: CapsuleTargets, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(targets.targetFor(action).value) }
    val normalised = CapsuleTargets.normaliseUrl(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Open a website") },
        text = {
            Column {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Address") },
                    singleLine = true,
                    isError = text.isNotBlank() && normalised == null,
                    supportingText = {
                        Text(
                            if (normalised == null) {
                                "Something a browser can open, like example.com"
                            } else {
                                normalised
                            },
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = normalised != null,
                onClick = {
                    val url = normalised ?: return@TextButton
                    targets.setTarget(action, CapsuleTarget(url, url))
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
private fun ContactPicker(action: CapsuleAction, targets: CapsuleTargets, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val current = targets.targetFor(action)
    var typed by remember { mutableStateOf(current.value) }

    // Direct calling is one permission more than dialling, so it is asked for only once a contact
    // has actually been chosen.
    val askCall = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    val pick = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val uri = result.data?.data
        val read = uri?.let { readContact(context, it) }
        if (read != null) {
            targets.setTarget(action, read)
            askCall.launch(Manifest.permission.CALL_PHONE)
            onDismiss()
        }
    }

    val askContacts = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (granted) {
            val intent = Intent(
                Intent.ACTION_PICK,
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            )
            pick.launch(intent)
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Call a contact") },
        text = {
            Column {
                ListItem(
                    headlineContent = { Text("Choose from contacts") },
                    supportingContent = {
                        Text(
                            "Opens the phone's own picker and keeps the number, not the address book.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    modifier = Modifier.clickable {
                        askContacts.launch(Manifest.permission.READ_CONTACTS)
                    },
                )
                OutlinedTextField(
                    value = typed,
                    onValueChange = { typed = it },
                    label = { Text("Or a number") },
                    singleLine = true,
                    supportingText = { Text(if (current.isSet) current.label else "Saved as typed") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(
                enabled = CapsuleTargets.cleanNumber(typed) != null,
                onClick = {
                    val number = CapsuleTargets.cleanNumber(typed) ?: return@TextButton
                    targets.setTarget(action, CapsuleTarget(number, current.label.ifBlank { number }))
                    askCall.launch(Manifest.permission.CALL_PHONE)
                    onDismiss()
                },
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

private data class AppChoice(val packageName: String, val label: String)

/** Every launchable activity on the phone, one row per app, in the order a person looks for it. */
private fun appsToChoose(context: Context): List<AppChoice> {
    val manager = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    return runCatching {
        manager.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val packageName = info.activityInfo?.packageName ?: return@mapNotNull null
                AppChoice(packageName, info.loadLabel(manager).toString())
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }.getOrDefault(emptyList())
}

/** The one contact the person picked, read once and kept as a number and a name. */
private fun readContact(context: Context, uri: Uri): CapsuleTarget? = runCatching {
    val projection = arrayOf(
        ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
        ContactsContract.CommonDataKinds.Phone.NUMBER,
    )
    context.contentResolver.query(uri, projection, null, null, null)?.use { cursor ->
        if (!cursor.moveToFirst()) return@use null
        val name = cursor.getString(0).orEmpty()
        val number = cursor.getString(1).orEmpty()
        val cleaned = CapsuleTargets.cleanNumber(number) ?: return@use null
        CapsuleTarget(cleaned, name.ifBlank { cleaned })
    }
}.getOrNull()

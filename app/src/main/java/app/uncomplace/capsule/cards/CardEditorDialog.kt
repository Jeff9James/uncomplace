package app.uncomplace.capsule.cards

import android.Manifest
import android.app.Activity
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.provider.ContactsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.Collator

/**
 * The editor behind one card. It holds a [CardDraft] and nothing else: the draft is what knows
 * whether the card can be saved, and the page above it is what writes the card down.
 *
 * The app picker is a second dialog rather than a field, because the thing a shortcut points at is
 * a package name and nobody knows one of those by heart.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardEditorDialog(
    initial: CardDraft,
    onDismiss: () -> Unit,
    onSave: (CardDraft) -> Unit,
) {
    val context = LocalContext.current
    var draft by remember(initial) { mutableStateOf(initial) }
    var picking by remember { mutableStateOf(false) }
    val problem = draft.problem()
    val kind = CardKinds.find(draft.kind)

    AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = onDismiss,
        title = { Text(if (initial.id == null) "New card" else "Edit card") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Text("What it does", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                ) {
                    CardKinds.all().forEach { option ->
                        FilterChip(
                            selected = draft.kind == option.id,
                            onClick = { draft = draft.copy(kind = option.id) },
                            label = { Text(option.label) },
                        )
                    }
                }
                if (kind != null) {
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = kind.blurb,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = draft.title,
                    onValueChange = { draft = draft.copy(title = it) },
                    label = { Text("Name on the card") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = draft.note,
                    onValueChange = { draft = draft.copy(note = it) },
                    label = { Text("Line under the name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )

                val entry = kind?.targetEntry
                if (kind?.needsTarget == true && entry != null) {
                    Spacer(Modifier.height(12.dp))
                    when (entry) {
                        CardTargetEntry.AppOrWeb -> {
                            Text("Opens", style = MaterialTheme.typography.labelLarge)
                            Spacer(Modifier.height(6.dp))
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                            ) {
                                CardTargetType.entries.forEach { option ->
                                    FilterChip(
                                        selected = draft.targetType == option,
                                        onClick = { draft = draft.copy(targetType = option) },
                                        label = { Text(option.label) },
                                    )
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            when (draft.targetType) {
                                CardTargetType.App -> {
                                    val label = remember(draft.target) {
                                        appLabel(context, draft.target)
                                    }
                                    FilledTonalButton(
                                        onClick = { picking = true },
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(if (label.isBlank()) "Pick an app" else label)
                                    }
                                }
                                CardTargetType.Web -> OutlinedTextField(
                                    value = draft.target,
                                    onValueChange = { draft = draft.copy(target = it) },
                                    label = { Text("Address") },
                                    placeholder = { Text("example.com") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                        is CardTargetEntry.Field -> OutlinedTextField(
                            value = draft.target,
                            onValueChange = { draft = draft.copy(target = it) },
                            label = { Text(entry.label) },
                            placeholder = { if (entry.hint.isNotBlank()) Text(entry.hint) },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = entry.input.keyboardType(),
                            ),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        is CardTargetEntry.Contact -> {
                            val picker = rememberLauncherForActivityResult(
                                ActivityResultContracts.StartActivityForResult(),
                            ) { result ->
                                val contact = ContactPicking.read(context, result.data?.data)
                                if (result.resultCode == Activity.RESULT_OK && contact != null) {
                                    draft = draft.copy(
                                        target = contact.second,
                                        title = draft.title.ifBlank { contact.first },
                                    )
                                }
                            }
                            val permission = rememberLauncherForActivityResult(
                                ActivityResultContracts.RequestPermission(),
                            ) { granted ->
                                if (granted) picker.launch(ContactPicking.pickIntent())
                            }
                            FilledTonalButton(
                                onClick = {
                                    val granted = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.READ_CONTACTS,
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (granted) {
                                        picker.launch(ContactPicking.pickIntent())
                                    } else {
                                        permission.launch(Manifest.permission.READ_CONTACTS)
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (draft.target.isBlank()) {
                                        "Pick a contact"
                                    } else {
                                        "Pick someone else"
                                    },
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = draft.target,
                                onValueChange = { draft = draft.copy(target = it) },
                                label = { Text("Number") },
                                placeholder = { Text("Or type it") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        is CardTargetEntry.Widget -> {
                            var pendingBind by remember {
                                mutableStateOf<Pair<Int, ComponentName>?>(null)
                            }
                            val chooser = rememberLauncherForActivityResult(
                                ActivityResultContracts.StartActivityForResult(),
                            ) { result ->
                                val data = result.data
                                if (result.resultCode == Activity.RESULT_OK && data != null) {
                                    val id = data.getIntExtra(
                                        AppWidgetManager.EXTRA_APPWIDGET_ID,
                                        -1,
                                    )
                                    val provider = IntentCompat.getParcelableExtra(
                                        data,
                                        AppWidgetManager.EXTRA_APPWIDGET_PROVIDER,
                                        ComponentName::class.java,
                                    )
                                    if (id >= 0 && provider != null) {
                                        // Back from the picker, a launcher may bind on its own.
                                        // When it may not, the system asks and this comes back a
                                        // second time with the answer.
                                        if (pendingBind == null &&
                                            !CapsuleWidgets.bind(context, id, provider)
                                        ) {
                                            pendingBind = id to provider
                                        } else {
                                            pendingBind = null
                                            draft = draft.copy(
                                                target = id.toString(),
                                                title = draft.title.ifBlank {
                                                    CapsuleWidgets.labelOf(context, provider)
                                                },
                                            )
                                        }
                                    } else {
                                        pendingBind = null
                                    }
                                } else {
                                    pendingBind = null
                                }
                            }
                            LaunchedEffect(pendingBind) {
                                val waiting = pendingBind ?: return@LaunchedEffect
                                chooser.launch(
                                    CapsuleWidgets.bindIntent(waiting.first, waiting.second),
                                )
                            }
                            FilledTonalButton(
                                onClick = {
                                    val id = CapsuleWidgets.allocate(context)
                                    if (id >= 0) chooser.launch(CapsuleWidgets.pickIntent(id))
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    if (draft.target.isBlank()) {
                                        "Pick a widget"
                                    } else {
                                        "Pick another widget"
                                    },
                                )
                            }
                            if (draft.target.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    text = "Widget ${draft.target} belongs to the capsule.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(12.dp))
                Text("Width", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardWidth.entries.forEach { option ->
                        FilterChip(
                            selected = draft.width == option,
                            onClick = { draft = draft.copy(width = option) },
                            label = { Text(option.label) },
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Look", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    CardStyle.entries.forEach { option ->
                        FilterChip(
                            selected = draft.style == option,
                            onClick = { draft = draft.copy(style = option) },
                            label = { Text(option.label) },
                        )
                    }
                }

                if (problem != null) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = problem.message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(draft) },
                enabled = problem == null,
            ) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )

    if (picking) {
        AppPickerDialog(
            onPick = { packageName, label ->
                draft = draft.copy(
                    target = packageName,
                    title = draft.title.ifBlank { label },
                )
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

/** Every app that has a launcher entry, by label, so the picker reads like the app drawer. */
@Composable
private fun AppPickerDialog(
    onPick: (String, String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) { LaunchableApps.load(context) }
    }

    AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = onDismiss,
        title = { Text("Pick an app") },
        text = {
            LazyColumn(modifier = Modifier.heightIn(max = 360.dp)) {
                items(apps) { app ->
                    ListItem(
                        headlineContent = { Text(app.second) },
                        supportingContent = {
                            Text(
                                text = app.first,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        modifier = Modifier.clickable { onPick(app.first, app.second) },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        },
    )
}

/**
 * The keyboard a target field asks for. The kind says what it wants in the model's own words; this
 * is the one place that turns that into a Compose type.
 */
private fun CardTargetInput.keyboardType(): KeyboardType = when (this) {
    CardTargetInput.Text -> KeyboardType.Text
    CardTargetInput.Number -> KeyboardType.Number
    CardTargetInput.Phone -> KeyboardType.Phone
}

/** The name a person knows an app by, or the package name when it cannot be read. */
private fun appLabel(context: Context, packageName: String): String {
    if (packageName.isBlank()) return ""
    return runCatching {
        val manager = context.packageManager
        manager.getApplicationLabel(manager.getApplicationInfo(packageName, 0)).toString()
    }.getOrDefault(packageName)
}

/**
 * The phone's own contact picker, and the name and number behind the row it returns.
 *
 * Reading the row needs READ_CONTACTS, which is asked for the first time the button is pressed
 * and only then. The number can always be typed instead, so a refused permission costs a
 * convenience rather than the feature.
 */
internal object ContactPicking {

    fun pickIntent(): Intent = Intent(
        Intent.ACTION_PICK,
        ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
    )

    fun read(context: Context, uri: Uri?): Pair<String, String>? {
        if (uri == null) return null
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(
                    ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                    ContactsContract.CommonDataKinds.Phone.NUMBER,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                if (!cursor.moveToFirst()) {
                    null
                } else {
                    val name = cursor.getString(0).orEmpty()
                    val number = cursor.getString(1).orEmpty()
                    if (number.isBlank()) null else name to number
                }
            }
        }.getOrNull()
    }
}

/** The launchable apps on this device, package and label, alphabetically. */
internal object LaunchableApps {

    fun load(context: Context): List<Pair<String, String>> {
        val service = context.getSystemService(LauncherApps::class.java) ?: return emptyList()
        val collator = Collator.getInstance()
        return runCatching {
            service.getActivityList(null, Process.myUserHandle())
                .map { activity ->
                    val packageName = activity.componentName.packageName
                    packageName to (activity.label ?: packageName).toString().trim()
                }
                .distinctBy { it.first }
                .filterNot { it.first == context.packageName }
                .sortedWith { first, second -> collator.compare(first.second, second.second) }
        }.getOrDefault(emptyList())
    }
}

package app.uncomplace.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import app.uncomplace.R
import app.uncomplace.permissions.Access
import app.uncomplace.ui.panel.PanelSectionStrip
import app.uncomplace.ui.settings.rememberAccessGranted
import app.uncomplace.capsule.CapsuleAction
import app.uncomplace.capsule.CapsuleAppRules
import app.uncomplace.capsule.CapsuleForeground
import app.uncomplace.capsule.CapsuleGesture
import app.uncomplace.capsule.CapsuleMenu
import app.uncomplace.capsule.CapsuleMenuStore
import app.uncomplace.capsule.MenuApp
import app.uncomplace.capsule.MenuEntry
import app.uncomplace.capsule.CapsuleRuntime
import app.uncomplace.capsule.CapsuleService
import app.uncomplace.capsule.CapsuleSettings
import app.uncomplace.capsule.eq.EqualizerRuntime
import app.uncomplace.capsule.eq.EqualizerStyle
import app.uncomplace.capsule.eq.VisualizerFeed
import app.uncomplace.capsule.CapsuleRules
import app.uncomplace.capsule.CapsuleShape
import app.uncomplace.capsule.CapsuleSystem
import app.uncomplace.capsule.CapsuleTargets
import app.uncomplace.capsule.CapsuleSize
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.LauncherRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlin.math.roundToInt
import kotlinx.coroutines.withContext

/**
 * The capsule's own page. The three permissions it needs are listed with their real state, because
 * a capsule that silently does nothing is worse than one that says what it is missing.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CapsuleScreen(
    settings: CapsuleSettings,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    var editingGesture by remember { mutableStateOf<CapsuleGesture?>(null) }
    var editingApp by remember { mutableStateOf<String?>(null) }
    var editingTarget by remember { mutableStateOf<CapsuleAction?>(null) }
    val targets = remember { CapsuleTargets(context) }
    val menu = remember { CapsuleMenuStore.of(context) }
    var installed by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }
    var pickingApps by remember { mutableStateOf(false) }
    var makingFolder by remember { mutableStateOf(false) }

    // The app list is read off the main thread once; a launcher that blocks the frame it opens
    // a settings page on is the same bug as one that blocks the home screen.
    LaunchedEffect(Unit) {
        installed = withContext(Dispatchers.IO) { LauncherRepository(context).loadApps() }
    }
    val equalizer = remember(context) { EqualizerRuntime.settings(context) }
    var audioGranted by remember { mutableStateOf(VisualizerFeed.canCapture(context)) }
    val audio = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> audioGranted = granted }

    // The grants are made in Settings, outside this app, so every row re-reads its own answer
    // when this page comes back to the front. It used to be a one second loop that incremented a
    // value nothing read, so no row ever recomposed and the page kept the answer it opened with.
    val overlayGranted = rememberAccessGranted(Access.OVERLAY)
    val listenerGranted = rememberAccessGranted(Access.NOTIFICATIONS)
    val writeSettingsGranted = rememberAccessGranted(Access.MODIFY_SETTINGS)
    val accessibilityGranted = rememberAccessGranted(Access.ACCESSIBILITY)
    val usageGranted = rememberAccessGranted(Access.USAGE)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Dynamic Island") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = stringResourceBack(),
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            ListItem(
                supportingContent = {
                    Text(
                        text = "A pill around the camera cutout that opens into a card: music, " +
                            "timers, calls, downloads, messages and charging, from a service that " +
                            "keeps running over any app.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = settings.enabled,
                        onCheckedChange = { wanted ->
                            if (!wanted) {
                                settings.updateEnabled(false)
                                CapsuleService.stop(context)
                            } else if (!overlayGranted) {
                                openOverlayGrant(context)
                            } else {
                                settings.updateEnabled(true)
                                CapsuleService.start(context)
                            }
                        },
                    )
                },
            ) {
                Text("Dynamic Island", style = MaterialTheme.typography.bodyLarge)
            }

            Header("Permissions")
            PermissionRow(
                label = "Draw over other apps",
                note = "The capsule is an overlay, so it needs this to be drawn at all.",
                granted = overlayGranted,
                action = "Grant",
                onAction = { openOverlayGrant(context) },
            )
            PermissionRow(
                label = "Notification access",
                note = "What tells the capsule a download, a timer, a call or a track is running. " +
                    "Without it the capsule shows charging only.",
                granted = listenerGranted,
                action = "Grant",
                onAction = {
                    context.startActivity(
                        Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
            )
            PermissionRow(
                label = "Modify system settings",
                note = "Only needed for the brightness gestures.",
                granted = writeSettingsGranted,
                action = "Grant",
                onAction = {
                    context.startActivity(
                        Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS)
                            .setData(Uri.parse("package:${context.packageName}"))
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                },
            )

            PermissionRow(
                label = "Accessibility service",
                note = "Back, recent apps and locking the screen go through it. Home works without it.",
                granted = accessibilityGranted,
                action = "Grant",
                onAction = { CapsuleSystem.openAccessibilitySettings(context) },
            )

            // What the display actually reports, in dp, so a screenshot answers "why is it there"
            // without a cable. This is the number the capsule is drawn from.
            val cutout = CapsuleRuntime.cutout
            val cutoutDensity = LocalDensity.current.density
            Text(
                text = if (cutout.isEmpty) {
                    "This display reports no camera cutout, so the capsule sits below the status bar."
                } else {
                    "Camera cutout: ${(cutout.widthPx / cutoutDensity).roundToInt()} × " +
                        "${(cutout.heightPx / cutoutDensity).roundToInt()} dp, top edge at " +
                        "${(cutout.top / cutoutDensity).roundToInt()} dp. At Position 0 the " +
                        "capsule's top edge is that same line."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            )

            Header("Shape")
            Chips(
                options = CapsuleShape.entries.map { it.id to it.label },
                selected = settings.shape.id,
                onSelect = { id ->
                    settings.updateShape(CapsuleShape.fromId(id))
                    CapsuleRuntime.layoutRefresh?.invoke()
                },
            )

            Header("Size")
            Chips(
                options = CapsuleSize.entries.map { it.id to it.label },
                selected = settings.size.id,
                onSelect = { id ->
                    settings.updateSize(CapsuleSize.fromId(id))
                    CapsuleRuntime.layoutRefresh?.invoke()
                },
            )

            Header("Position")
            SliderRow(
                label = "Across",
                value = settings.offsetXDp,
                onChange = {
                    settings.updateOffsetXDp(it)
                    CapsuleRuntime.layoutRefresh?.invoke()
                },
            )
            SliderRow(
                label = "Down from the cutout",
                value = settings.offsetYDp,
                onChange = {
                    settings.updateOffsetYDp(it)
                    CapsuleRuntime.layoutRefresh?.invoke()
                },
            )

            Header("What it shows")
            ToggleRow("Music", settings.showMusic, settings::updateShowMusic)
            ToggleRow("Timers", settings.showTimers, settings::updateShowTimers)
            ToggleRow("Calls", settings.showCalls, settings::updateShowCalls)
            ToggleRow("Downloads", settings.showDownloads, settings::updateShowDownloads)
            ToggleRow("Messages", settings.showMessages, settings::updateShowMessages)
            ToggleRow("Charging", settings.showCharging, settings::updateShowCharging)

            Header("What the actions point at")
            CapsuleTargetSection(targets) { editingTarget = it }

            Header("Gestures")
            CapsuleGesture.entries.forEach { gesture ->
                ListItem(
                    supportingContent = {
                        val action = settings.actionFor(gesture)
                        Text(
                            text = if (action.needs.label.isEmpty()) {
                                action.label
                            } else {
                                "${action.label} · ${action.needs.label}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { editingGesture = gesture }) { Text("Change") }
                    },
                ) {
                    Text(gesture.label, style = MaterialTheme.typography.bodyLarge)
                }
            }

            // Layout, animation, vibration and the mirror: four sections in their own file, so
            // this page gained one line rather than a second copy of itself.
            CapsuleLookSections(settings)

            Header("In other apps")
            PermissionRow(
                label = "See which app is in front",
                note = "Android calls this usage access. It is how the capsule knows which app you " +
                    "are in, so it can hide itself in the ones you choose.",
                granted = usageGranted,
                action = "Grant",
                onAction = { context.startActivity(CapsuleForeground.grantIntent()) },
            )
            if (usageGranted) {
                val rules = remember { CapsuleAppRules(context) }
                launchableApps(context).forEach { (label, packageName) ->
                    val rule = rules.ruleFor(packageName)
                    ListItem(
                        supportingContent = {
                            Text(
                                text = if (rule?.gestures.isNullOrEmpty()) {
                                    "Its gestures are the same as everywhere else"
                                } else {
                                    "${rule.gestures.size} of its own gestures"
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                TextButton(shape = MaterialTheme.shapes.small, onClick = { editingApp = packageName }) {
                                    Text("Gestures")
                                }
                                Switch(
                                    checked = rule?.hidden == true,
                                    onCheckedChange = { hidden ->
                                        rules.setHidden(packageName, hidden)
                                    },
                                )
                            }
                        },
                    ) {
                        Text(label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
            Header("Notch menu")
            ListItem(
                supportingContent = {
                    Text(
                        text = "The favourite apps that drop from the cutout. Swipe down on the " +
                            "capsule, or map any gesture to \"Open the notch menu\".",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
            ) {
                Text("Favourite apps", style = MaterialTheme.typography.bodyLarge)
            }
            menu.entries.forEach { entry ->
                ListItem(
                    supportingContent = {
                        Text(
                            text = when (entry) {
                                is MenuEntry.App -> "App"
                                is MenuEntry.Folder -> "Folder · ${entry.apps.size} apps"
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        IconButton(onClick = { menu.remove(entry.id) }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = "Remove from the menu",
                            )
                        }
                    },
                ) {
                    Text(
                        text = when (entry) {
                            is MenuEntry.App -> entry.app.label
                            is MenuEntry.Folder -> entry.name
                        },
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                FilledTonalButton(shape = MaterialTheme.shapes.small, onClick = { pickingApps = true },
                    enabled = !menu.isFull,
                ) { Text("Add apps") }
                TextButton(shape = MaterialTheme.shapes.small, onClick = { makingFolder = true }) { Text("New folder") }
            }

            Header("Charging ring")
            ListItem(
                supportingContent = {
                    Text(
                        text = "A ring around the cutout that fills as the battery charges. It is " +
                            "only drawn while the phone is charging.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailingContent = {
                    Switch(
                        checked = settings.showHalo,
                        onCheckedChange = settings::updateShowHalo,
                    )
                },
            ) {
                Text("Living Halo", style = MaterialTheme.typography.bodyLarge)
            }

            HorizontalDivider()
            Header("Equalizer")
            ToggleRow(
                label = "Equalizer in the music card",
                checked = equalizer.show,
                onChange = equalizer::updateShow,
            )
            Chips(
                options = EqualizerStyle.entries.map { it.id to it.label },
                selected = equalizer.style.id,
                onSelect = { id -> equalizer.updateStyle(EqualizerStyle.fromId(id)) },
            )
            if (!audioGranted) {
                ListItem(
                    supportingContent = {
                        Text(
                            text = "The equalizer reads the phone's output mix, so it needs audio " +
                                "access. Without it the music card draws flat bars and says why.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { audio.launch(Manifest.permission.RECORD_AUDIO) },
                        ) { Text("Allow") }
                    },
                ) {
                    Text("Audio access", style = MaterialTheme.typography.bodyLarge)
                }
            }

            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Text(
                text = "Three actions the other notch apps offer need an accessibility service, " +
                    "which uncomplace does not ask for: opening the notification shade, taking a " +
                    "screenshot and locking the screen. Everything else here runs without it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }

    if (editingApp != null && editingGesture == null) {
        val app = editingApp
        val label = launchableApps(context).firstOrNull { it.second == app }?.first ?: app.orEmpty()
        AlertDialog(onDismissRequest = { editingApp = null },
            title = { Text("Gestures in $label") },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CapsuleGesture.entries.forEach { gesture ->
                        val rule = CapsuleRuntime.appRules?.ruleFor(app)
                        val action = CapsuleRules.actionFor(gesture, rule, settings.actionFor(gesture))
                        ListItem(
                            supportingContent = {
                                Text(
                                    text = if (rule?.gestures?.containsKey(gesture) == true) {
                                        action.label
                                    } else {
                                        action.label + " · everywhere else"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            },
                            trailingContent = {
                                TextButton(shape = MaterialTheme.shapes.small, onClick = { editingGesture = gesture }) { Text("Change") }
                            },
                        ) {
                            Text(gesture.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { editingApp = null }) { Text("Done") }
            },
        )
    }

    editingGesture?.let { gesture ->
        AlertDialog(onDismissRequest = { editingGesture = null },
            title = { Text(gesture.label) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    CapsuleAction.entries.forEach { action ->
                        ListItem(
                            modifier = Modifier.fillMaxWidth(),
                            supportingContent = if (action.needs.label.isEmpty()) {
                                null
                            } else {
                                {
                                    Text(
                                        action.needs.label,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            },
                        ) {
                            TextButton(shape = MaterialTheme.shapes.small, onClick = {
                                    val app = editingApp
                                    if (app == null) {
                                        settings.updateAction(gesture, action)
                                    } else {
                                        CapsuleRuntime.appRules?.setAction(app, gesture, action)
                                    }
                                    editingGesture = null
                                    editingApp = null
                                    if (action.takesTarget()) editingTarget = action
                                },
                            ) {
                                Text(action.label)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { editingGesture = null }) { Text("Done") }
            },
        )
    }

    editingTarget?.let { action ->
        CapsuleTargetEditor(
            action = action,
            targets = targets,
            onDismiss = { editingTarget = null },
        )
    }

    if (pickingApps || makingFolder) {
        AppPickerDialog(
            title = if (makingFolder) "New folder" else "Add to the menu",
            withName = makingFolder,
            apps = installed,
            onDismiss = {
                pickingApps = false
                makingFolder = false
            },
            onConfirm = { name, picked ->
                val apps = picked.map {
                    MenuApp(it.componentName.flattenToString(), it.label)
                }
                if (makingFolder) menu.createFolder(name, apps) else menu.addAll(apps)
                pickingApps = false
                makingFolder = false
            },
        )
    }
}

/** The apps a person can switch to, by label. The capsule itself is not one of them. */
private fun launchableApps(context: Context): List<Pair<String, String>> {
    val manager = context.packageManager
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    @Suppress("DEPRECATION")
    val resolved = manager.queryIntentActivities(intent, 0)
    return resolved
        .mapNotNull { it.activityInfo?.applicationInfo }
        .filter { it.packageName != context.packageName }
        .distinctBy { it.packageName }
        .map { it.loadLabel(manager).toString() to it.packageName }
        .sortedBy { it.first.lowercase() }
}

private fun openOverlayGrant(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION)
            .setData(Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

@Composable
private fun Header(text: String) {
    // The island's sections open the way every band in the app opens: a bracketed strip with the
    // label in the panel's voice, closed by a hairline.
    PanelSectionStrip(
        label = text,
        strong = true,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )
}

@Composable
private fun PermissionRow(
    label: String,
    note: String,
    granted: Boolean,
    action: String,
    onAction: () -> Unit,
) {
    ListItem(
        supportingContent = { Text(note, style = MaterialTheme.typography.bodySmall) },
        trailingContent = {
            if (granted) {
                Text("Granted", style = MaterialTheme.typography.labelLarge)
            } else {
                TextButton(shape = MaterialTheme.shapes.small, onClick = onAction) { Text(action) }
            }
        },
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun Chips(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    // A chip's label never breaks inside a word: the row scrolls sideways instead, so "no
    // touch bar" reads as a name and not as a column of letters.
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
    ) {
        options.forEach { (id, label) ->
            FilterChip(
                selected = selected == id,
                onClick = { onSelect(id) },
                label = {
                    Text(
                        text = label,
                        maxLines = 1,
                        softWrap = false,
                    )
                },
            )
        }
    }
}

@Composable
private fun SliderRow(label: String, value: Int, onChange: (Int) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = if (value > 0) "+$value dp" else "$value dp",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = -CapsuleSettings.MAX_OFFSET_DP.toFloat()..CapsuleSettings.MAX_OFFSET_DP.toFloat(),
            steps = 23,
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    ListItem(trailingContent = { Switch(checked = checked, onCheckedChange = onChange) }) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun stringResourceBack(): String = "Back"

/**
 * One picker for both jobs: adding apps to the menu, and making a folder out of apps that are not
 * in the menu yet. The list is the device's own launchable apps, read the same way the home screen
 * reads them, so the names and icons are the ones the person sees everywhere else.
 */
@Composable
private fun AppPickerDialog(
    title: String,
    withName: Boolean,
    apps: List<InstalledApp>,
    onDismiss: () -> Unit,
    onConfirm: (String, List<InstalledApp>) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    val picked = remember { mutableStateMapOf<String, InstalledApp>() }
    val shown = remember(query, apps) {
        if (query.isBlank()) {
            apps
        } else {
            apps.filter { it.label.contains(query, ignoreCase = true) }
        }
    }
    val canConfirm = picked.isNotEmpty() && (!withName || name.isNotBlank())

    AlertDialog(onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (withName) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Folder name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(8.dp))
                }
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text("Search apps") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
                LazyColumn(modifier = Modifier.heightIn(max = 300.dp)) {
                    items(shown, key = { it.componentName.flattenToString() }) { app ->
                        val key = app.componentName.flattenToString()
                        ListItem(
                            leadingContent = {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                )
                            },
                            trailingContent = {
                                Checkbox(
                                    checked = picked.containsKey(key),
                                    onCheckedChange = { checked ->
                                        if (checked) picked[key] = app else picked.remove(key)
                                    },
                                )
                            },
                            modifier = Modifier.clickable {
                                if (picked.remove(key) == null) picked[key] = app
                            },
                        ) {
                            Text(app.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = { onConfirm(name, picked.values.toList()) },
                enabled = canConfirm,
            ) { Text(if (withName) "Create" else "Add") }
        },
        dismissButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text("Cancel") }
        },
    )
}

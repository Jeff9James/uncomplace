package app.uncomplace.ui.settings

import android.Manifest
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import app.uncomplace.R
import app.uncomplace.capsule.CapsuleAction
import app.uncomplace.capsule.CapsuleAppRules
import app.uncomplace.capsule.CapsuleForeground
import app.uncomplace.capsule.CapsuleGesture
import app.uncomplace.capsule.CapsuleRuntime
import app.uncomplace.capsule.CapsuleService
import app.uncomplace.capsule.CapsuleSettings
import app.uncomplace.capsule.eq.EqualizerRuntime
import app.uncomplace.capsule.eq.EqualizerStyle
import app.uncomplace.capsule.eq.VisualizerFeed
import app.uncomplace.capsule.CapsuleRules
import app.uncomplace.capsule.CapsuleShape
import app.uncomplace.capsule.CapsuleSize
import kotlinx.coroutines.delay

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
    var tick by remember { mutableIntStateOf(0) }
    var editingGesture by remember { mutableStateOf<CapsuleGesture?>(null) }
    var editingApp by remember { mutableStateOf<String?>(null) }
    val equalizer = remember(context) { EqualizerRuntime.settings(context) }
    var audioGranted by remember { mutableStateOf(VisualizerFeed.canCapture(context)) }
    val audio = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted -> audioGranted = granted }

    // The grants are made in Settings, outside this app, so the page reads them again while it is
    // open rather than pretending the answer it had on the way in is still true.
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            tick++
        }
    }

    val overlayGranted = Settings.canDrawOverlays(context)
    val listenerGranted = NotificationManagerCompat.getEnabledListenerPackages(context)
        .contains(context.packageName)
    val writeSettingsGranted = Settings.System.canWrite(context)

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
                            } else if (!Settings.canDrawOverlays(context)) {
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
                        TextButton(onClick = { editingGesture = gesture }) { Text("Change") }
                    },
                ) {
                    Text(gesture.label, style = MaterialTheme.typography.bodyLarge)
                }
            }

            Header("In other apps")
            PermissionRow(
                label = "See which app is in front",
                note = "Android calls this usage access. It is how the capsule knows which app you " +
                    "are in, so it can hide itself in the ones you choose.",
                granted = CapsuleForeground.canRead(context),
                action = "Grant",
                onAction = { context.startActivity(CapsuleForeground.grantIntent()) },
            )
            if (CapsuleForeground.canRead(context)) {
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
                                TextButton(onClick = { editingApp = packageName }) {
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
                        TextButton(
                            onClick = { audio.launch(Manifest.permission.RECORD_AUDIO) },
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
        AlertDialog(
            onDismissRequest = { editingApp = null },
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
                                TextButton(onClick = { editingGesture = gesture }) { Text("Change") }
                            },
                        ) {
                            Text(gesture.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingApp = null }) { Text("Done") }
            },
        )
    }

    editingGesture?.let { gesture ->
        AlertDialog(
            onDismissRequest = { editingGesture = null },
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
                            TextButton(
                                onClick = {
                                    val app = editingApp
                                    if (app == null) {
                                        settings.updateAction(gesture, action)
                                    } else {
                                        CapsuleRuntime.appRules?.setAction(app, gesture, action)
                                    }
                                    editingGesture = null
                                    editingApp = null
                                },
                            ) {
                                Text(action.label)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { editingGesture = null }) { Text("Done") }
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
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp),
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
                TextButton(onClick = onAction) { Text(action) }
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
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.padding(horizontal = 16.dp),
    ) {
        options.forEach { (id, label) ->
            FilterChip(
                selected = selected == id,
                onClick = { onSelect(id) },
                label = { Text(label) },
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

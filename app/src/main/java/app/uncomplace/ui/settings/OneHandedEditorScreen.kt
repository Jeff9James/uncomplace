package app.uncomplace.ui.settings

import app.uncomplace.ui.onehanded.OneHandedPreview
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.theme.PixelType
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedHold
import app.uncomplace.data.OneHandedHolds
import app.uncomplace.data.OneHandedStepAside
import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedRing
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSound
import app.uncomplace.onehanded.OneHandedBackup
import app.uncomplace.data.OneHandedShape
import app.uncomplace.data.OneHandedSide
import app.uncomplace.data.OneHandedSlider
import app.uncomplace.data.OneHandedSlice
import app.uncomplace.data.OneHandedSliceKind
import app.uncomplace.data.OneHandedStore
import app.uncomplace.data.OneHandedRingTheme
import app.uncomplace.data.OneHandedTheme
import app.uncomplace.onehanded.OneHandedCatalog
import app.uncomplace.onehanded.OneHandedNeed
import app.uncomplace.ui.systemBarsInsets
import androidx.compose.foundation.layout.asPaddingValues

/**
 * The pie's settings: the handle, the ring's look, every ring's slices, and the setup as JSON.
 *
 * Every row here writes the setup, and the setup is what the ring reads, so a change is live
 * without a restart. A ring is edited as a list of slices rather than by dragging icons around a
 * ring on this page: the ring is on the home screen, and a second, smaller ring here would be a
 * second thing to keep in step.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OneHandedEditorScreen(
    store: OneHandedStore,
    apps: List<InstalledApp>,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    // The system's own document picker: one file, chosen by the person, granted to this app for
    // writing and for nothing else. No storage permission is asked for and none is needed.
    val pickBackupFile = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                )
            }
            val cadence = store.backupCadence.ifBlank { OneHandedBackup.CADENCE_DAILY }
            store.setBackup(uri.toString(), cadence)
            OneHandedBackup.schedule(context, cadence)
            OneHandedBackup.writeNow(context, uri.toString(), store.setup)
        }
    }
    val setup = store.setup
    val bars = systemBarsInsets().asPaddingValues()

    var editingRing by remember { mutableStateOf<String?>(null) }
    var addingSlice by remember { mutableStateOf(false) }
    var addingRing by remember { mutableStateOf(false) }
    var pasting by remember { mutableStateOf(false) }
    var showingSchema by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var newRingName by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }
    var showMore by remember { mutableStateOf(false) }
    var showBackup by remember { mutableStateOf(false) }
    var pickingStepAside by remember { mutableStateOf(false) }

    val ring = editingRing?.let { setup.ring(it) }
    if (ring != null) {
        SliceEditor(
            store = store,
            ring = ring,
            apps = apps,
            onBack = { editingRing = null },
        )
        return
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.pie_title)) },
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
            contentPadding = PaddingValues(bottom = bars.calculateBottomPadding() + 24.dp),
        ) {
            // What the pie actually looks like, drawn in this app's own window. The ring on the
            // home screen only appears when the handle is dragged, so a page that configures it
            // showed nothing of it, and a ring that did not appear there had nothing to compare
            // with. This needs no permission: the pie is drawn inside the launcher, not over
            // other apps.
            item {
                setup.rings.firstOrNull { it.id == setup.primaryRingId }?.let { preview ->
                    // It is a picture, and it says so, so it does not look like a control that
                    // has failed to respond. The real handle is on the home screen.
                    Text(
                        text = stringResource(R.string.pie_preview_caption),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, top = 8.dp),
                    )
                    OneHandedPreview(
                        setup = setup,
                        ring = preview,
                        apps = apps,
                        recent = store.recent,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .padding(horizontal = 12.dp),
                    )
                }
            }
            item {
                ListItem(
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.pie_row_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = setup.enabled,
                            onCheckedChange = { on -> store.edit { it.copy(enabled = on) } },
                        )
                    },
                ) {
                    Text(stringResource(R.string.pie_row), style = MaterialTheme.typography.bodyLarge)
                }
            }
            item {
                ListItem(
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.one_handed_over_any_app_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = setup.overAnyApp,
                            onCheckedChange = { on ->
                                store.edit { it.copy(overAnyApp = on) }
                                // Turning it on is what asks for the service. With the service
                                // off, the home-screen layer keeps drawing and this switch
                                // changes nothing, so it is not a switch that silently does
                                // nothing: it opens the page that turns the service on.
                                if (on && !app.uncomplace.lock.LockTab.isEnabled(context)) {
                                    runCatching {
                                        context.startActivity(
                                            android.content.Intent(
                                                android.provider.Settings
                                                    .ACTION_ACCESSIBILITY_SETTINGS,
                                            ).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                }
                            },
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.one_handed_over_any_app),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.pie_section_handle)) }
            item {
                ChoiceChips(
                    label = stringResource(R.string.pie_handle_side),
                    options = OneHandedSide.entries.map { it.id to stringResource(it.labelRes) },
                    selected = setup.side.id,
                    onSelect = { id ->
                        store.edit { it.copy(side = OneHandedSide.entries.first { s -> s.id == id }) }
                    },
                )
            }
            item {
                ChoiceChips(
                    label = stringResource(R.string.pie_handle_shape),
                    options = OneHandedShape.entries.map { it.id to stringResource(it.labelRes) },
                    selected = setup.shape.id,
                    onSelect = { id ->
                        store.edit { it.copy(shape = OneHandedShape.entries.first { s -> s.id == id }) }
                    },
                )
            }

            item { SectionHeader(stringResource(R.string.pie_section_ring)) }
            item {
                SliderRow(
                    label = stringResource(R.string.pie_ring_size),
                    value = "${setup.sizeDp} dp",
                    position = setup.sizeDp.toFloat(),
                    range = 160f..320f,
                    steps = 7,
                    onChange = { value -> store.edit { it.copy(sizeDp = value.toInt()) } },
                )
            }
            item {
                SliderRow(
                    label = stringResource(R.string.pie_ring_hole),
                    value = "${setup.holeDp} dp",
                    position = setup.holeDp.toFloat(),
                    range = 40f..120f,
                    steps = 7,
                    onChange = { value -> store.edit { it.copy(holeDp = value.toInt()) } },
                )
            }
            item {
                SliderRow(
                    label = stringResource(R.string.pie_ring_gap),
                    value = "${setup.gapDeg}°",
                    position = setup.gapDeg.toFloat(),
                    range = 0f..12f,
                    steps = 11,
                    onChange = { value -> store.edit { it.copy(gapDeg = value.toInt()) } },
                )
            }
            // The theme comes first because it changes the ring's form, not only its colours: a
            // theme with a form of its own brings its own palette, so the colour rows below are
            // shown only for the one that does not.
            item {
                OneHandedRingThemeChips(
                    selected = setup.ringTheme,
                    onSelect = { theme -> store.edit { it.copy(ringTheme = theme) } },
                )
            }
            if (setup.ringTheme == OneHandedRingTheme.EXPRESSIVE) {
                item {
                    ChoiceChips(
                        label = stringResource(R.string.pie_ring_theme),
                        options = OneHandedTheme.entries.map { it.id to stringResource(it.labelRes) },
                        selected = setup.theme.id,
                        onSelect = { id ->
                            store.edit { it.copy(theme = OneHandedTheme.entries.first { t -> t.id == id }) }
                        },
                    )
                }
            } else {
                item {
                    Text(
                        text = stringResource(R.string.one_handed_theme_own_colours),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    )
                }
            }
            if (setup.theme == OneHandedTheme.CUSTOM) {
                item {
                    Swatches(
                        label = stringResource(R.string.pie_ring_colour),
                        selected = setup.color ?: 0,
                        onSelect = { colour -> store.edit { it.copy(color = colour) } },
                    )
                }
            }

            // The four rows above change what the ring looks like. These six change how it
            // behaves, so they sit behind one row rather than in the same first read.
            item {
                ListItem(
                    modifier = Modifier.clickable { showMore = !showMore },
                    trailingContent = {
                        Text(
                            text = if (showMore) "-" else "+",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.pie_more),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (showMore) {
            item {
                SliderRow(
                    label = stringResource(R.string.pie_handle_length),
                    value = "${setup.handleLengthDp} dp",
                    position = setup.handleLengthDp.toFloat(),
                    range = 64f..240f,
                    steps = 7,
                    onChange = { value ->
                        store.edit { it.copy(handleLengthDp = value.toInt()) }
                    },
                )
            }
            item {
                SliderRow(
                    label = stringResource(R.string.pie_handle_position),
                    value = "${(setup.handlePosition * 100).toInt()}%",
                    position = setup.handlePosition,
                    range = 0f..1f,
                    steps = 9,
                    onChange = { value -> store.edit { it.copy(handlePosition = value) } },
                )
            }
            item {
                SliderRow(
                    label = stringResource(R.string.pie_handle_opacity),
                    value = "${(setup.handleOpacity * 100).toInt()}%",
                    position = setup.handleOpacity,
                    range = 0.15f..1f,
                    steps = 0,
                    onChange = { value -> store.edit { it.copy(handleOpacity = value) } },
                )
            }
            item {
                SliderRow(
                    label = stringResource(R.string.pie_ring_speed),
                    value = if (setup.speedMs == 0) {
                        stringResource(R.string.pie_ring_speed_instant)
                    } else {
                        "${setup.speedMs} ms"
                    },
                    position = setup.speedMs.toFloat(),
                    range = 0f..400f,
                    steps = 7,
                    onChange = { value -> store.edit { it.copy(speedMs = value.toInt()) } },
                )
            }
            item {
                ChoiceChips(
                    label = stringResource(R.string.pie_ring_haptics),
                    options = listOf(
                        "0" to stringResource(R.string.pie_haptic_off),
                        "1" to "1",
                        "2" to "2",
                        "3" to "3",
                    ),
                    selected = setup.haptic.toString(),
                    onSelect = { value -> store.edit { it.copy(haptic = value.toInt()) } },
                )
            }
            item {
                SliderRow(
                    label = stringResource(R.string.pie_haptic_strength),
                    value = "${setup.hapticAmplitude}%",
                    position = setup.hapticAmplitude.toFloat(),
                    range = 0f..100f,
                    steps = 9,
                    onChange = { value -> store.edit { it.copy(hapticAmplitude = value.toInt()) } },
                )
            }
            item {
                ListItem(
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.pie_ring_sound_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = setup.sound,
                            onCheckedChange = { on -> store.edit { it.copy(sound = on) } },
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.pie_ring_sound_toggle),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (setup.sound) {
                item {
                    ChoiceChips(
                        label = stringResource(R.string.pie_sound_set),
                        options = OneHandedSound.entries.map { it.id to stringResource(it.labelRes) },
                        selected = setup.soundSet.id,
                        onSelect = { id ->
                            OneHandedSound.of(id)?.let { set ->
                                store.edit { it.copy(soundSet = set) }
                            }
                        },
                    )
                }
            }
            }

            item { SectionHeader(stringResource(R.string.onehanded_section_step_aside)) }
            item {
                // The row opens the dialog and so does its button. A row with a label, a note
                // and no tap is the dead tap he has complained about: it looks like the other
                // rows, so he taps it and nothing happens.
                ListItem(
                    modifier = Modifier.clickable { pickingStepAside = true },
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.onehanded_step_aside_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { pickingStepAside = true }) {
                            Text(
                                if (setup.stepAside.isEmpty()) {
                                    stringResource(R.string.onehanded_step_aside_none)
                                } else {
                                    pluralStringResource(
                                        R.plurals.onehanded_step_aside_count,
                                        setup.stepAside.size,
                                        setup.stepAside.size,
                                    )
                                },
                            )
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.onehanded_step_aside),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }

            item { SectionHeader(stringResource(R.string.pie_section_rings)) }
            item {
                Text(
                    text = stringResource(R.string.pie_rings_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            items(setup.rings, key = { it.id }) { item ->
                val name = if (item.nameRes != 0) {
                    stringResource(item.nameRes)
                } else {
                    item.name.ifBlank { item.id }
                }
                val slices = if (item.id == OneHandedSetup.RECENT_RING_ID) {
                    stringResource(R.string.pie_ring_recent_note)
                } else {
                    pluralStringResource(R.plurals.pie_ring_slice_count, item.slices.size, item.slices.size)
                }
                ListItem(
                    modifier = Modifier.clickable { editingRing = item.id },
                    supportingContent = {
                        Text(slices, style = MaterialTheme.typography.bodySmall)
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (item.id == setup.primaryRingId) {
                                Text(
                                    text = stringResource(R.string.pie_ring_primary_badge),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            if (item.id != OneHandedSetup.PRIMARY_RING_ID &&
                                item.id != OneHandedSetup.RECENT_RING_ID
                            ) {
                                TextButton(shape = MaterialTheme.shapes.small, onClick = { store.removeRing(item.id) }) {
                                    Text(stringResource(R.string.theme_delete))
                                }
                            }
                        }
                    },
                ) {
                    Text(name, style = MaterialTheme.typography.bodyLarge)
                }
            }
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { addingRing = true }) {
                        Text(stringResource(R.string.pie_ring_add))
                    }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = {
                            store.edit { current ->
                                val ids = current.rings.map { it.id }.toSet()
                                val missing = OneHandedSetup.defaultRings().filter { it.id !in ids }
                                current.copy(rings = current.rings + missing)
                            }
                        },
                    ) { Text(stringResource(R.string.pie_presets_add)) }
                }
            }

            item {
                ListItem(
                    modifier = Modifier.clickable { showBackup = !showBackup },
                    trailingContent = {
                        Text(
                            text = if (showBackup) "-" else "+",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.pie_section_backup),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (showBackup) {
            item {
                Text(
                    text = stringResource(R.string.pie_backup_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                )
            }
            item {
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = {
                        clipboard.setText(AnnotatedString(store.export()))
                        message = context.getString(R.string.pie_copied)
                    }) { Text(stringResource(R.string.pie_copy)) }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { pasting = true }) {
                        Text(stringResource(R.string.pie_paste))
                    }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { showingSchema = true }) {
                        Text(stringResource(R.string.theme_schema))
                    }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { store.reset() }) {
                        Text(stringResource(R.string.pie_reset))
                    }
                }
            }
            item {
                ListItem(
                    supportingContent = {
                        Text(
                            text = if (store.backupUri.isBlank()) {
                                stringResource(R.string.pie_backup_no_file)
                            } else {
                                store.backupUri.substringAfterLast('/')
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = {
                            pickBackupFile.launch("uncomplace-one-handed.json")
                        }) {
                            Text(stringResource(R.string.pie_backup_file))
                        }
                    },
                ) {
                    Text(
                        text = stringResource(R.string.pie_backup_scheduled),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            item {
                ChoiceChips(
                    label = stringResource(R.string.pie_backup_when),
                    options = listOf(
                        OneHandedBackup.CADENCE_OFF to stringResource(R.string.pie_backup_off),
                        OneHandedBackup.CADENCE_DAILY to stringResource(R.string.pie_backup_daily),
                        OneHandedBackup.CADENCE_WEEKLY to stringResource(R.string.pie_backup_weekly),
                    ),
                    selected = store.backupCadence,
                    onSelect = { cadence ->
                        store.setBackup(store.backupUri, cadence)
                        OneHandedBackup.schedule(context, cadence)
                    },
                )
            }
            }
            item { HorizontalDivider() }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }

    if (addingRing) {
        AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = { addingRing = false },
            title = { Text(stringResource(R.string.pie_ring_add)) },
            text = {
                OutlinedTextField(
                    value = newRingName,
                    onValueChange = { newRingName = it },
                    label = { Text(stringResource(R.string.pie_ring_name)) },
                )
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = {
                        val created = store.addRing(newRingName.trim())
                        newRingName = ""
                        addingRing = false
                        editingRing = created.id
                    },
                ) { Text(stringResource(R.string.theme_import)) }
            },
            dismissButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { addingRing = false }) {
                    Text(stringResource(R.string.back))
                }
            },
        )
    }

    if (pasting) {
        AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = { pasting = false },
            title = { Text(stringResource(R.string.pie_paste)) },
            text = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(R.string.theme_paste_note),
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(
                        value = pasted,
                        onValueChange = { pasted = it },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp, max = 260.dp),
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = PixelType.family,
                        ),
                        placeholder = { Text("{ \"enabled\": true }") },
                    )
                }
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = {
                        store.import(pasted)
                            .onSuccess { message = context.getString(R.string.pie_imported) }
                            .onFailure { message = it.message }
                        pasting = false
                        pasted = ""
                    },
                ) { Text(stringResource(R.string.theme_import)) }
            },
            dismissButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { pasting = false }) {
                    Text(stringResource(R.string.back))
                }
            },
        )
    }

    if (showingSchema) {
        AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = { showingSchema = false },
            title = { Text(stringResource(R.string.theme_schema)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = OneHandedSetup.SCHEMA_DOC,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = PixelType.family,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = {
                    clipboard.setText(AnnotatedString(OneHandedSetup.SCHEMA_DOC))
                    showingSchema = false
                }) { Text(stringResource(R.string.theme_copy_schema)) }
            },
            dismissButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { showingSchema = false }) {
                    Text(stringResource(R.string.back))
                }
            },
        )
    }

    if (pickingStepAside) {
        StepAsideDialog(
            apps = apps,
            selected = setup.stepAside,
            onToggle = { packageName ->
                store.edit { current ->
                    current.copy(
                        stepAside = OneHandedStepAside.toggle(current.stepAside, packageName),
                    )
                }
            },
            onDismiss = { pickingStepAside = false },
        )
    }

    message?.let { text ->
        AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = { message = null },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { message = null }) { Text("OK") }
            },
            text = { Text(text) },
        )
    }
}

/** One ring's slices, in the order they are drawn round it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SliceEditor(
    store: OneHandedStore,
    ring: OneHandedRing,
    apps: List<InstalledApp>,
    onBack: () -> Unit,
) {
    val setup = store.setup
    val bars = systemBarsInsets().asPaddingValues()
    var adding by remember { mutableStateOf(false) }
    var pickingApp by remember { mutableStateOf(false) }
    var pickingAction by remember { mutableStateOf(false) }
    var pickingSlider by remember { mutableStateOf(false) }
    var pickingRing by remember { mutableStateOf(false) }
    var pickingLive by remember { mutableStateOf(false) }
    var holdingFor by remember { mutableStateOf<Int?>(null) }
    var holdingRing by remember { mutableStateOf(false) }
    val dynamic = ring.kind != app.uncomplace.data.OneHandedRingKind.STATIC

    // The catalog is seventy-odd actions, so the picker lists them under the group they belong
    // to. The order comes from OneHandedCatalog, which a test holds to the enum.
    val actionSections = OneHandedCatalog.groups.map { (group, actions) ->
        stringResource(group.labelRes) to actions.map { it.id to stringResource(it.labelRes) }
    }
    // The grants, on the rows that need one, so nothing in the list is a surprise after a pick.
    val needNotes = OneHandedCatalog.all.mapNotNull { action ->
        val need = OneHandedCatalog.need(action)
        if (need == OneHandedNeed.Nothing) null else action.id to stringResource(need.labelRes)
    }.toMap()

    fun write(slices: List<OneHandedSlice>) {
        store.putRing(ring.copy(slices = slices.take(OneHandedSetup.MAX_SLICES)))
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        if (ring.nameRes != 0) {
                            stringResource(ring.nameRes)
                        } else {
                            ring.name.ifBlank { ring.id }
                        },
                    )
                },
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
            contentPadding = PaddingValues(bottom = bars.calculateBottomPadding() + 24.dp),
        ) {
            if (dynamic) {
                item {
                    Text(
                        text = stringResource(R.string.pie_ring_recent_note),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            } else {
                if (ring.slices.isEmpty()) {
                    item {
                        Text(
                            text = stringResource(R.string.pie_slices_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
                items(ring.slices.size, key = { index -> "${ring.id}-$index" }) { index ->
                    val slice = ring.slices[index]
                    ListItem(
                        leadingContent = { SliceLeading(slice, apps) },
                        supportingContent = {
                            Text(
                                text = sliceLine(slice, setup.rings),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { holdingFor = index }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_check),
                                        contentDescription = stringResource(R.string.pie_slice_hold),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index > 0) {
                                            val next = ring.slices.toMutableList()
                                            val moved = next.removeAt(index)
                                            next.add(index - 1, moved)
                                            write(next)
                                        }
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_arrow_back),
                                        contentDescription = stringResource(R.string.pie_slice_move_up),
                                        modifier = Modifier.rotate(90f),
                                    )
                                }
                                IconButton(
                                    onClick = {
                                        if (index < ring.slices.lastIndex) {
                                            val next = ring.slices.toMutableList()
                                            val moved = next.removeAt(index)
                                            next.add(index + 1, moved)
                                            write(next)
                                        }
                                    },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_arrow_back),
                                        contentDescription = stringResource(R.string.pie_slice_move_down),
                                        modifier = Modifier.rotate(-90f),
                                    )
                                }
                                IconButton(
                                    onClick = { write(ring.slices.filterIndexed { i, _ -> i != index }) },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = stringResource(R.string.pie_slice_remove),
                                    )
                                }
                            }
                        },
                    ) {
                        Text(sliceTitle(slice, apps), style = MaterialTheme.typography.bodyLarge)
                    }
                }
                item {
                    Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { adding = true }) {
                            Text(stringResource(R.string.pie_slice_add))
                        }
                    }
                }
                item {
                    ListItem(
                        // Same shape as the step-aside row above: the whole row opens the hold
                        // picker, and the button stays as the thing showing its value.
                        modifier = Modifier.clickable { holdingRing = true },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.onehanded_ring_hold_note),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = {
                            TextButton(shape = MaterialTheme.shapes.small, onClick = { holdingRing = true }) {
                                Text(holdLabel(ring.hold, setup.rings))
                            }
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.onehanded_ring_hold),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                    }
                }
            }
        }
    }

    if (adding) {
        AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = { adding = false },
            title = { Text(stringResource(R.string.pie_slice_add)) },
            text = {
                Column {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = {
                            adding = false
                            pickingApp = true
                        },
                    ) { Text(stringResource(R.string.pie_add_app)) }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = {
                            adding = false
                            pickingAction = true
                        },
                    ) { Text(stringResource(R.string.pie_add_action)) }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = {
                            adding = false
                            pickingSlider = true
                        },
                    ) { Text(stringResource(R.string.pie_add_slider)) }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = {
                            adding = false
                            pickingRing = true
                        },
                    ) { Text(stringResource(R.string.pie_add_ring)) }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = {
                            adding = false
                            pickingLive = true
                        },
                    ) { Text(stringResource(R.string.one_handed_live)) }
                }
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { adding = false }) { Text(stringResource(R.string.back)) }
            },
        )
    }

    if (pickingApp) {
        AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = { pickingApp = false },
            title = { Text(stringResource(R.string.pie_add_app)) },
            text = {
                // A bounded scrolling Column, the same shape the action picker uses. A LazyColumn
                // whose height is set by its content, inside a dialog, measures against its own
                // viewport and never settles: it recomposes forever, which hangs the dialog.
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    apps.forEach { app ->
                        ListItem(
                            modifier = Modifier.clickable {
                                write(
                                    ring.slices + OneHandedSlice(
                                        OneHandedSliceKind.APP,
                                        app.componentName.flattenToString(),
                                    ),
                                )
                                pickingApp = false
                            },
                            leadingContent = {
                                Image(
                                    bitmap = app.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp),
                                )
                            },
                        ) { Text(app.label, style = MaterialTheme.typography.bodyMedium) }
                    }
                }
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { pickingApp = false }) {
                    Text(stringResource(R.string.back))
                }
            },
        )
    }

    if (pickingAction) {
        GroupedPickerDialog(
            title = stringResource(R.string.pie_add_action),
            sections = actionSections,
            notes = needNotes,
            onDismiss = { pickingAction = false },
            onPick = { id ->
                write(ring.slices + OneHandedSlice(OneHandedSliceKind.ACTION, id))
                pickingAction = false
            },
        )
    }

    if (pickingSlider) {
        PickerDialog(
            title = stringResource(R.string.pie_add_slider),
            options = OneHandedSlider.entries.map { it.id to stringResource(it.labelRes) },
            onDismiss = { pickingSlider = false },
            onPick = { id ->
                write(ring.slices + OneHandedSlice(OneHandedSliceKind.SLIDER, id))
                pickingSlider = false
            },
        )
    }

    if (pickingLive) {
        PickerDialog(
            title = stringResource(R.string.one_handed_live),
            options = listOf(
                OneHandedSliceKind.NOW_PLAYING.id to stringResource(R.string.one_handed_now_playing),
                OneHandedSliceKind.CALENDAR.id to stringResource(R.string.one_handed_calendar),
                OneHandedSliceKind.CURRENT_APP.id to stringResource(R.string.one_handed_current_app),
                OneHandedSliceKind.SONG_POSITION.id to stringResource(R.string.one_handed_position),
            ),
            onDismiss = { pickingLive = false },
            onPick = { id ->
                OneHandedSliceKind.of(id)?.let { kind -> write(ring.slices + OneHandedSlice(kind, id)) }
                pickingLive = false
            },
        )
    }

    if (pickingRing) {
        PickerDialog(
            title = stringResource(R.string.pie_add_ring),
            options = setup.rings
                .filter { it.id != ring.id }
                .map { it.id to (if (it.nameRes != 0) it.id else it.name) },
            onDismiss = { pickingRing = false },
            onPick = { id ->
                write(ring.slices + OneHandedSlice(OneHandedSliceKind.RING, id))
                pickingRing = false
            },
        )
    }

    holdingFor?.let { index ->
        val slice = ring.slices.getOrNull(index)
        if (slice != null) {
            GroupedPickerDialog(
                title = stringResource(R.string.pie_slice_hold),
                sections = holdSections(
                    rings = setup.rings,
                    withAppInfo = slice.kind == OneHandedSliceKind.APP,
                ),
                notes = needNotes,
                leading = "" to stringResource(R.string.pie_slice_hold_none),
                onDismiss = { holdingFor = null },
                onPick = { picked ->
                    val next = ring.slices.toMutableList()
                    next[index] = slice.copy(hold = holdValue(picked))
                    write(next)
                    holdingFor = null
                },
            )
        }
    }

    if (holdingRing) {
        RingHoldPicker(
            // The ring being edited is not offered: a ring that opens itself is no move.
            rings = setup.rings.filter { it.id != ring.id },
            onPick = { value ->
                store.putRing(ring.copy(hold = value))
                holdingRing = false
            },
            onDismiss = { holdingRing = false },
        )
    }
}

@Composable
internal fun RingHoldPicker(
    rings: List<OneHandedRing>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    GroupedPickerDialog(
        title = stringResource(R.string.onehanded_ring_hold),
        sections = holdSections(rings = rings, withAppInfo = false),
        notes = holdNotes(),
        leading = "" to stringResource(R.string.pie_slice_hold_none),
        onDismiss = onDismiss,
        onPick = { picked -> onPick(holdValue(picked)) },
    )
}

/** The label for a stored hold, so the page says what will run instead of its wire form. */
@Composable
private fun holdLabel(raw: String, rings: List<OneHandedRing>): String {
    if (raw.isBlank()) return stringResource(R.string.pie_slice_hold_none)
    val hold = OneHandedHolds.parse(raw) ?: return raw
    return when (hold) {
        is OneHandedHold.Action -> stringResource(hold.action.labelRes)
        is OneHandedHold.App -> hold.component
        is OneHandedHold.Ring -> {
            val target = rings.firstOrNull { it.id == hold.ringId }
            stringResource(
                R.string.onehanded_hold_open_ring,
                if (target == null) hold.ringId else ringName(target),
            )
        }
        OneHandedHold.AppInfo -> stringResource(R.string.onehanded_hold_app_info)
    }
}

/**
 * What a hold can be set to, in the picker's shape: every action under the group it belongs to,
 * then one group of the things a hold opens (another ring, and the app's own info page when the
 * slice is an app). The catalog is seventy-odd actions, so it is grouped rather than one list.
 */
@Composable
private fun holdSections(
    rings: List<OneHandedRing>,
    withAppInfo: Boolean,
): List<Pair<String, List<Pair<String, String>>>> {
    val actions = OneHandedCatalog.groups.map { (group, list) ->
        stringResource(group.labelRes) to list.map { it.id to stringResource(it.labelRes) }
    }
    val opens = ArrayList<Pair<String, String>>()
    if (withAppInfo) {
        opens += OneHandedHolds.APP_INFO to stringResource(R.string.onehanded_hold_app_info)
    }
    rings.forEach { ring ->
        opens += OneHandedHolds.format(OneHandedHold.Ring(ring.id)) to
            stringResource(R.string.onehanded_hold_open_ring, ringName(ring))
    }
    if (opens.isEmpty()) return actions
    return actions + (stringResource(R.string.onehanded_section_hold_open) to opens)
}

/** A picked id as the value a hold stores: a bare action id is written as `action:<id>`. */
private fun holdValue(picked: String): String {
    if (picked.isBlank()) return ""
    val action = OneHandedAction.of(picked) ?: return picked
    return OneHandedHolds.format(OneHandedHold.Action(action))
}

/** The grants, on the rows that need one, so a hold never picks an action that will not run. */
@Composable
private fun holdNotes(): Map<String, String> = OneHandedCatalog.all.mapNotNull { action ->
    val need = OneHandedCatalog.need(action)
    if (need == OneHandedNeed.Nothing) null else action.id to stringResource(need.labelRes)
}.toMap()

/** A ring's name as the page says it: its own string when it ships, its name when someone made it. */
@Composable
private fun ringName(ring: OneHandedRing): String = when {
    ring.nameRes != 0 -> stringResource(ring.nameRes)
    ring.name.isNotBlank() -> ring.name
    else -> ring.id
}

/** Every app, with a switch each: the ring stays out of the ones that are on. */
@Composable
internal fun StepAsideDialog(
    apps: List<InstalledApp>,
    selected: List<String>,
    onToggle: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.onehanded_step_aside)) },
        text = { StepAsideList(apps = apps, selected = selected, onToggle = onToggle) },
        confirmButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text(stringResource(R.string.back)) }
        },
    )
}

/**
 * The list itself, with the dialog taken off it: the search field, and one row per app under it.
 *
 * Split out the way the action picker splits [OneHandedActionRows] from its dialog, so the rows
 * can be drawn on their own without a dialog window around them. The field stays put and the rows
 * scroll under it.
 */
@Composable
internal fun StepAsideList(
    apps: List<InstalledApp>,
    selected: List<String>,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by remember { mutableStateOf("") }
    val shown = remember(query, apps) {
        if (query.isBlank()) {
            apps
        } else {
            apps.filter { it.label.contains(query, ignoreCase = true) }
        }
    }
    // The list takes the dialog window's first focus itself, so the search field does not: a
    // focused field blinks its cursor for as long as the list is open, it drags the list to keep
    // itself in view, and on a phone it throws the keyboard over the list before anyone asked for
    // it. The list opens showing the list; the field takes focus when a finger lands on it.
    Column(modifier = modifier.focusable()) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text(stringResource(R.string.onehanded_search_apps)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        // The rows scroll; the field above them does not.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            shown.forEach { app ->
                val packageName = app.componentName.packageName
                ListItem(
                    leadingContent = {
                        Image(
                            bitmap = app.icon,
                            contentDescription = null,
                            modifier = Modifier.size(28.dp),
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = OneHandedStepAside.contains(selected, packageName),
                            onCheckedChange = { onToggle(packageName) },
                        )
                    },
                    modifier = Modifier.clickable { onToggle(packageName) },
                ) {
                    Text(app.label, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/**
 * The same list, with its groups as headings, for the action catalog.
 *
 * A flat list of seventy actions is a scroll with no shape to it; a heading per group is what
 * makes "the media ones" findable without reading every row. [leading] is the one option that
 * belongs above every group, which the hold picker uses for "Nothing".
 */
@Composable
internal fun GroupedPickerDialog(
    title: String,
    sections: List<Pair<String, List<Pair<String, String>>>>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
    notes: Map<String, String> = emptyMap(),
    leading: Pair<String, String>? = null,
) {
    AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OneHandedActionRows(
                sections = sections,
                notes = notes,
                leading = leading,
                onPick = onPick,
                modifier = Modifier
                    .heightIn(max = 360.dp)
                    .verticalScroll(rememberScrollState()),
            )
        },
        confirmButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text(stringResource(R.string.back)) }
        },
    )
}

/**
 * The rows of the action picker, apart from the dialog that holds them.
 *
 * Split out so the rows can be rendered on their own: a dialog lives in its own window, and a
 * picture of the list is worth having without one.
 */
@Composable
internal fun OneHandedActionRows(
    sections: List<Pair<String, List<Pair<String, String>>>>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    notes: Map<String, String> = emptyMap(),
    leading: Pair<String, String>? = null,
) {
    Column(modifier = modifier) {
        leading?.let { (id, label) ->
            ListItem(
                modifier = Modifier.clickable { onPick(id) },
            ) { Text(label, style = MaterialTheme.typography.bodyMedium) }
        }
        sections.forEach { (heading, options) ->
            Text(
                text = heading.uppercase(),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp),
            )
            // When every action in the group needs the same grant, the group says it once. Ten
            // rows repeating "Needs the accessibility service" is a wall, not information. A row
            // that needs something its group does not still says so on the row itself.
            val sharedNote = options
                .takeIf { rows -> rows.isNotEmpty() && rows.all { (id, _) -> notes[id] != null } }
                ?.mapNotNull { (id, _) -> notes[id] }
                ?.distinct()
                ?.singleOrNull()
            if (sharedNote != null) {
                Text(
                    text = sharedNote,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
                )
            }
            options.forEach { (id, label) ->
                val note = if (sharedNote == null) notes[id] else null
                ListItem(
                    modifier = Modifier.clickable { onPick(id) },
                ) {
                    Column {
                        Text(label, style = MaterialTheme.typography.bodyMedium)
                        if (note != null) {
                            Text(
                                text = note,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PickerDialog(
    title: String,
    options: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(modifier = Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                options.forEach { (id, label) ->
                    ListItem(
                        modifier = Modifier.clickable { onPick(id) },
                    ) { Text(label, style = MaterialTheme.typography.bodyMedium) }
                }
            }
        },
        confirmButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = onDismiss) { Text(stringResource(R.string.back)) }
        },
    )
}

@Composable
private fun SliceLeading(slice: OneHandedSlice, apps: List<InstalledApp>) {
    val app = apps.firstOrNull {
        it.componentName.flattenToString() == slice.value || it.componentName.packageName == slice.value
    }
    if (app != null) {
        Image(
            bitmap = app.icon,
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
    } else {
        Box(
            modifier = Modifier.size(28.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = slice.kind.id.take(1).uppercase(),
                style = MaterialTheme.typography.labelSmall,
            )
        }
    }
}

@Composable
private fun sliceTitle(slice: OneHandedSlice, apps: List<InstalledApp>): String = when (slice.kind) {
    OneHandedSliceKind.APP -> apps.firstOrNull {
        it.componentName.flattenToString() == slice.value || it.componentName.packageName == slice.value
    }?.label ?: slice.value
    OneHandedSliceKind.ACTION -> OneHandedAction.of(slice.value)
        ?.let { stringResource(it.labelRes) } ?: slice.value
    OneHandedSliceKind.SLIDER -> OneHandedSlider.of(slice.value)
        ?.let { stringResource(it.labelRes) } ?: slice.value
    OneHandedSliceKind.RING -> slice.label.ifBlank { slice.value }
    OneHandedSliceKind.NOW_PLAYING -> slice.label.ifBlank {
        stringResource(R.string.one_handed_now_playing)
    }
    OneHandedSliceKind.CALENDAR -> slice.label.ifBlank {
        stringResource(R.string.one_handed_calendar)
    }
    OneHandedSliceKind.CURRENT_APP -> slice.label.ifBlank {
        stringResource(R.string.one_handed_current_app)
    }
    OneHandedSliceKind.SONG_POSITION -> slice.label.ifBlank {
        stringResource(R.string.one_handed_position)
    }
}

@Composable
private fun sliceLine(slice: OneHandedSlice, rings: List<OneHandedRing>): String =
    if (slice.hold.isBlank()) {
        slice.kind.id
    } else {
        slice.kind.id + " · " + holdLabel(slice.hold, rings)
    }

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 8.dp),
    )
}

/**
 * The ring theme row: one chip per form. The ring's palette follows from the theme, so choosing a
 * form here is what decides the colours below it.
 *
 * It is a composable of its own so that the render fixture draws this row rather than a copy of
 * it: the row is the control for the one thing in this page that changes the ring's shape.
 */
@Composable
internal fun OneHandedRingThemeChips(
    selected: OneHandedRingTheme,
    onSelect: (OneHandedRingTheme) -> Unit,
) {
    ChoiceChips(
        label = stringResource(R.string.one_handed_ring_theme),
        options = OneHandedRingTheme.entries.map { it.id to it.label },
        selected = selected.id,
        onSelect = { id -> onSelect(OneHandedRingTheme.fromId(id)) },
    )
}

@Composable
private fun ChoiceChips(
    label: String,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        ChipRow(options = options, selected = selected, onSelect = onSelect, horizontalPadding = 0)
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: String,
    position: Float,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    onChange: (Float) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                value,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = position.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
        )
    }
}

/** The custom colour, as a row of swatches: one value, picked from a short list. */
@Composable
private fun Swatches(label: String, selected: Int, onSelect: (Int) -> Unit) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            SWATCHES.forEach { argb ->
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color(argb))
                        .clickable { onSelect(argb) },
                    contentAlignment = Alignment.Center,
                ) {
                    if (argb == selected) {
                        Icon(
                            painter = painterResource(R.drawable.ic_check),
                            contentDescription = null,
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
    }
}

private val SWATCHES = listOf(
    0xFF1F1F24.toInt(),
    0xFF000000.toInt(),
    0xFFFFFFFF.toInt(),
    0xFFFF9E64.toInt(),
    0xFF7C4DFF.toInt(),
    0xFF00BFA5.toInt(),
    0xFFE91E63.toInt(),
    0xFF03A9F4.toInt(),
)

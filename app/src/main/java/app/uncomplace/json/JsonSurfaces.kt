package app.uncomplace.json

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.theme.LocalThemeset
import app.uncomplace.ui.systemBarsInsets
import kotlinx.coroutines.delay

/**
 * The readings a document draws from, refreshed while it is on screen.
 *
 * Thirty seconds is the cadence because the fastest thing any document can show is the minute on
 * a clock, and a reading that is half a minute old is still the truth about the phone.
 */
@Composable
fun rememberJsonFacts(
    appsCount: Int,
    state: Map<String, String> = emptyMap(),
    grants: Set<String> = emptySet(),
): Facts {
    val context = LocalContext.current
    val reader = remember(context) { FactsReader(context) }
    val locationGranted = Capability.LOCATION.id in grants
    val sensorsGranted = Capability.SENSORS.id in grants
    val calendarGranted = Capability.CALENDAR.id in grants
    LaunchedEffect(context, sensorsGranted) {
        if (sensorsGranted) LiveSensors.start(context)
    }
    val facts by produceState(
        initialValue = reader.read(
            appsCount,
            state,
            live(context, locationGranted, sensorsGranted, calendarGranted),
        ),
        appsCount,
        state,
        locationGranted,
        sensorsGranted,
        calendarGranted,
    ) {
        while (true) {
            value = reader.read(
                appsCount,
                state,
                live(context, locationGranted, sensorsGranted, calendarGranted),
            )
            delay(if (locationGranted || sensorsGranted) 10_000L else 30_000L)
        }
    }
    return facts
}

/**
 * The sensor and location readings, or nothing at all.
 *
 * Both are behind the app's own grant. Without it this returns [LiveReadings.None], so a document
 * that was not granted the capability draws an empty value instead of a position or a step count
 * it should not have.
 */
private fun live(
    context: android.content.Context,
    locationGranted: Boolean,
    sensorsGranted: Boolean,
    calendarGranted: Boolean = false,
): LiveReadings {
    if (!locationGranted && !sensorsGranted) {
        return if (calendarGranted) {
            LiveReadings(nextEvent = FactsReader(context).nextEvent())
        } else {
            LiveReadings.None
        }
    }
    val sensors = if (sensorsGranted) LiveSensors.readings() else LiveReadings.None
    if (!locationGranted) return sensors
    val fix = runCatching {
        val manager = context.getSystemService(android.location.LocationManager::class.java)
        manager?.let { service ->
            service.getLastKnownLocation(android.location.LocationManager.GPS_PROVIDER)
                ?: service.getLastKnownLocation(android.location.LocationManager.NETWORK_PROVIDER)
        }
    }.getOrNull() ?: return sensors
    return sensors.copy(
        latitude = fix.latitude,
        longitude = fix.longitude,
        accuracyM = fix.accuracy,
        nextEvent = if (calendarGranted) FactsReader(context).nextEvent() else null,
    )
}

/**
 * The photo picker, as the node layer sees it.
 *
 * A photo node cannot open a system picker by itself, so the screen that hosts the document
 * provides this. Null means no picker is available here, and the node draws its label without a
 * tap rather than pretending to open something.
 */
val LocalPhotoPicker = androidx.compose.runtime.staticCompositionLocalOf<((String) -> Unit)?> { null }

/**
 * The camera, as the node layer sees it: give it a state key and it opens the phone's camera app
 * and stores what came back under that key. Null means no camera path is available here.
 */
val LocalCameraCapture = androidx.compose.runtime.staticCompositionLocalOf<((String) -> Unit)?> { null }

/** One JSON widget, drawn at the width it is given. */
@Composable
fun JsonWidgetView(
    item: JsonItem,
    facts: Facts,
    onAction: (List<JsonAction>) -> Unit,
    modifier: Modifier = Modifier,
) {
    val model = remember(item.json) { JsonDocs.validate(item.json).model as? JsonModel.Widget }
        ?: return
    val themeset = LocalThemeset.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(themeset.widgets.cornerRadiusDp.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Box(modifier = Modifier.padding(14.dp)) {
            JsonContent(model.content, facts, onAction)
        }
    }
}

/**
 * The JSON apps and features, as tiles.
 *
 * A feature is a tile that does something; an app is a tile that opens. They sit in one row
 * because to the person using them they are the same thing: a thing they added that is now part
 * of the home screen.
 */
@Composable
fun JsonTileRow(
    items: List<JsonItem>,
    appsCount: Int,
    onOpen: (JsonItem) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (items.isEmpty()) return
    val facts = rememberJsonFacts(appsCount)
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(TILES_PER_ROW).forEach { row ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                row.forEach { item ->
                    JsonTile(item = item, facts = facts, onClick = { onOpen(item) }, modifier = Modifier.weight(1f))
                }
                repeat(TILES_PER_ROW - row.size) {
                    Box(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun JsonTile(
    item: JsonItem,
    facts: Facts,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val model = remember(item.json) { JsonDocs.validate(item.json).model }
    val label = when (model) {
        is JsonModel.Feature -> model.label
        is JsonModel.App -> model.name
        else -> item.name
    }
    val iconPackage = when (model) {
        is JsonModel.Feature -> model.icon
        is JsonModel.App -> model.iconApp
        else -> null
    }
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            JsonTileMark(label = label, packageName = iconPackage)
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = if (model is JsonModel.App) "JSON app" else "JSON feature",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
    // The facts are read so the tile row recomposes with the rest of the screen; nothing in the
    // tile itself is a reading.
    facts.hashCode()
}

/** A tile's mark: the app's own icon when it named one, otherwise its first letter. */
@Composable
private fun JsonTileMark(label: String, packageName: String?) {
    val context = LocalContext.current
    val bitmap = remember(packageName) {
        packageName?.takeIf { it.isNotBlank() }?.let { pkg ->
            runCatching { app.uncomplace.ui.widgets.appIcon(context, pkg) }.getOrNull()
        }
    }
    if (bitmap != null) {
        androidx.compose.foundation.Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier.size(28.dp),
        )
    } else {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(28.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = label.take(1).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                )
            }
        }
    }
}

/**
 * A JSON app, full screen.
 *
 * The app is a document with screens, so the whole of it is: which screen is showing, its own
 * stored values, and the runner that carries out what a tap asked for. Everything it can reach
 * comes through the capabilities the user granted it in the library.
 */
@Composable
fun JsonAppScreen(
    item: JsonItem,
    appsCount: Int,
    store: JsonStore,
    settings: SettingsStore,
    themes: ThemesetStore?,
    onClose: () -> Unit,
) {
    val model = remember(item.json) { JsonDocs.validate(item.json).model as? JsonModel.App }
    if (model == null) {
        Text("This app no longer reads as an app, so it cannot open. Its stored data stays on this phone until the launcher's own data is cleared.")
        return
    }
    val context = LocalContext.current
    var screenId by remember(item.id) { mutableStateOf(model.start) }
    // The document's own starting values come first, and anything the person has already set sits
    // on top of them: a declared "[ ]" is what a habit shows the first time it is opened, and it
    // never overwrites a value the app has already written.
    val state = store.stateFor(model)
    val granted = store.granted(model.id).mapNotNull { Capability.of(it) }.toSet()
    val facts = rememberJsonFacts(appsCount, state, granted.map { it.id }.toSet())
    var photoKey by remember(item.id) { mutableStateOf<String?>(null) }
    var pendingConfirm by remember(item.id) { mutableStateOf<Pair<String, String>?>(null) }
    var fileKey by remember(item.id) { mutableStateOf<String?>(null) }
    val filePicker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val key = fileKey
        if (uri != null && key != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            val text = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text != null) store.setState(model.id, key, text.take(4000))
        }
        fileKey = null
    }
    var biometricKey by remember(item.id) { mutableStateOf<String?>(null) }
    val biometric = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val key = biometricKey
        if (key != null) {
            store.setState(
                model.id,
                key,
                if (result.resultCode == android.app.Activity.RESULT_OK) "unlocked" else "not unlocked",
            )
        }
        biometricKey = null
    }
    var contactKey by remember(item.id) { mutableStateOf<String?>(null) }
    val contact = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val key = contactKey
        val uri = result.data?.data
        if (result.resultCode == android.app.Activity.RESULT_OK && key != null && uri != null) {
            val picked = runCatching {
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    if (!cursor.moveToFirst()) return@use null
                    val name = cursor.getString(
                        cursor.getColumnIndex(android.provider.ContactsContract.Contacts.DISPLAY_NAME),
                    )
                    val number = cursor.getString(
                        cursor.getColumnIndex(
                            android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER,
                        ),
                    )
                    listOfNotNull(name, number).joinToString(" \u00b7 ")
                }
            }.getOrNull()
            if (!picked.isNullOrBlank()) store.setState(model.id, key, picked)
        }
        contactKey = null
    }
    var cameraKey by remember(item.id) { mutableStateOf<String?>(null) }
    var cameraFile by remember(item.id) { mutableStateOf<java.io.File?>(null) }
    val camera = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val key = cameraKey
        val file = cameraFile
        if (result.resultCode == android.app.Activity.RESULT_OK && key != null && file != null &&
            file.length() > 0
        ) {
            store.setState(model.id, key, android.net.Uri.fromFile(file).toString())
        }
        cameraKey = null
        cameraFile = null
    }
    val picker = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        val key = photoKey
        if (uri != null && key != null) store.setState(model.id, key, uri.toString())
        photoKey = null
    }
    val runner = remember(item.id, granted, model, store.confirmed(model.id)) {
        JsonRunner(
            context = context,
            settings = settings,
            themes = themes,
            capabilities = granted.map { it.id }.toSet(),
            onState = { key, value -> store.setState(model.id, key, value) },
            readState = { key -> store.stateFor(model)[key] },
            onNavigate = { screen -> screenId = screen },
            onClose = onClose,
            confirmed = store.confirmed(model.id),
            onNeedConfirm = { verb, sentence -> pendingConfirm = verb to sentence },
            onPickFile = { key -> fileKey = key; filePicker.launch(arrayOf("text/*", "application/json")) },
            onBiometric = { key ->
                biometricKey = key
                val confirm = context.getSystemService(android.app.KeyguardManager::class.java)
                    ?.createConfirmDeviceCredentialIntent("Unlock", "To continue")
                if (confirm != null) {
                    biometric.launch(confirm)
                } else {
                    store.setState(model.id, key, "no lock set")
                }
            },
            onPickContact = { key -> contactKey = key; contact.launch(android.content.Intent(
                android.content.Intent.ACTION_PICK,
                android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
            )) },
        )
    }
    val screen = model.screens.firstOrNull { it.id == screenId } ?: model.screens.first()
    // The app covers the home screen, so it owns the system bars: without this its title sits
    // under the status bar and its Close button under the gesture strip.
    val bars = systemBarsInsets()
    // The confirmation a verb that reaches out of the phone asks for, in the words the person
    // will read, with the target named. Nothing behind this gate runs before it is accepted.
    pendingConfirm?.let { (verb, sentence) ->
        // The gate is a control of the theme's own, not a Material card: a verb that reaches out
        // of the phone is confirmed on the same surface as every other decision in the app.
        app.uncomplace.ui.components.ControlDialogFrame(
            title = "Allow this for this app?",
            onDismiss = { pendingConfirm = null },
            confirm = app.uncomplace.ui.components.DialogAction("Allow") {
                store.confirm(model.id, verb)
                pendingConfirm = null
            },
            dismiss = app.uncomplace.ui.components.DialogAction("Not now") {
                pendingConfirm = null
            },
        ) {
            androidx.compose.material3.Text(
                text = sentence,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
            )
        }
    }
    // Leaving the page ends anything that was live: a subscription or a recording does not
    // outlive the screen that showed it.
    androidx.compose.runtime.DisposableEffect(item.id) {
        onDispose { LiveOps.stop() }
    }
    CompositionLocalProvider(
        LocalCameraCapture provides { key: String ->
            cameraKey = key
            runCatching {
                val directory = java.io.File(context.cacheDir, "json-camera").apply { mkdirs() }
                val file = java.io.File.createTempFile("shot-", ".jpg", directory)
                cameraFile = file
                val uri = androidx.core.content.FileProvider.getUriForFile(
                    context,
                    context.packageName + ".jsonfiles",
                    file,
                )
                val intent = android.content.Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE)
                    .putExtra(android.provider.MediaStore.EXTRA_OUTPUT, uri)
                    .addFlags(android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION)
                camera.launch(intent)
            }.onFailure {
                cameraKey = null
                cameraFile = null
            }
        },
        LocalPhotoPicker provides { key: String ->
            photoKey = key
            picker.launch(
                androidx.activity.result.PickVisualMediaRequest(
                    androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia.ImageOnly,
                ),
            )
        },
    ) {
    // An app that sets its own palette draws in it. Everything the renderer draws reads its
    // colours from MaterialTheme, so one wrapper is the whole app-level colour system.
    MaterialTheme(colorScheme = appColorScheme(model.theme)) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(bars),
    ) {
        // What is live, at the top of the page, with the control that ends it. A verb that holds
        // the phone open is never invisible while it does.
        LiveOps.active?.let { live ->
            androidx.compose.foundation.layout.Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(androidx.compose.material3.MaterialTheme.colorScheme.errorContainer)
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                androidx.compose.material3.Text(
                    text = live.label,
                    style = androidx.compose.material3.MaterialTheme.typography.labelLarge,
                    color = androidx.compose.material3.MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.weight(1f),
                )
                androidx.compose.material3.TextButton(onClick = { LiveOps.stop() }) {
                    androidx.compose.material3.Text("Stop")
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = screen.title,
                style = MaterialTheme.typography.titleMedium,
                // The page title sits inside the app's own palette, so it takes the app's ink.
                // Without this it inherits whatever the launcher's surface handed down, which on
                // a dark app was nearly invisible.
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // What this app was actually granted, on its own screen. The page asks for it, the
            // store keeps it, and this is where a person can see the answer without going back
            // into the library to look for it.
            // What it holds, and when it holds nothing, that too: an app that silently has no
            // capabilities is indistinguishable from one that was never asked.
            Text(
                text = if (granted.isEmpty()) {
                    "No capabilities granted"
                } else {
                    granted.sortedBy { it.id }.joinToString(" \u00b7 ") { it.title }
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(end = 8.dp),
            )
            TextButton(onClick = onClose) { Text("Close") }
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            JsonContent(screen.content, facts, runner::run)
        }
    }
    }
    }
}

/**
 * The app's own colours, laid over the launcher's palette.
 *
 * Only the roles a document can name are replaced. Anything it leaves out keeps the launcher's
 * colour, so an app that sets nothing looks exactly as it did before this existed.
 */
@Composable
private fun appColorScheme(theme: AppTheme): androidx.compose.material3.ColorScheme {
    val base = MaterialTheme.colorScheme
    fun hex(value: String?, fallback: androidx.compose.ui.graphics.Color): androidx.compose.ui.graphics.Color =
        value?.let {
            runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(it)) }.getOrNull()
        } ?: fallback
    return base.copy(
        background = hex(theme.background, base.background),
        surface = hex(theme.surface, base.surface),
        surfaceVariant = hex(theme.surfaceHigh, base.surfaceVariant),
        onSurface = hex(theme.onSurface, base.onSurface),
        onSurfaceVariant = hex(theme.muted, base.onSurfaceVariant),
        primary = hex(theme.accent, base.primary),
        onPrimary = hex(theme.onAccent, base.onPrimary),
        primaryContainer = hex(theme.surfaceHigh, base.primaryContainer),
    )
}

private const val TILES_PER_ROW = 2

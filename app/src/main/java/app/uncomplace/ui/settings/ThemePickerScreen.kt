package app.uncomplace.ui.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.foundation.border
import androidx.compose.material3.Button
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.ThemeBlock
import app.uncomplace.data.ThemePaste
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.HomePreview
import androidx.compose.foundation.layout.asPaddingValues
import app.uncomplace.ui.systemBarsInsets
import kotlinx.coroutines.launch

/**
 * The themeset library, and the way in and out of it.
 *
 * Every themeset here is data: the ones that ship with the app, and any that were pasted in. A
 * model can write one from the schema; the JSON is pasted here, read with the reason for anything
 * it could not use, drawn as a home screen, and applied only when the user says so. Undo puts the
 * theme and the grid back the way they were.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemePickerScreen(
    store: ThemesetStore,
    apps: List<InstalledApp> = emptyList(),
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val bars = systemBarsInsets()
    val barsPadding = bars.asPaddingValues()
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    var pasting by remember { mutableStateOf(false) }
    var showingSchema by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var review by remember { mutableStateOf<ThemePaste?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    fun announce(text: String) {
        scope.launch {
            val outcome = snackbar.showSnackbar(
                message = text,
                actionLabel = context.getString(R.string.theme_undo),
                duration = SnackbarDuration.Long,
            )
            if (outcome == SnackbarResult.ActionPerformed) store.undo()
        }
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.theme_title)) },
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
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                bottom = barsPadding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            item {
                ListItem(
                    supportingContent = {
                        Text(
                            text = stringResource(R.string.theme_current_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                ) {
                    Text(
                        text = store.current.name,
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            item {
                // Three actions on one line broke "Schema" into "Sche / ma" on a 360dp
                // screen: a word never breaks in this app, so the row scrolls instead and every
                // label stays on one line.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                ) {
                    // One accent on this screen, and it is the action that starts something:
                    // paste. The other two are text buttons, so the row is not three equal
                    // marks competing with the theme list underneath it.
                    Button(onClick = { pasting = true }) {
                        Text(stringResource(R.string.theme_paste), maxLines = 1, softWrap = false)
                    }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(store.export()))
                        message = context.getString(R.string.theme_copied)
                    }) {
                        Text(
                            stringResource(R.string.theme_export),
                            maxLines = 1,
                            softWrap = false,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = { showingSchema = true }) {
                        Text(
                            stringResource(R.string.theme_schema),
                            maxLines = 1,
                            softWrap = false,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item { HorizontalDivider() }
            items(store.all(), key = { it.id }) { theme ->
                val applied = theme.id == store.current.id
                ListItem(
                    modifier = Modifier.clickable { store.select(theme.id) },
                    // The preview is the theme's own home screen, drawn by the code that draws
                    // the real one, so a theme is judged by looking rather than by applying it
                    // and living with it for a minute.
                    leadingContent = {
                        HomePreview(
                            themeset = theme,
                            apps = apps,
                            modifier = Modifier
                                .size(width = PREVIEW_WIDTH_DP.dp, height = PREVIEW_HEIGHT_DP.dp)
                                .clip(MaterialTheme.shapes.small)
                                .testTag("theme-preview-${theme.id}"),
                        )
                    },
                    supportingContent = {
                        Text(
                            text = signatureOf(theme),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    // The active row's badge sits on its own line above the name. In the
                    // trailing slot it crowded the copy button and pushed the signature to four
                    // lines, which read as a broken row.
                    overlineContent = if (applied) {
                        {
                            // A hairline chip, not a fourth accent. The accent on this screen
                            // belongs to the one button that starts something.
                            Row {
                                Text(
                                    text = stringResource(R.string.theme_applied).uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        letterSpacing = 0.08.em,
                                    ),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .border(
                                            width = 1.dp,
                                            color = MaterialTheme.colorScheme.outlineVariant,
                                            shape = MaterialTheme.shapes.small,
                                        )
                                        .padding(horizontal = 8.dp, vertical = 3.dp),
                                )
                            }
                        }
                    } else {
                        null
                    },
                    trailingContent = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!applied && theme.id in store.userThemes.map { it.id }) {
                                TextButton(onClick = {
                                    if (store.delete(theme.id)) {
                                        announce(context.getString(R.string.theme_deleted, theme.name))
                                    }
                                }) {
                                    Text(stringResource(R.string.theme_delete))
                                }
                            }
                            // Any theme, built in or pasted, comes back out as the same JSON, so
                            // a model can be handed a theme that exists and edit it.
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString(store.export(theme.id).orEmpty()))
                                message = context.getString(R.string.theme_copied_one, theme.name)
                            }) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_copy),
                                    contentDescription = stringResource(R.string.theme_copy_json, theme.name),
                                )
                            }
                        }
                    },
                ) {
                    Text(text = theme.name, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
    }

    if (pasting) {
        AlertDialog(
            onDismissRequest = { pasting = false },
            title = { Text(stringResource(R.string.theme_paste)) },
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
                        textStyle = MaterialTheme.typography.bodySmall,
                        placeholder = { Text("{ \"id\": \"mine\", \"name\": \"Mine\" }") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        review = store.preview(pasted)
                        pasting = false
                    },
                ) { Text(stringResource(R.string.theme_validate)) }
            },
            dismissButton = {
                TextButton(onClick = { pasting = false }) {
                    Text(stringResource(R.string.back))
                }
            },
        )
    }

    // Nothing is applied until it has been read, shown as a home screen, and accepted here.
    review?.let { paste ->
        val theme = (paste.block as? ThemeBlock.Upsert)?.themeset
        val deletion = paste.block as? ThemeBlock.Delete
        AlertDialog(
            onDismissRequest = { review = null },
            title = {
                Text(
                    stringResource(
                        if (paste.ok) R.string.theme_review_title else R.string.theme_review_refused,
                    ),
                )
            },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 460.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    if (theme != null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            HomePreview(
                                themeset = theme,
                                apps = apps,
                                modifier = Modifier
                                    .size(width = PREVIEW_WIDTH_DP.dp, height = PREVIEW_HEIGHT_DP.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .testTag("theme-review-preview"),
                            )
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(theme.name, style = MaterialTheme.typography.titleMedium)
                                Text(signatureOf(theme), style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                    if (deletion != null) {
                        Text(stringResource(R.string.theme_review_delete, deletion.id))
                    }
                    if (paste.report.errors.isNotEmpty()) {
                        Findings(
                            title = stringResource(R.string.theme_errors),
                            lines = paste.report.errorLines(),
                        )
                    }
                    if (paste.report.notes.isNotEmpty()) {
                        Findings(
                            title = stringResource(R.string.theme_notes),
                            lines = paste.report.noteLines(),
                        )
                    }
                    if (paste.ok && paste.report.notes.isEmpty()) {
                        Text(
                            text = stringResource(R.string.theme_review_clean),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            },
            confirmButton = {
                if (paste.ok) {
                    TextButton(
                        onClick = {
                            store.commit(paste)
                                .onSuccess { applied ->
                                    announce(
                                        context.getString(
                                            if (deletion != null) {
                                                R.string.theme_deleted
                                            } else {
                                                R.string.theme_imported
                                            },
                                            applied.name,
                                        ),
                                    )
                                }
                                .onFailure { message = it.message }
                            review = null
                            pasted = ""
                        },
                    ) {
                        Text(
                            stringResource(
                                if (deletion != null) R.string.theme_delete else R.string.theme_apply_plain,
                            ),
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    review = null
                    if (theme != null) pasting = true
                }) {
                    Text(
                        stringResource(
                            if (theme != null) R.string.theme_edit else R.string.back,
                        ),
                    )
                }
            },
        )
    }

    if (showingSchema) {
        AlertDialog(
            onDismissRequest = { showingSchema = false },
            title = { Text(stringResource(R.string.theme_schema)) },
            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = store.schema(),
                        style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(store.schema()))
                    showingSchema = false
                    message = context.getString(R.string.theme_schema_copied)
                }) { Text(stringResource(R.string.theme_copy_schema)) }
            },
            dismissButton = {
                TextButton(onClick = { showingSchema = false }) {
                    Text(stringResource(R.string.back))
                }
            },
        )
    }

    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            confirmButton = {
                TextButton(onClick = { message = null }) { Text("OK") }
            },
            text = { Text(text) },
        )
    }
}

/** What reading a block found, one line each, in the face the JSON is written in. */
@Composable
private fun Findings(title: String, lines: List<String>) {
    Spacer(Modifier.height(12.dp))
    Text(text = title, style = MaterialTheme.typography.labelMedium)
    lines.forEach { line ->
        Text(
            text = "- $line",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/**
 * One line saying what a theme does beyond its colours: the shape and density of its grid, the
 * clock, and how far its scrim lets the wallpaper through. It is the same facts the preview
 * shows, in words, for the themes whose difference is a number rather than a picture.
 */
private fun signatureOf(theme: Themeset): String {
    val shape = when (theme.icon.shape) {
        "square" -> "square icons"
        "circle" -> "circle icons"
        "rounded" -> "rounded icons"
        "arch" -> "arch icons"
        "cut" -> "cut-corner icons"
        else -> "squircle icons"
    }
    val pack = when (theme.icon.style) {
        "monochrome" -> ", monochrome"
        "duotone" -> ", duotone"
        "outline" -> ", outline"
        "pixel" -> ", pixel"
        else -> if (theme.icon.tint) ", tinted" else ""
    }
    val grid = if (theme.grid.columns == 0) "auto grid" else "${theme.grid.columns} columns"
    val clock = when (theme.clock.style) {
        "compact" -> "compact clock"
        "mono" -> "mono clock"
        "panel" -> "panel header"
        else -> "large clock"
    }
    val face = when {
        theme.type.family == "pixel" -> " \u00b7 dot-matrix type"
        theme.type.labelStyle != "normal" -> " \u00b7 ${theme.type.labelStyle} names"
        else -> ""
    }
    val texture = if (theme.texture.style == "none") "" else " \u00b7 ${theme.texture.style}"
    val motion = if (theme.motion.profile == "crisp") "" else " \u00b7 ${theme.motion.profile} motion"
    val builtIn = if (theme.id in BUILT_IN_IDS) "Built in" else "Pasted"
    return "$builtIn \u00b7 $shape$pack \u00b7 $grid \u00b7 ${theme.grid.iconSizeDp}dp \u00b7 $clock$face$texture$motion"
}

private val BUILT_IN_IDS = setOf(
    "default", "cyberpunk", "glassmorphism", "hacker-terminal", "instrument",
    "material-you", "pixelated", "tui-retro", "windows-xp",
)

/** A theme row's preview: tall enough to show two rows of icons at any theme's density. */
private const val PREVIEW_WIDTH_DP = 78
private const val PREVIEW_HEIGHT_DP = 104

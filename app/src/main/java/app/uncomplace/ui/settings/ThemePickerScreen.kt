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
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.panel.PanelSectionStrip
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.ThemeBlock
import app.uncomplace.data.ThemePaste
import app.uncomplace.data.ScreenBlock
import app.uncomplace.data.ScreenDocuments
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.ControlDialog
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlSnackbar
import app.uncomplace.ui.components.ControlTopBar
import app.uncomplace.ui.components.DialogAction
import app.uncomplace.ui.components.HomePreview
import androidx.compose.foundation.layout.asPaddingValues
import app.uncomplace.ui.systemBarsInsets
import kotlinx.coroutines.launch

/**
 * A block's colour, named the way a document names it: one of the theme's tokens, or a literal.
 * A document that names anything else never reaches here, because the reader refuses it.
 */
@Composable
private fun blockColour(token: String?): Color = when {
    token == null -> Color.Unspecified
    token == "primary" -> MaterialTheme.colorScheme.primary
    token == "onSurface" -> MaterialTheme.colorScheme.onSurface
    token == "onSurfaceVariant" -> MaterialTheme.colorScheme.onSurfaceVariant
    token.startsWith("#") -> runCatching { Color(android.graphics.Color.parseColor(token)) }
        .getOrDefault(Color.Unspecified)
    else -> Color.Unspecified
}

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
    // What was just done, said briefly at the bottom. Separate from [message], which is a dialog
    // with a button on it: the two were one variable and every dialog text also became a toast.
    var notice by remember { mutableStateOf<String?>(null) }
    // The page's own shape, read once: what is on it, in what order, in whose words.
    val document = remember { ScreenDocuments.load(context, ScreenDocuments.THEMESET_PICKER) }

    fun announce(text: String) {
        notice = text
    }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
        snackbarHost = {
            ControlSnackbar(
                message = notice,
                actionLabel = stringResource(R.string.theme_undo),
                onAction = { store.undo() },
                onDismiss = { notice = null },
            )
        },
        topBar = {
            ControlTopBar(
                title = stringResource(R.string.theme_title),
                backLabel = stringResource(R.string.back),
                onBack = onBack,
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                bottom = barsPadding.calculateBottomPadding() + 24.dp,
            ),
        ) {
            // The page's own shape is a document, not this file: what is on it, in what order, and
            // in whose words. The composables below draw the block types the document may name, and
            // the document decides which of them are here. Editing one screen is editing one
            // document; no build, no release.
            if (document == null) {
                // A page drawn from a document has to say so when it cannot be read. Coming up
                // empty reads as a themeset with nothing in it, which is a worse lie.
                item(key = "document-unreadable") {
                    ControlRow(
                        supporting = {
                            Text(
                                text = "This page is drawn from a document, and the document could not be read. The log names what was wrong with it.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                    ) {
                        Text(
                            text = stringResource(R.string.theme_title),
                            style = MaterialTheme.typography.titleMedium,
                        )
                    }
                }
            }
            document?.blocks?.forEachIndexed { index, block ->
                when (block.type) {
                    "strip" -> item(key = "block-$index-strip") {
                        Strip(block.text.orEmpty())
                    }
                    "note" -> item(key = "block-$index-note") {
                        ControlRow(
                            supporting = {
                                Text(
                                    text = if (block.textKey != null) {
                                        stringResource(R.string.theme_current_note)
                                    } else {
                                        block.text.orEmpty()
                                    },
                                    style = MaterialTheme.typography.bodySmall.copy(
                                        fontSize = block.size?.sp
                                            ?: MaterialTheme.typography.bodySmall.fontSize,
                                    ),
                                    color = blockColour(block.colour),
                                )
                            },
                        ) {}
                    }
                    "value" -> item(key = "block-$index-value") {
                        ControlRow {
                            Text(
                                text = if (block.source == "current.name") {
                                    store.current.name
                                } else {
                                    block.text.orEmpty()
                                },
                                style = MaterialTheme.typography.titleMedium.copy(
                                    fontSize = block.size?.sp
                                        ?: MaterialTheme.typography.titleMedium.fontSize,
                                ),
                                color = blockColour(block.colour),
                            )
                        }
                    }
                    "actions" -> item(key = "block-$index-actions") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 8.dp),
                ) {
                    // One accent on this screen, and it is the action that starts something:
                    // paste. The other two are text buttons, so the row is not three equal
                    // marks competing with the theme list underneath it.
                    // Square, hairline, ink: a panel's button is a bracket, not a pill.
                    if ("paste" in block.actions) {
                        OutlinedButton(
                            onClick = { pasting = true },
                            shape = MaterialTheme.shapes.small,
                        ) {
                            Text(stringResource(R.string.theme_paste), maxLines = 1, softWrap = false)
                        }
                    }
                    if ("export" in block.actions) {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = {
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
                    }
                    if ("schema" in block.actions) {
                        TextButton(shape = MaterialTheme.shapes.small, onClick = { showingSchema = true }) {
                            Text(
                                stringResource(R.string.theme_schema),
                                maxLines = 1,
                                softWrap = false,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
                    }
                    "themes" -> items(store.all(), key = { it.id }) { theme ->
                val applied = theme.id == store.current.id
                ControlRow(
                    modifier = Modifier.clickable { store.select(theme.id) },
                    // The preview is the theme's own home screen, drawn by the code that draws
                    // the real one, so a theme is judged by looking rather than by applying it
                    // and living with it for a minute.
                    leading = if (block.preview) {
                        {
                        HomePreview(
                            themeset = theme,
                            apps = apps,
                            modifier = Modifier
                                .size(width = PREVIEW_WIDTH_DP.dp, height = PREVIEW_HEIGHT_DP.dp)
                                .clip(MaterialTheme.shapes.small)
                                .testTag("theme-preview-${theme.id}"),
                        )
                        }
                    } else {
                        null
                    },
                    supporting = {
                        Text(
                            text = signatureOf(theme, store.builtInIds()),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    // The active row's badge sits on its own line above the name. In the
                    // trailing slot it crowded the copy button and pushed the signature to four
                    // lines, which read as a broken row.
                    overline = if (applied) {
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
                    trailing = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (!applied && theme.id in store.userThemes.map { it.id }) {
                                TextButton(shape = MaterialTheme.shapes.small, onClick = {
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
                    else -> Unit
                }
            }

        }
    }

    if (pasting) {
        ControlDialogFrame(
            title = stringResource(R.string.theme_paste),
            onDismiss = { pasting = false },
            confirm = DialogAction(stringResource(R.string.theme_validate)) {
                review = store.preview(pasted)
                pasting = false
            },
            dismiss = DialogAction(stringResource(R.string.back)) { pasting = false },
        ) {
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
        }
    }

    // Nothing is applied until it has been read, shown as a home screen, and accepted here.
    review?.let { paste ->
        val theme = (paste.block as? ThemeBlock.Upsert)?.themeset
        val deletion = paste.block as? ThemeBlock.Delete
        ControlDialogFrame(
            title = stringResource(
                if (paste.ok) R.string.theme_review_title else R.string.theme_review_refused,
            ),
            onDismiss = { review = null },
            confirm = DialogAction(
                stringResource(
                    if (deletion != null) R.string.theme_delete else R.string.theme_apply_plain,
                ),
            ) {
                if (paste.ok) {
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
                }
            },
            dismiss = DialogAction(
                stringResource(if (theme != null) R.string.theme_edit else R.string.back),
            ) {
                review = null
                if (theme != null) pasting = true
            },
        ) {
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
                                Text(signatureOf(theme, store.builtInIds()), style = MaterialTheme.typography.bodySmall)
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
        }
    }

    if (showingSchema) {
        ControlDialogFrame(
            title = stringResource(R.string.theme_schema),
            onDismiss = { showingSchema = false },
            confirm = DialogAction(stringResource(R.string.theme_copy_schema)) {
                clipboard.setText(AnnotatedString(store.schema()))
                showingSchema = false
                message = context.getString(R.string.theme_schema_copied)
            },
            dismiss = DialogAction(stringResource(R.string.back)) { showingSchema = false },
        ) {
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
        }
    }

    if (message != null) {
        ControlDialog(
            title = null,
            body = message.orEmpty(),
            confirm = stringResource(R.string.json_ok),
            onConfirm = { message = null },
            onDismiss = { message = null },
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
private fun signatureOf(theme: Themeset, builtInIds: Set<String>): String {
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
    val grid = when {
        theme.grid.flow == "list" -> "list"
        theme.grid.columns == 0 -> "auto grid"
        else -> "${theme.grid.columns} columns"
    }
    val clock = when (theme.clock.style) {
        "compact" -> "compact clock"
        "mono" -> "mono clock"
        "panel" -> "panel header"
        "bitmap" -> "block clock"
        "ascii" -> "character clock"
        "hairline" -> "segment clock"
        else -> "large clock"
    }
    // Where the header sits, and whether names exist at all: two things a theme can change that
    // are visible from across a room, so the line that describes a theme says them.
    val placement = when (theme.clock.placement) {
        "bottom" -> " at the foot"
        "none" -> ", no clock"
        else -> ""
    }
    // Every theme names its apps now, so there is no "no names" to report. A line that says
    // otherwise is a page describing a state the app cannot be in.
    val names = ""
    val face = when {
        theme.type.family == "pixel" -> " \u00b7 dot-matrix type"
        theme.type.labelStyle != "normal" -> " \u00b7 ${theme.type.labelStyle} names"
        else -> ""
    }
    val texture = if (theme.texture.style == "none") "" else " \u00b7 ${theme.texture.style}"
    val motion = if (theme.motion.profile == "crisp") "" else " \u00b7 ${theme.motion.profile} motion"
    val builtIn = if (theme.id in builtInIds) "Built in" else "Pasted"
    return "$builtIn \u00b7 $shape$pack \u00b7 $grid \u00b7 ${theme.grid.iconSizeDp}dp \u00b7 $clock$placement$names$face$texture$motion"
}

/** A theme row's preview: tall enough to show two rows of icons at any theme's density. */
private const val PREVIEW_WIDTH_DP = 78
private const val PREVIEW_HEIGHT_DP = 104

/** The strip a picker's bands open with: the panel's own label, bracketed. */
@Composable
private fun Strip(label: String) {
    PanelSectionStrip(
        label = label,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        strong = true,
    )
}

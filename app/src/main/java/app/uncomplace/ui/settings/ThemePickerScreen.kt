package app.uncomplace.ui.settings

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
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.HomePreview
import androidx.compose.foundation.layout.asPaddingValues
import app.uncomplace.ui.systemBarsInsets

/**
 * The themeset library, and the way in and out of it.
 *
 * Every themeset here is data: the seven that ship with the app, and any that were pasted in. A
 * model can write one from the schema, the JSON is pasted here, it is read with defaults so a
 * partial themeset still applies, and it is live the moment it is accepted. The current themeset
 * comes back out as the same JSON, ready to paste into a model again.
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

    var pasting by remember { mutableStateOf(false) }
    var showingSchema by remember { mutableStateOf(false) }
    var pasted by remember { mutableStateOf("") }
    var message by remember { mutableStateOf<String?>(null) }

    Scaffold(
        contentWindowInsets = androidx.compose.foundation.layout.WindowInsets(0, 0, 0, 0),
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
                Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                    TextButton(onClick = { pasting = true }) {
                        Text(stringResource(R.string.theme_paste))
                    }
                    TextButton(onClick = {
                        clipboard.setText(AnnotatedString(store.export()))
                        message = context.getString(R.string.theme_copied)
                    }) {
                        Text(stringResource(R.string.theme_export))
                    }
                    TextButton(onClick = { showingSchema = true }) {
                        Text(stringResource(R.string.theme_schema))
                    }
                }
            }
            item { HorizontalDivider() }
            items(store.all(), key = { it.id }) { theme ->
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
                    trailingContent = {
                        if (theme.id == store.current.id) {
                            Text(
                                text = stringResource(R.string.theme_applied),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                        } else if (theme.id in store.userThemes.map { it.id }) {
                            TextButton(onClick = { store.delete(theme.id) }) {
                                Text(stringResource(R.string.theme_delete))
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
                        textStyle = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                        placeholder = { Text("{ \"id\": \"mine\", \"name\": \"Mine\" }") },
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        store.import(pasted)
                            .onSuccess { message = context.getString(R.string.theme_imported, it.name) }
                            .onFailure { message = it.message }
                        pasting = false
                        pasted = ""
                    },
                ) { Text(stringResource(R.string.theme_import)) }
            },
            dismissButton = {
                TextButton(onClick = { pasting = false }) {
                    Text(stringResource(R.string.back))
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
                        text = app.uncomplace.data.Themeset.SCHEMA_DOC,
                        style = MaterialTheme.typography.bodySmall.copy(
                            fontFamily = FontFamily.Monospace,
                        ),
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    clipboard.setText(AnnotatedString(app.uncomplace.data.Themeset.SCHEMA_DOC))
                    showingSchema = false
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

package app.uncomplace.capsule

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The two pages of the panel: the apps, and the scratch note. */
private enum class MenuPage { Apps, Notes }

/** How many columns the panel's grid is drawn in. */
private const val COLUMNS = 4

/**
 * The notch menu: the favourite apps that drop from the cutout, folders of apps inside it, and a
 * scratch note, all inside the capsule's own window. It is drawn under the pill rather than in a
 * second window, so the pill stays where the person put it and the panel arrives attached to it.
 */
@Composable
fun NotchMenuPanel(
    menu: CapsuleMenuStore,
    notes: QuickNotesStore,
    onLaunch: (String) -> Unit,
    onFocusChange: (Boolean) -> Unit,
    onClose: () -> Unit,
) {
    var page by remember { mutableStateOf(MenuPage.Apps) }
    var openFolderId by remember { mutableStateOf<String?>(null) }
    var draft by remember { mutableStateOf("") }
    var editingId by remember { mutableStateOf<String?>(null) }

    val openFolder = openFolderId?.let { id ->
        menu.entries.firstOrNull { it.id == "folder:$id" } as? MenuEntry.Folder
    }
    val components = remember(menu.entries) {
        menu.entries.flatMap { entry ->
            when (entry) {
                is MenuEntry.App -> listOf(entry.app.component)
                is MenuEntry.Folder -> entry.apps.map { it.component }
            }
        }
    }
    val icons = rememberMenuIcons(components)

    // A scratch note is worth keeping even when the panel is closed without pressing Save: the
    // text is written down when the editor is left, not only when the button is tapped.
    fun saveDraft() {
        if (draft.isBlank()) return
        val id = editingId
        if (id == null) notes.add(draft) else notes.update(id, draft)
        draft = ""
        editingId = null
    }

    // Only the note editor wants the keyboard; the rest of the panel never takes focus.
    LaunchedEffect(page) { onFocusChange(page == MenuPage.Notes) }
    DisposableEffect(Unit) { onDispose { onFocusChange(false) } }

    Card(shape = MaterialTheme.shapes.small, 
        shape = RoundedCornerShape(CapsuleGeometry.EXPANDED_CORNER_DP.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        // A fixed width, the same as the expanded card: in a wrap-content window a fillMaxWidth
        // panel would ask for the whole screen.
        modifier = Modifier
            .padding(top = 8.dp)
            .width(CapsuleGeometry.EXPANDED_WIDTH_DP.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
            when (page) {
                MenuPage.Apps -> {
                    AppsHeader(
                        title = openFolder?.name ?: "Favourite apps",
                        inFolder = openFolder != null,
                        onBack = { openFolderId = null },
                        onNotes = {
                            editingId = null
                            draft = ""
                            page = MenuPage.Notes
                        },
                        onClose = {
                            saveDraft()
                            onClose()
                        },
                    )
                    if (openFolder != null) {
                        EntryGrid(
                            entries = openFolder.apps.map { app ->
                                MenuEntry.App(app)
                            },
                            icons = icons,
                            onOpen = { app ->
                                onLaunch(app.component)
                                onClose()
                            },
                        )
                    } else if (menu.entries.isEmpty()) {
                        Text(
                            text = "Nothing here yet. Add favourite apps in the capsule's settings.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 12.dp),
                        )
                    } else {
                        EntryGrid(
                            entries = menu.entries,
                            icons = icons,
                            onOpen = { app ->
                                onLaunch(app.component)
                                onClose()
                            },
                            onOpenFolder = { folder -> openFolderId = folder.folderId },
                        )
                    }
                }

                MenuPage.Notes -> {
                    NotesHeader(
                        onBack = {
                            saveDraft()
                            page = MenuPage.Apps
                        },
                        onClose = {
                            saveDraft()
                            onClose()
                        },
                    )
                    OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("A scratch note") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                    )
                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        TextButton(
                            onClick = {
                                draft = ""
                                editingId = null
                            },
                        ) { Text("Clear") }
                        FilledTonalButton(onClick = { saveDraft() }) {
                            Text(if (editingId == null) "Save" else "Update")
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    notes.notes.take(3).forEach { note ->
                        ListItem(
                            headlineContent = {
                                Text(
                                    text = QuickNotes.firstLine(note),
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            supportingContent = {
                                Text(
                                    text = QuickNotes.stamp(note.createdAt),
                                    style = MaterialTheme.typography.labelSmall,
                                )
                            },
                            trailingContent = {
                                IconButton(onClick = { notes.remove(note.id) }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_delete),
                                        contentDescription = "Delete the note",
                                    )
                                }
                            },
                            colors = ListItemDefaults.colors(containerColor = Color.Transparent),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    draft = note.text
                                    editingId = note.id
                                },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AppsHeader(
    title: String,
    inFolder: Boolean,
    onBack: () -> Unit,
    onNotes: () -> Unit,
    onClose: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        if (inFolder) {
            IconButton(onClick = onBack) {
                Icon(
                    painter = painterResource(R.drawable.ic_arrow_back),
                    contentDescription = "Back to the menu",
                )
            }
        }
        Text(
            text = title,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onNotes) { Text("Note") }
        TextButton(onClick = onClose) { Text("Done") }
    }
}

@Composable
private fun NotesHeader(onBack: () -> Unit, onClose: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        IconButton(onClick = onBack) {
            Icon(
                painter = painterResource(R.drawable.ic_arrow_back),
                contentDescription = "Back to the menu",
            )
        }
        Text(
            text = "Quick note",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClose) { Text("Done") }
    }
}

/** The grid of tiles, four to a row, with folders opening in place rather than in a new surface. */
@Composable
private fun EntryGrid(
    entries: List<MenuEntry>,
    icons: Map<String, ImageBitmap>,
    onOpen: (MenuApp) -> Unit,
    onOpenFolder: (MenuEntry.Folder) -> Unit = {},
) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        entries.chunked(COLUMNS).forEach { row ->
            Row(
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                row.forEach { entry ->
                    when (entry) {
                        is MenuEntry.App -> AppTileSmall(
                            label = entry.app.label,
                            icon = icons[entry.app.component],
                            onClick = { onOpen(entry.app) },
                            modifier = Modifier.weight(1f),
                        )

                        is MenuEntry.Folder -> FolderTile(
                            name = entry.name,
                            count = entry.apps.size,
                            icons = entry.apps.mapNotNull { icons[it.component] },
                            onClick = { onOpenFolder(entry) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
                repeat(COLUMNS - row.size) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun AppTileSmall(
    label: String,
    icon: ImageBitmap?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
            )
        } else {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surfaceContainerHighest,
                modifier = Modifier.size(40.dp),
            ) {}
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/** A folder draws the first four of its own icons, so it says what is in it without a glyph. */
@Composable
private fun FolderTile(
    name: String,
    count: Int,
    icons: List<ImageBitmap>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp, horizontal = 2.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHighest,
            modifier = Modifier.size(40.dp),
        ) {
            Column(
                verticalArrangement = Arrangement.SpaceEvenly,
                modifier = Modifier.padding(4.dp),
            ) {
                icons.take(4).chunked(2).forEach { pair ->
                    Row(
                        horizontalArrangement = Arrangement.SpaceEvenly,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        pair.forEach { icon ->
                            Image(
                                bitmap = icon,
                                contentDescription = null,
                                modifier = Modifier.size(15.dp),
                            )
                        }
                    }
                }
                if (icons.isEmpty()) {
                    Text(
                        text = "$count",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            text = name,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * Icons are decoded off the main thread once per set of components, because a first decode of
 * forty icons on the frame the panel opens would be a visible stall.
 */
@Composable
private fun rememberMenuIcons(components: List<String>): Map<String, ImageBitmap> {
    val context = LocalContext.current
    var icons by remember { mutableStateOf<Map<String, ImageBitmap>>(emptyMap()) }
    LaunchedEffect(components) {
        icons = withContext(Dispatchers.IO) { CapsuleMenuIcons.load(context, components) }
    }
    return icons
}

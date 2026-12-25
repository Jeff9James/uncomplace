package app.uncomplace.lock

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import android.widget.FrameLayout
import app.uncomplace.ui.components.ControlSlider
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.data.PlacedWidget
import app.uncomplace.data.WidgetSlot
import app.uncomplace.data.WidgetStore
import app.uncomplace.data.WidgetSurface
import app.uncomplace.ui.widgets.WidgetOffer
import app.uncomplace.ui.widgets.WidgetPickerSheet
import app.uncomplace.ui.widgets.placeWidget
import app.uncomplace.ui.widgets.widgetOffersByApp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * The lock panel: one surface drawn above the keyguard, with a page for each thing the user asked
 * to reach without unlocking.
 *
 * It is deliberately one composable used by both hosts, so what the preview in settings draws is
 * what the lock screen draws. Nothing on it is a sample: the time is the phone's, the widgets are
 * the widgets, the notifications are the ones that arrived, and the readings on the status page
 * come from the system at the moment the page is open.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LockPanel(
    settings: LockSettingsStore,
    widgets: WidgetStore,
    notes: NotesStore,
    calendar: LocalCalendarStore,
    host: AppWidgetHost,
    onAddWidget: (WidgetOffer) -> Unit,
    onNeedsSystemBind: (Int, AppWidgetProviderInfo) -> Unit,
    onClose: () -> Unit,
    onUnlock: () -> Unit,
    onOpenHistory: () -> Unit,
) {
    val context = LocalContext.current
    val pages = settings.pages
    var page by remember { mutableStateOf(pages.firstOrNull() ?: LockPage.NOTIFICATIONS) }
    // The page the user is on may have been switched off in settings while the panel was open.
    LaunchedEffect(pages) {
        if (page !in pages) page = pages.firstOrNull() ?: LockPage.NOTIFICATIONS
    }
    val accent = if (settings.accentArgb == 0) {
        MaterialTheme.colorScheme.primary
    } else {
        Color(settings.accentArgb)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.86f)),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            LockHeader(onClose = onClose, onUnlock = onUnlock, accent = accent)
            Box(modifier = Modifier.weight(1f)) {
                when (page) {
                    LockPage.WIDGETS -> WidgetsPage(
                        widgets = widgets,
                        host = host,
                        settings = settings,
                        onAddWidget = onAddWidget,
                        onNeedsSystemBind = onNeedsSystemBind,
                        accent = accent,
                    )

                    LockPage.NOTIFICATIONS -> NotificationsPage(
                        settings = settings,
                        accent = accent,
                        onOpenHistory = onOpenHistory,
                    )

                    LockPage.CONTROLS -> ControlsPage(accent = accent)
                    LockPage.NOTES -> NotesPage(notes = notes, accent = accent)
                    LockPage.CALENDAR -> CalendarPage(
                        calendar = calendar,
                        accent = accent,
                        timeOnly = settings.calendarTimeOnly,
                    )
                    LockPage.STATUS -> StatusPage(accent = accent)
                }
            }
            PageBar(
                pages = pages,
                current = page,
                accent = accent,
                onSelect = { page = it },
            )
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun LockHeader(onClose: () -> Unit, onUnlock: () -> Unit, accent: Color) {
    val now by produceState<LocalDateTime>(initialValue = LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(1_000L)
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(
                text = now.format(DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault())),
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
            )
            Text(
                text = now.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())),
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
            )
        }
        Spacer(modifier = Modifier.weight(1f))
        TextButton(onClick = onUnlock) {
            Text("Unlock", color = accent)
        }
        TextButton(onClick = onClose) {
            Text("Close", color = Color.White.copy(alpha = 0.8f))
        }
    }
}

@Composable
private fun PageBar(
    pages: List<LockPage>,
    current: LockPage,
    accent: Color,
    onSelect: (LockPage) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        pages.forEach { entry ->
            ControlChip(
                label = pageLabel(entry),
                selected = entry == current,
                onClick = { onSelect(entry) },
            )
        }
    }
}

private fun pageLabel(page: LockPage): String = when (page) {
    LockPage.WIDGETS -> "Widgets"
    LockPage.NOTIFICATIONS -> "Notifications"
    LockPage.CONTROLS -> "Controls"
    LockPage.NOTES -> "Notes"
    LockPage.CALENDAR -> "Calendar"
    LockPage.STATUS -> "Status"
}

/* ------------------------------------------------------------------------------------------- *
 * Widgets
 * ------------------------------------------------------------------------------------------- */

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WidgetsPage(
    widgets: WidgetStore,
    host: AppWidgetHost,
    settings: LockSettingsStore,
    onAddWidget: (WidgetOffer) -> Unit,
    onNeedsSystemBind: (Int, AppWidgetProviderInfo) -> Unit,
    accent: Color,
) {
    val context = LocalContext.current
    val slots = widgets.slotsOn(WidgetSurface.LOCK)
    var editing by remember { mutableStateOf(false) }
    var showPicker by remember { mutableStateOf(false) }
    var groups by remember { mutableStateOf(emptyList<Pair<String, List<WidgetOffer>>>()) }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (slots.isEmpty()) "No widgets on the lock screen yet" else "${slots.size} on the lock screen",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
            )
            Spacer(modifier = Modifier.weight(1f))
            if (slots.isNotEmpty()) {
                TextButton(onClick = { editing = !editing }) {
                    Text(if (editing) "Done" else "Edit", color = accent)
                }
            }
            TextButton(onClick = {
                groups = widgetOffersByApp(context)
                showPicker = true
            }) {
                Text("Add", color = accent)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(slots, key = { it.id }) { slot ->
                val widget = slot.active
                if (widget != null) {
                    Column {
                        if (editing) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = widget.label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = Color.White.copy(alpha = 0.8f),
                                )
                                Spacer(modifier = Modifier.weight(1f))
                                TextButton(onClick = {
                                    widgets.remove(widget.appWidgetId)
                                    host.deleteAppWidgetId(widget.appWidgetId)
                                }) {
                                    Text("Remove", color = accent)
                                }
                                TextButton(onClick = {
                                    widgets.moveToSurface(slot.id, WidgetSurface.HOME)
                                }) {
                                    Text("To home", color = accent)
                                }
                            }
                        }
                        LockWidgetView(host = host, widget = widget)
                    }
                }
            }
        }
    }

    if (showPicker) {
        WidgetPickerSheet(
            groups = groups,
            host = host,
            onPick = { offer ->
                placeWidget(
                    context = context,
                    host = host,
                    offer = offer,
                    onBound = { placed -> widgets.add(placed, WidgetSurface.LOCK) },
                    onNeedsSystemBind = onNeedsSystemBind,
                )
                showPicker = false
            },
            onRefresh = { groups = widgetOffersByApp(context) },
            onDismiss = { showPicker = false },
        )
    }
}

/**
 * One hosted widget on the panel.
 *
 * The system owns the view. A widget whose app was uninstalled throws when the view is created,
 * and the row says so instead of leaving a hole; a widget that cannot be drawn over the keyguard
 * (some providers refuse a window that is not an activity's) draws its own error, which is the
 * provider's answer rather than something this app can fix.
 */
@Composable
private fun LockWidgetView(host: AppWidgetHost, widget: PlacedWidget) {
    val context = LocalContext.current
    AndroidView(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 80.dp),
        factory = { viewContext ->
            val manager = android.appwidget.AppWidgetManager.getInstance(viewContext)
            val info = runCatching { manager.getAppWidgetInfo(widget.appWidgetId) }.getOrNull()
            val child = runCatching { host.createView(viewContext, widget.appWidgetId, info) }
                .getOrElse {
                    android.widget.TextView(viewContext).apply {
                        text = "${widget.label} is no longer available"
                        setTextColor(0xFFC9C5D0.toInt())
                        val padding = (16 * context.resources.displayMetrics.density).toInt()
                        setPadding(padding, padding, padding, padding)
                    }
                }
            FrameLayout(viewContext).apply {
                addView(
                    child,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ),
                )
            }
        },
    )
}

/* ------------------------------------------------------------------------------------------- *
 * Notifications
 * ------------------------------------------------------------------------------------------- */

@Composable
private fun NotificationsPage(
    settings: LockSettingsStore,
    accent: Color,
    onOpenHistory: () -> Unit,
) {
    val context = LocalContext.current
    var filterPackage by remember { mutableStateOf<String?>(null) }
    val visible = LockNotifications.ordered(settings.pinnedKeys)
        .filter { settings.isVisible(it) }
        .filter { filterPackage == null || it.packageName == filterPackage }
        // Grouping by person is a real regroup, not a label: pinned first, then one person's
        // notifications together, in the order they arrived. An entry with no sender keeps its
        // place at the end of its own group rather than being dropped.
        .let { list ->
            if (!settings.groupByPerson) {
                list
            } else {
                list.sortedWith(
                    compareByDescending<LockNotification> { it.key in settings.pinnedKeys }
                        .thenBy { it.person?.lowercase() ?: "\uFFFF" }
                        .thenByDescending { it.postedAt },
                )
            }
        }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = if (visible.isEmpty()) {
                    "Nothing to show"
                } else {
                    "${visible.size} notification${if (visible.size == 1) "" else "s"}"
                },
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.7f),
            )
            Spacer(modifier = Modifier.weight(1f))
            if (visible.isNotEmpty()) {
                TextButton(onClick = {
                    visible.filter { it.key !in settings.keptKeys && it.canDismiss }
                        .forEach { entry -> LockNotificationActions.cancel(entry.key) }
                }) {
                    Text("Clear all", color = accent)
                }
            }
        }
        if (filterPackage != null) {
            TextButton(onClick = { filterPackage = null }) {
                Text("Showing one app · show all", color = accent)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(visible, key = { it.key }) { entry ->
                NotificationCard(
                    entry = entry,
                    settings = settings,
                    accent = accent,
                    onOpen = {
                        if (entry.canOpen) LockNotificationActions.open(entry.key)
                    },
                    onFilter = { filterPackage = entry.packageName },
                )
            }
            item {
                TextButton(onClick = onOpenHistory) {
                    Text("History", color = accent)
                }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun NotificationCard(
    entry: LockNotification,
    settings: LockSettingsStore,
    accent: Color,
    onOpen: () -> Unit,
    onFilter: () -> Unit,
) {
    val hideSender = settings.isHidden(entry.packageName, HiddenPart.SENDER)
    val hideText = settings.isHidden(entry.packageName, HiddenPart.TEXT)
    val hideMedia = settings.isHidden(entry.packageName, HiddenPart.MEDIA)
    val hideAvatar = settings.isHidden(entry.packageName, HiddenPart.AVATAR)
    val pinned = entry.key in settings.pinnedKeys
    val kept = entry.key in settings.keptKeys
    // Which card is being answered, if any. One at a time: two open reply fields on a lock screen
    // is two messages half written.
    var replying by remember { mutableStateOf<String?>(null) }

    Card(shape = MaterialTheme.shapes.small, modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onOpen,
                onLongClick = { settings.togglePinned(entry.key) },
                onLongClickLabel = if (pinned) "Unpin" else "Pin to the top",
            ),
        colors = CardDefaults.cardColors(containerColor = Color.White.copy(alpha = 0.08f)),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = entry.appLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = accent,
                )
                if (pinned) {
                    Text(
                        text = "  Pinned",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
                if (kept) {
                    Text(
                        text = "  Kept",
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White.copy(alpha = 0.6f),
                    )
                }
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = formatTime(entry.postedAt),
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.5f),
                )
            }
            // A withheld notification is a neutral row. The app's name and the fact that
            // something arrived, and nothing else: no title, no sender, no text, no picture, and
            // no action that would open or answer it while the phone is locked.
            if (entry.withheld) {
                Text(
                    text = "Notification",
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White.copy(alpha = 0.7f),
                    modifier = Modifier.padding(top = 4.dp),
                )
                Text(
                    text = "Unlock to see it",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.55f),
                    modifier = Modifier.padding(top = 2.dp),
                )
                if (entry.canDismiss) {
                    Row(modifier = Modifier.padding(top = 6.dp)) {
                        TextButton(onClick = { LockNotificationActions.cancel(entry.key) }) {
                            Text("Dismiss", color = accent)
                        }
                    }
                }
                return@Column
            }
            // The avatar the app published, drawn only when the person has not hidden avatars for
            // this app. It is the app's own image, not one this app made up.
            if (entry.avatar != null && !hideAvatar) {
                androidx.compose.foundation.Image(
                    bitmap = entry.avatar,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .padding(top = 6.dp)
                        .size(36.dp)
                        .clip(androidx.compose.foundation.shape.CircleShape),
                )
            }
            val heading = when {
                hideSender -> null
                entry.person != null -> entry.person
                else -> entry.title
            }
            if (!heading.isNullOrBlank()) {
                Text(
                    text = heading,
                    style = MaterialTheme.typography.titleSmall,
                    color = Color.White,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
            if (!hideText && !entry.text.isNullOrBlank()) {
                Text(
                    text = entry.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            // The picture itself, when the app published one and pictures are not hidden for this
            // app. Before this the card only said a picture had arrived; a preview is the point.
            if (entry.picture != null && !hideMedia) {
                androidx.compose.foundation.Image(
                    bitmap = entry.picture,
                    contentDescription = null,
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                    modifier = Modifier
                        .padding(top = 8.dp)
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(androidx.compose.foundation.shape.RoundedCornerShape(12.dp)),
                )
            }
            if (entry.hasPicture && !hideMedia) {
                Text(
                    text = "This notification carries a picture",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.5f),
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
            Row(modifier = Modifier.padding(top = 6.dp)) {
                TextButton(onClick = { settings.toggleKept(entry.key) }) {
                    Text(if (kept) "Let clear all take it" else "Keep", color = accent)
                }
                TextButton(onClick = onFilter) {
                    Text("Only this app", color = accent)
                }
                if (entry.canDismiss) {
                    TextButton(onClick = { LockNotificationActions.cancel(entry.key) }) {
                        Text("Dismiss", color = accent)
                    }
                }
                if (entry.canReply) {
                    TextButton(onClick = { replying = if (replying == entry.key) null else entry.key }) {
                        Text(if (replying == entry.key) "Cancel" else "Reply", color = accent)
                    }
                }
            }
            // The reply field only exists for a notification whose own app attached a reply, and
            // it writes through that action: a panel cannot answer a message any other way.
            if (replying == entry.key && entry.canReply) {
                var draft by remember(entry.key) { mutableStateOf("") }
                Row(
                    modifier = Modifier.padding(top = 4.dp),
                    verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                ) {
                    androidx.compose.material3.OutlinedTextField(
                        value = draft,
                        onValueChange = { draft = it },
                        placeholder = { Text("Reply") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    androidx.compose.material3.TextButton(
                        onClick = {
                            if (LockNotificationActions.reply(entry.key, draft)) {
                                draft = ""
                                replying = null
                            }
                        },
                    ) {
                        Text("Send", color = accent)
                    }
                }
            }
        }
    }
}

private fun formatTime(timestamp: Long): String =
    java.text.SimpleDateFormat("HH:mm", Locale.getDefault()).format(java.util.Date(timestamp))


/* ------------------------------------------------------------------------------------------- *
 * Controls
 * ------------------------------------------------------------------------------------------- */

@Composable
private fun ControlsPage(accent: Color) {
    val context = LocalContext.current
    val controls = remember(context) { LockControls(context) }
    val brightness = produceState<Float>(initialValue = controls.brightness()) {
        while (true) {
            value = controls.brightness()
            delay(2_000L)
        }
    }
    val torch = produceState<Boolean>(initialValue = controls.isTorchOn()) {
        while (true) {
            value = controls.isTorchOn()
            delay(2_000L)
        }
    }
    val volume = produceState<Float>(initialValue = controls.volumeFraction()) {
        while (true) {
            value = controls.volumeFraction()
            delay(2_000L)
        }
    }
    val dnd = produceState<Boolean>(initialValue = controls.isDoNotDisturb()) {
        while (true) {
            value = controls.isDoNotDisturb()
            delay(2_000L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        ControlRow(
            title = "Flashlight",
            value = if (torch.value) "On" else "Off",
            action = "Turn ${if (torch.value) "off" else "on"}",
            accent = accent,
            enabled = controls.hasFlashlight(),
            onAction = { controls.toggleTorch() },
        )
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Brightness", color = Color.White, modifier = Modifier.weight(1f))
                Text("${(brightness.value * 100).toInt()}%", color = Color.White.copy(alpha = 0.7f))
            }
            if (controls.canWriteBrightness()) {
                ControlSlider(
                    value = brightness.value,
                    onValueChange = { controls.setBrightness(it) },
                    valueRange = 0.05f..1f,
                )
            } else {
                TextButton(onClick = { controls.requestBrightnessPermission(context) }) {
                    Text("Allow changing brightness", color = accent)
                }
            }
        }
        Column {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Volume", color = Color.White, modifier = Modifier.weight(1f))
                Text("${(volume.value * 100).toInt()}%", color = Color.White.copy(alpha = 0.7f))
            }
            ControlSlider(
                value = volume.value,
                onValueChange = { controls.setVolumeFraction(it) },
                valueRange = 0f..1f,
            )
        }
        ControlRow(
            title = "Do not disturb",
            value = if (dnd.value) "On" else "Off",
            action = if (controls.canSetDoNotDisturb()) {
                "Turn ${if (dnd.value) "off" else "on"}"
            } else {
                "Allow access"
            },
            accent = accent,
            enabled = true,
            onAction = {
                if (controls.canSetDoNotDisturb()) {
                    controls.toggleDoNotDisturb()
                } else {
                    controls.openDoNotDisturbAccess(context)
                }
            },
        )
        ControlRow(
            title = "Camera",
            value = "",
            action = "Open",
            accent = accent,
            enabled = true,
            onAction = { controls.openCamera(context) },
        )
        MusicRow(accent = accent)
        ShortcutRow(accent = accent)
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun ControlRow(
    title: String,
    value: String,
    action: String,
    accent: Color,
    enabled: Boolean,
    onAction: () -> Unit,
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White)
            if (value.isNotEmpty()) {
                Text(value, color = Color.White.copy(alpha = 0.6f), style = MaterialTheme.typography.bodySmall)
            }
        }
        TextButton(onClick = onAction, enabled = enabled) {
            Text(action, color = if (enabled) accent else Color.White.copy(alpha = 0.3f))
        }
    }
}

@Composable
private fun MusicRow(accent: Color) {
    val context = LocalContext.current
    val music = remember(context) { LockMusic(context) }
    val nowPlaying by produceState<Pair<Boolean, String>?>(initialValue = music.nowPlaying()) {
        while (true) {
            value = music.nowPlaying()
            delay(2_000L)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text("Music", color = Color.White)
            Text(
                text = nowPlaying?.second ?: "Nothing playing",
                color = Color.White.copy(alpha = 0.6f),
                style = MaterialTheme.typography.bodySmall,
            )
        }
        TextButton(
            onClick = { music.togglePlayPause() },
            enabled = nowPlaying != null,
        ) {
            Text(
                text = if (nowPlaying?.first == true) "Pause" else "Play",
                color = if (nowPlaying != null) accent else Color.White.copy(alpha = 0.3f),
            )
        }
        TextButton(onClick = { music.next() }, enabled = nowPlaying != null) {
            Text("Next", color = if (nowPlaying != null) accent else Color.White.copy(alpha = 0.3f))
        }
    }
}

@Composable
private fun ShortcutRow(accent: Color) {
    val context = LocalContext.current
    val shortcuts by produceState<List<Pair<String, Intent>>>(initialValue = emptyList()) {
        value = runCatching { LockShortcuts(context).shortcuts(limit = 4) }.getOrDefault(emptyList())
    }
    if (shortcuts.isEmpty()) return
    Column {
        Text("Shortcuts", color = Color.White)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            shortcuts.forEach { (label, intent) ->
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(
                            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                }) {
                    Text(label, color = accent)
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------------------------- *
 * Notes
 * ------------------------------------------------------------------------------------------- */

@Composable
private fun NotesPage(notes: NotesStore, accent: Color) {
    var draft by remember { mutableStateOf("") }
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("A note") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    notes.add(draft)
                    draft = ""
                },
                enabled = draft.isNotBlank(),
            ) {
                Text("Add", color = accent)
            }
        }
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(
                start = 12.dp,
                end = 12.dp,
                top = 8.dp,
                bottom = 24.dp,
            ),
        ) {
            items(notes.notes, key = { it.id }) { note ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = note.done, onCheckedChange = { notes.toggle(note.id) })
                    Text(
                        text = note.text,
                        color = if (note.done) Color.White.copy(alpha = 0.5f) else Color.White,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { notes.remove(note.id) }) {
                        Text("Delete", color = accent)
                    }
                }
            }
        }
    }
}

/* ------------------------------------------------------------------------------------------- *
 * Calendar
 * ------------------------------------------------------------------------------------------- */

@Composable
private fun CalendarPage(calendar: LocalCalendarStore, accent: Color, timeOnly: Boolean) {
    val today = remember { LocalDate.now() }
    var month by remember { mutableStateOf(YearMonth.from(today)) }
    var selected by remember { mutableStateOf(today) }
    var draft by remember { mutableStateOf("") }
    // Three views of the same calendar: a year of months, a month of days, and the day's entries.
    var yearView by remember { mutableStateOf(false) }
    val year = month.year

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = {
                if (yearView) {
                    month = month.minusYears(1)
                } else {
                    month = month.minusMonths(1)
                }
            }) {
                Text("Previous", color = accent)
            }
            Text(
                text = if (yearView) {
                    year.toString()
                } else {
                    month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.getDefault()))
                },
                color = Color.White,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = {
                if (yearView) {
                    month = month.plusYears(1)
                } else {
                    month = month.plusMonths(1)
                }
            }) {
                Text("Next", color = accent)
            }
            TextButton(onClick = { yearView = !yearView }) {
                Text(if (yearView) "Month" else "Year", color = accent)
            }
        }
        if (yearView) {
            // Twelve months as a grid of three, each one tappable to open it.
            Column {
                (1..12).chunked(3).forEach { row ->
                    Row(modifier = Modifier.fillMaxWidth()) {
                        row.forEach { index ->
                            val shown = YearMonth.of(year, index)
                            val isThisMonth = shown == YearMonth.from(today)
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .clickable {
                                        month = shown
                                        yearView = false
                                    },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = shown.month.getDisplayName(
                                        java.time.format.TextStyle.SHORT,
                                        Locale.getDefault(),
                                    ),
                                    color = if (isThisMonth) accent else Color.White.copy(alpha = 0.8f),
                                )
                            }
                        }
                    }
                }
            }
            return@Column
        }
        // A week of seven cells, drawn as rows so the month grid needs no layout library.
        val firstOfMonth = month.atDay(1)
        val leading = (firstOfMonth.dayOfWeek.value + 6) % 7
        val days = month.lengthOfMonth()
        var day = 1
        Column {
            while (day <= days) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    for (column in 0 until 7) {
                        val cell = if (day == 1 && column < leading) 0 else day
                        if (cell in 1..days) {
                            day = cell + 1
                            val date = month.atDay(cell)
                            val hasEntry = calendar.on(date.toEpochDay()).isNotEmpty()
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(40.dp)
                                    .clickable { selected = date },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    text = if (hasEntry) "${cell}·" else "$cell",
                                    color = when {
                                        date == selected -> accent
                                        date == today -> Color.White
                                        else -> Color.White.copy(alpha = 0.7f)
                                    },
                                )
                            }
                        } else {
                            Box(modifier = Modifier.weight(1f).height(40.dp))
                        }
                    }
                }
            }
        }
        Text(
            text = selected.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.getDefault())),
            color = Color.White,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(top = 12.dp),
        )
        calendar.on(selected.toEpochDay()).forEach { entry ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                // On a locked phone the entry can be the one line someone does not want read over
                // their shoulder, so the page can show the time and nothing else. An entry with no
                // time in it has nothing to show in that mode, and says so rather than inventing one.
                Text(
                    text = if (timeOnly) timeOf(entry.text) else entry.text,
                    color = Color.White,
                    modifier = Modifier.weight(1f),
                )
                TextButton(onClick = { calendar.remove(entry.id) }) {
                    Text("Delete", color = accent)
                }
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = draft,
                onValueChange = { draft = it },
                label = { Text("Add to this day") },
                singleLine = true,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = {
                    calendar.add(selected.toEpochDay(), draft)
                    draft = ""
                },
                enabled = draft.isNotBlank(),
            ) {
                Text("Add", color = accent)
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/* ------------------------------------------------------------------------------------------- *
 * Status
 * ------------------------------------------------------------------------------------------- */

@Composable
private fun StatusPage(accent: Color) {
    val context = LocalContext.current
    val readings = remember(context) { LockStatus(context) }
    val snapshot by produceState<List<Pair<String, String>>>(initialValue = readings.read()) {
        while (true) {
            value = readings.read()
            delay(5_000L)
        }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        snapshot.forEach { (label, value) ->
            Row {
                Text(label, color = Color.White.copy(alpha = 0.65f), modifier = Modifier.weight(1f))
                Text(value, color = Color.White)
            }
        }
        Text(
            text = "These readings come from this phone. Nothing here is stored or sent.",
            style = MaterialTheme.typography.labelSmall,
            color = accent.copy(alpha = 0.8f),
            modifier = Modifier.padding(top = 12.dp),
        )
        Spacer(modifier = Modifier.height(24.dp))
    }
}

/**
 * The time an entry starts with, for the lock screen's time-only mode, or a dash when the entry
 * carries no time. It reads the text the person wrote; it does not guess one.
 */
private fun timeOf(text: String): String {
    val match = Regex("^\\s*(\\d{1,2}[:.]\\d{2}\\s*(?:[AaPp][Mm])?)").find(text)
    return match?.groupValues?.getOrNull(1)?.trim() ?: "—"
}

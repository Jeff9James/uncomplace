package app.uncomplace.ui.drawer

import android.graphics.Rect as AndroidRect
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.produceState
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import android.appwidget.AppWidgetHost
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.PlacedWidget
import app.uncomplace.data.WidgetSlot
import app.uncomplace.data.WallpaperBackdrop
import app.uncomplace.ui.SettingsMarkBandHeight
import app.uncomplace.ui.systemBarsInsets
import app.uncomplace.ui.widgets.WidgetSlotView
import app.uncomplace.ui.systemGestureInsets
import android.graphics.Bitmap
import java.text.Collator
import kotlinx.coroutines.launch

/**
 * The scrim between the wallpaper and the drawer's content.
 *
 * Sized so that `onSurface` labels keep at least 4.5:1 against a pure white wallpaper and a pure
 * black one; `DrawerContrastTest` checks both rather than trusting the eye. Nothing dimmer than
 * `onSurface` is drawn directly over the wallpaper.
 */
val DrawerScrim = Color.Black.copy(alpha = 0.58f)

/**
 * The wash behind a sticky letter while it is pinned. Lighter than the scrim on purpose: a header
 * is a label, not a surface, and a slab of the full scrim cuts the drawer into slices.
 */
private val HeaderWash = Color.Black.copy(alpha = 0.30f)

private sealed interface DrawerEntry {
    data class Header(val letter: String) : DrawerEntry
    data class App(val app: InstalledApp) : DrawerEntry
}

/**
 * The app drawer: the whole app list, alphabetical, with a search field at the top and an
 * alphabet index on the right edge for getting across it quickly.
 *
 * It is the only surface when the "drawer is the home screen" setting is on, and an overlay
 * over the home screen when it is off; either way the status bar and the settings mark stay
 * on top of it, so this composable only pads itself out of the status bar.
 */
@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun DrawerScreen(
    apps: List<InstalledApp>,
    iconSizeDp: Int,
    labelLines: Int,
    onLaunch: (InstalledApp, AndroidRect) -> Unit,
    onLongPressApp: (InstalledApp) -> Unit = {},
    modifier: Modifier = Modifier,
    bottomInset: Dp = 0.dp,
    blurWallpaper: Boolean = true,
    slots: List<WidgetSlot> = emptyList(),
    widgetHost: AppWidgetHost? = null,
    onLongPressEmptySpace: () -> Unit = {},
    onRemoveWidget: (PlacedWidget) -> Unit = {},
    onMoveSlot: (WidgetSlot) -> Unit = {},
    onAddToStack: (WidgetSlot) -> Unit = {},
    onEditStack: (WidgetSlot) -> Unit = {},
    onActiveChange: (WidgetSlot, Int) -> Unit = { _, _ -> },
) {
    var query by rememberSaveable { mutableStateOf("") }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val bars = systemBarsInsets()
    val gestures = systemGestureInsets()
    val layoutDirection = LocalLayoutDirection.current
    val navBarBottom = bars.asPaddingValues().calculateBottomPadding()
    val gestureEnd = gestures.asPaddingValues().calculateRightPadding(layoutDirection)

    // The wallpaper behind the drawer: captured and blurred once, then drawn as a bitmap. The
    // capture happens off the main thread, so opening the drawer never waits on it.
    val context = LocalContext.current
    val density = LocalDensity.current
    val configuration = LocalConfiguration.current
    val backdropWidthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }
    val backdrop by produceState<Bitmap?>(initialValue = null, blurWallpaper, backdropWidthPx) {
        value = WallpaperBackdrop.get(context, backdropWidthPx, blurWallpaper)
    }

    val entries = remember(apps, query) { buildEntries(apps, query) }
    val letters = remember(entries) {
        entries.mapNotNull { entry -> (entry as? DrawerEntry.Header)?.letter }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface),
    ) {
        backdrop?.let { image ->
            Image(
                bitmap = image.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        // The scrim that makes labels readable over any wallpaper. See DrawerScrim and the
        // contrast test that pins it.
        Box(modifier = Modifier.fillMaxSize().background(DrawerScrim))

        Column(
            modifier = Modifier
                .fillMaxSize()
                .windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)),
        ) {
            // The band the settings mark sits in, so the field never runs under the mark. It is
            // also the drawer's empty space: a long press here brings hidden widgets back.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(SettingsMarkBandHeight)
                    .pointerInput(onLongPressEmptySpace) {
                        detectTapGestures(onLongPress = { onLongPressEmptySpace() })
                    },
            )
            TextField(
                value = query,
                onValueChange = { query = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 4.dp),
                placeholder = { Text(stringResource(R.string.drawer_search)) },
                leadingIcon = {
                    Icon(
                        painter = painterResource(R.drawable.ic_search),
                        contentDescription = null,
                    )
                },
                singleLine = true,
                shape = CircleShape,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                ),
            )

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                // No horizontal content padding: the sticky letter headers run edge to edge, so
                // the inset lives on the rows and on the header's own text instead.
                contentPadding = PaddingValues(
                    bottom = 28.dp + navBarBottom + bottomInset,
                ),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (slots.isNotEmpty() && widgetHost != null) {
                    items(slots, key = { "slot-${it.id}" }) { slot ->
                        WidgetSlotView(
                            slot = slot,
                            host = widgetHost,
                            onRemove = onRemoveWidget,
                            onMoveSurface = onMoveSlot,
                            onAddToStack = onAddToStack,
                            onEditStack = onEditStack,
                            onActiveChange = { index -> onActiveChange(slot, index) },
                            modifier = Modifier.padding(horizontal = 12.dp),
                        )
                    }
                }
                entries.forEach { entry ->
                    when (entry) {
                        is DrawerEntry.Header -> stickyHeader(key = "h-${entry.letter}") {
                            // A thin full-width wash, not a slab: enough to hold the letter
                            // legible while the list scrolls under it, light enough that it does
                            // not slice the drawer into bands.
                            Text(
                                text = entry.letter,
                                style = MaterialTheme.typography.labelMedium,
                                // onSurface, not onSurfaceVariant: over a wallpaper the dimmer
                                // role drops under the contrast the scrim is sized for.
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(HeaderWash)
                                    .padding(
                                        start = 16.dp,
                                        end = 40.dp,
                                        top = 10.dp,
                                        bottom = 3.dp,
                                    ),
                            )
                        }

                        is DrawerEntry.App -> item(key = entry.app.componentName.flattenToString()) {
                            DrawerRow(
                                app = entry.app,
                                iconSizeDp = iconSizeDp,
                                labelLines = labelLines,
                                onLaunch = onLaunch,
                                onLongPress = onLongPressApp,
                            )
                        }
                    }
                }
            }
        }

        if (letters.isNotEmpty()) {
            AlphabetIndex(
                letters = letters,
                onLetter = { letter ->
                    val target = entries.indexOfFirst {
                        it is DrawerEntry.Header && it.letter == letter
                    }
                    if (target >= 0) scope.launch { listState.scrollToItem(target) }
                },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    // The right edge is the system back strip on gesture navigation; a drag
                    // target there would lose to the system.
                    .padding(end = 2.dp + gestureEnd),
            )
        }
    }
}

/** One app in the drawer: a row, which is what a list wants. */
@Composable
@OptIn(ExperimentalFoundationApi::class)
private fun DrawerRow(
    app: InstalledApp,
    iconSizeDp: Int,
    labelLines: Int,
    onLaunch: (InstalledApp, AndroidRect) -> Unit,
    onLongPress: (InstalledApp) -> Unit,
) {
    var bounds by remember { mutableStateOf(AndroidRect()) }
    val haptics = LocalHapticFeedback.current
    val interactionSource = remember { MutableInteractionSource() }
    ListItem(
        // Transparent, so the wallpaper the drawer sits on is visible behind the rows. The scrim
        // above the wallpaper is what keeps the labels readable, not an opaque row.
        colors = ListItemDefaults.colors(containerColor = Color.Transparent),
        modifier = Modifier
            .padding(start = 12.dp, end = 28.dp)
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(),
                onClick = { onLaunch(app, bounds) },
                onLongClickLabel = app.label,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongPress(app)
                },
            )
            .onGloballyPositioned { coordinates ->
            val position = coordinates.positionInWindow()
            val size = coordinates.size
            bounds = AndroidRect(
                position.x.toInt(),
                position.y.toInt(),
                (position.x + size.width).toInt(),
                (position.y + size.height).toInt(),
            )
        },
        leadingContent = {
            Image(
                bitmap = app.icon,
                contentDescription = null,
                modifier = Modifier.size(iconSizeDp.dp),
            )
        },
    ) {
        Text(
            text = app.label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = labelLines,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** The alphabet strip on the right edge: tap or drag to jump. */
@Composable
private fun AlphabetIndex(
    letters: List<String>,
    onLetter: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var stripHeight by remember { mutableStateOf(0) }
    Column(
        modifier = modifier
            .width(24.dp)
            .onGloballyPositioned { stripHeight = it.size.height }
            .pointerInput(letters) {
                detectVerticalDragGestures(
                    onDragStart = { offset -> pick(offset.y, letters, stripHeight, onLetter) },
                    onVerticalDrag = { change, _ ->
                        pick(change.position.y, letters, stripHeight, onLetter)
                    },
                )
            }
            .pointerInput(letters) {
                detectTapGestures { offset -> pick(offset.y, letters, stripHeight, onLetter) }
            },
        verticalArrangement = Arrangement.Center,
    ) {
        letters.forEach { letter ->
            Text(
                text = letter,
                style = MaterialTheme.typography.labelSmall,
                // onSurface, like every other label over the wallpaper: the strip is small text,
                // so it is the first thing to drop under 4.5:1 if it uses the dimmer role.
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.height(16.dp),
            )
        }
    }
}

private fun pick(
    y: Float,
    letters: List<String>,
    stripHeight: Int,
    onLetter: (String) -> Unit,
) {
    if (letters.isEmpty() || stripHeight <= 0) return
    val rowHeight = stripHeight.toFloat() / letters.size
    val index = (y / rowHeight).toInt().coerceIn(0, letters.size - 1)
    onLetter(letters[index])
}

private fun buildEntries(apps: List<InstalledApp>, query: String): List<DrawerEntry> {
    val collator = Collator.getInstance()
    // The repository already sorts, but the drawer is the one place where alphabetical order
    // is the feature, so it does not depend on a caller getting that right.
    val matching = (if (query.isBlank()) apps else apps.filter { it.label.contains(query, true) })
        .sortedWith { first, second -> collator.compare(first.label, second.label) }
    val entries = ArrayList<DrawerEntry>(matching.size + 27)
    var currentLetter: String? = null
    matching.forEach { app ->
        val letter = app.label.firstOrNull()
            ?.uppercaseChar()
            ?.takeIf { it.isLetter() }
            ?.toString()
            ?: "#"
        if (letter != currentLetter) {
            currentLetter = letter
            entries.add(DrawerEntry.Header(letter))
        }
        entries.add(DrawerEntry.App(app))
    }
    return entries
}

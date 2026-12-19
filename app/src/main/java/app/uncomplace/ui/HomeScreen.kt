package app.uncomplace.ui

import android.content.Context
import android.graphics.Rect as AndroidRect
import android.text.format.DateFormat
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.annotation.StringRes
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.uncomplace.BuildInfo
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.WidgetSlot
import app.uncomplace.data.WidgetStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.components.AppActionsSheet
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.components.SettingsRing
import app.uncomplace.ui.drawer.DrawerScreen
import app.uncomplace.ui.settings.SettingsScreen
import app.uncomplace.ui.components.AppWidgetsSheet
import app.uncomplace.ui.components.WidgetAppsSheet
import app.uncomplace.ui.widgets.StackEditorDialog
import app.uncomplace.ui.widgets.WidgetOffer
import app.uncomplace.ui.widgets.appIcon
import app.uncomplace.ui.widgets.placeWidget
import app.uncomplace.ui.widgets.widgetOffers
import app.uncomplace.ui.widgets.widgetOffersByApp
import app.uncomplace.ui.widgets.WidgetPickerSheet
import app.uncomplace.ui.widgets.WidgetSlotView
import app.uncomplace.ui.widgets.rememberWidgetHost
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.Motion
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * The home screen, and the two surfaces it can be: the wallpaper page with the app grid, or,
 * when the theme says so, the drawer itself. The status bar mark and the settings page sit
 * above both.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    settings: SettingsStore,
    widgets: WidgetStore,
    frameStats: FrameStats,
    onLaunch: (InstalledApp, AndroidRect) -> Unit,
    onSetAsDefault: () -> Unit,
    onOpenAppInfo: (InstalledApp) -> Unit,
    onUninstall: (InstalledApp) -> Unit,
    onBindWidget: (Int, AppWidgetProviderInfo) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var actionsTarget by remember { mutableStateOf<InstalledApp?>(null) }
    var showSettings by remember { mutableStateOf(false) }
    var showDrawer by remember { mutableStateOf(false) }

    // Widgets: hosted here, added through the picker, and hidden per surface rather than
    // deleted, so a long press on the surface they are hidden on brings the same ones back.
    val widgetHost = rememberWidgetHost()
    var showWidgetPicker by remember { mutableStateOf(false) }
    var pickerTargetSlot by remember { mutableStateOf<String?>(null) }
    var editingSlot by remember { mutableStateOf<WidgetSlot?>(null) }
    var homePeek by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<Set<String>>(emptySet()) }
    var widgetAppPackage by remember { mutableStateOf<String?>(null) }
    var widgetAppLabel by remember { mutableStateOf("") }
    var widgetAppIcon by remember { mutableStateOf<ImageBitmap?>(null) }
    var widgetOffers by remember { mutableStateOf<List<WidgetOffer>>(emptyList()) }
    var showWidgetApps by remember { mutableStateOf(false) }
    var drawerPeek by remember { mutableStateOf(false) }
    val homeSlots = if (settings.widgetsOnHome || homePeek) widgets.onHome() else emptyList()
    val drawerSlots = if (settings.widgetsOnDrawer || drawerPeek) widgets.onDrawer() else emptyList()

    val bars = systemBarsInsets()
    val gestures = systemGestureInsets()
    val layoutDirection = LocalLayoutDirection.current
    val barsPadding = bars.asPaddingValues()
    val navBarBottom = barsPadding.calculateBottomPadding()
    val gestureEnd = gestures.asPaddingValues().calculateRightPadding(layoutDirection)
    val topInset = barsPadding.calculateTopPadding()

    // A status bar inset of zero on a device that has a status bar is a bug, not a state. Say so
    // instead of drawing under the clock and letting it look like a design choice.
    LaunchedEffect(topInset) {
        if (topInset == 0.dp) {
            Log.w(
                "uncomplace",
                "systemBars top inset is 0dp: the window is not reporting its status bar inset, " +
                    "so content will draw under it. Check edge-to-edge and the decor insets.",
            )
        }
    }

    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val autoColumns = when {
        windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_EXPANDED_DP) -> 6
        windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_MEDIUM_DP) -> 5
        windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_COMPACT_DP) -> 4
        else -> 3
    }
    val columns = if (settings.gridColumns == SettingsStore.COLUMNS_AUTO) autoColumns else settings.gridColumns

    // Pinned apps first, in the order they were already in; sortedBy is stable, so nothing else
    // moves when one is pinned.
    val orderedApps = remember(state.apps, settings.pinnedApps) {
        val pinned = settings.pinnedApps
        if (pinned.isEmpty()) {
            state.apps
        } else {
            state.apps.sortedBy { app -> if (app.componentName.packageName in pinned) 0 else 1 }
        }
    }

    val now by rememberNow()
    val timeText = remember(now) { formatTime(context, now) }
    val dateText = remember(now) { formatDate(now) }

    // One fade on first paint, not a stagger per tile: a hundred icons arriving one by one
    // reads as slow, not as considered.
    val contentAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reducedMotion) contentAlpha.snapTo(1f) else contentAlpha.animateTo(1f, Motion.enterSpec())
    }

    Box(modifier = Modifier.fillMaxSize()) {
        // With the drawer as the home screen there is no wallpaper page behind anything.
        if (!settings.drawerIsHome) {
            WallpaperScrim()
        }

        if (settings.drawerIsHome) {
            DrawerScreen(
                apps = state.apps,
                iconSizeDp = settings.iconSizeDp,
                labelLines = settings.labelLines,
                onLaunch = onLaunch,
                bottomInset = navBarBottom,
                blurWallpaper = settings.wallpaperBlur,
                slots = drawerSlots,
                widgetHost = widgetHost,
                onLongPressEmptySpace = {
                    if (settings.widgetsOnDrawer) {
                        pickerTargetSlot = null
                        showWidgetPicker = true
                    } else {
                        drawerPeek = true
                    }
                },
                onRemoveWidget = { widget ->
                    widgets.remove(widget.appWidgetId)
                    widgetHost.deleteAppWidgetId(widget.appWidgetId)
                },
                onMoveSlot = { slot -> widgets.moveToSurface(slot.id, !slot.onDrawer) },
                onAddToStack = { slot ->
                    pickerTargetSlot = slot.id
                    showWidgetPicker = true
                },
                onEditStack = { slot -> editingSlot = slot },
                onActiveChange = { slot, index -> widgets.setActive(slot.id, index) },
            )
        } else {
            Scaffold(
                modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
                containerColor = Color.Transparent,
                // Every inset is applied by hand below, so the bar and the body cannot
                // disagree about who owns the status bar band.
                contentWindowInsets = WindowInsets(0, 0, 0, 0),
                topBar = {
                    LargeFlexibleTopAppBar(
                        title = { Text(timeText) },
                        subtitle = { Text(dateText) },
                        windowInsets = bars.only(
                            WindowInsetsSides.Top + WindowInsetsSides.Horizontal,
                        ),
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Color.Transparent,
                            scrolledContainerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
                        ),
                        scrollBehavior = scrollBehavior,
                    )
                },
            ) { innerPadding ->
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer { alpha = contentAlpha.value }
                        // Empty space: a long press brings hidden widgets back, or offers the
                        // picker when they are already showing.
                        .pointerInput(settings.widgetsOnHome) {
                            detectTapGestures(
                                onTap = { homePeek = false },
                                onLongPress = {
                                    if (settings.widgetsOnHome) {
                                        pickerTargetSlot = null
                                        showWidgetPicker = true
                                    } else {
                                        homePeek = true
                                    }
                                },
                            )
                        },
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = innerPadding.calculateTopPadding() + 4.dp,
                        bottom = innerPadding.calculateBottomPadding() + navBarBottom + 76.dp,
                    ),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    if (!state.isDefaultLauncher) {
                        item(key = "home-role", span = { GridItemSpan(maxLineSpan) }) {
                            SetAsHomeCard(onSetAsDefault = onSetAsDefault)
                        }
                    }
                    if (homeSlots.isNotEmpty()) {
                        item(key = "widgets", span = { GridItemSpan(maxLineSpan) }) {
                            Column(modifier = Modifier.fillMaxWidth()) {
                                homeSlots.forEach { slot ->
                                    WidgetSlotView(
                                        slot = slot,
                                        host = widgetHost,
                                        onRemove = { widget ->
                                            widgets.remove(widget.appWidgetId)
                                            widgetHost.deleteAppWidgetId(widget.appWidgetId)
                                        },
                                        onMoveSurface = { moved ->
                                            widgets.moveToSurface(moved.id, !moved.onDrawer)
                                        },
                                        onAddToStack = { target ->
                                            pickerTargetSlot = target.id
                                            showWidgetPicker = true
                                        },
                                        onEditStack = { edited -> editingSlot = edited },
                                        onActiveChange = { index ->
                                            widgets.setActive(slot.id, index)
                                        },
                                    )
                                }
                            }
                        }
                    }
                    if (state.isLoading) {
                        item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
                            LoadingRow()
                        }
                    } else if (state.apps.isEmpty()) {
                        item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                            EmptyRow()
                        }
                    }
                    items(orderedApps, key = { it.componentName.flattenToString() }) { app ->
                        AppTile(
                            app = app,
                            selected = app.componentName.packageName in selection,
                            onClick = { bounds ->
                                if (selection.isEmpty()) {
                                    onLaunch(app, bounds)
                                } else {
                                    selection = selection.toggle(app.componentName.packageName)
                                }
                            },
                            onLongClick = { actionsTarget = app },
                            iconSizeDp = settings.iconSizeDp,
                            labelLines = settings.labelLines,
                            modifier = Modifier.animateItem(),
                        )
                    }
                }
            }

            HomeBar(
                labelRes = R.string.all_apps,
                onClick = { showDrawer = true },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 28.dp + navBarBottom),
            )
        }

        // The mark that names the app is the door into its settings. It sits in the launcher's
        // own top band, under the status bar inset rather than inside the system's status bar,
        // because the system owns that band and eats touches there. It is a sibling of the
        // surface below rather than an action inside it, so the clock never reflows, and it
        // keeps clear of the right edge: on gesture navigation that edge is the back strip.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                .height(SettingsMarkBandHeight)
                .zIndex(1f),
        ) {
            SettingsRing(
                contentDescriptionText = stringResource(R.string.settings_content_description),
                onClick = { showSettings = true },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = MARK_END_DP.dp + gestureEnd),
            )
        }

        if (!settings.drawerIsHome) {
            BackHandler(enabled = showDrawer) { showDrawer = false }

            AnimatedVisibility(
                visible = showDrawer,
                enter = slideInVertically(
                    animationSpec = tween(Motion.MEDIUM_MS, easing = Motion.EaseSheet),
                ) { height -> height } + fadeIn(tween(Motion.SMALL_MS)),
                exit = slideOutVertically(
                    animationSpec = tween(Motion.MEDIUM_MS, easing = Motion.EaseSheet),
                ) { height -> height } + fadeOut(tween(Motion.SMALL_MS)),
            ) {
                // The bar rides up with the drawer, so there is always a visible way back out
                // and the last row of apps never sits underneath it.
                Box(modifier = Modifier.fillMaxSize()) {
                    DrawerScreen(
                        apps = state.apps,
                        iconSizeDp = settings.iconSizeDp,
                        labelLines = settings.labelLines,
                        onLaunch = { app, bounds ->
                            showDrawer = false
                            onLaunch(app, bounds)
                        },
                        bottomInset = 72.dp,
                        blurWallpaper = settings.wallpaperBlur,
                        slots = drawerSlots,
                        widgetHost = widgetHost,
                        onLongPressEmptySpace = {
                            if (settings.widgetsOnDrawer) {
                                pickerTargetSlot = null
                                showWidgetPicker = true
                            } else {
                                drawerPeek = true
                            }
                        },
                        onRemoveWidget = { widget ->
                            widgets.remove(widget.appWidgetId)
                            widgetHost.deleteAppWidgetId(widget.appWidgetId)
                        },
                        onMoveSlot = { slot -> widgets.moveToSurface(slot.id, !slot.onDrawer) },
                        onAddToStack = { slot ->
                            pickerTargetSlot = slot.id
                            showWidgetPicker = true
                        },
                        onEditStack = { slot -> editingSlot = slot },
                        onActiveChange = { slot, index -> widgets.setActive(slot.id, index) },
                    )
                    HomeBar(
                        labelRes = R.string.home,
                        onClick = { showDrawer = false },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 28.dp + navBarBottom),
                    )
                }
            }
        }

        BackHandler(enabled = showSettings) { showSettings = false }

        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(
                animationSpec = tween(Motion.MEDIUM_MS, easing = Motion.EaseSheet),
            ) { fullWidth -> fullWidth } + fadeIn(tween(Motion.SMALL_MS)),
            exit = slideOutHorizontally(
                animationSpec = tween(Motion.MEDIUM_MS, easing = Motion.EaseSheet),
            ) { fullWidth -> fullWidth } + fadeOut(tween(Motion.SMALL_MS)),
        ) {
            Surface(color = MaterialTheme.colorScheme.surface) {
                SettingsScreen(
                    settings = settings,
                    frameStats = frameStats,
                    onBack = { showSettings = false },
                    onAddWidget = {
                        showSettings = false
                        showWidgetApps = true
                    },
                )
            }
        }
    }

    if (showWidgetPicker) {
        WidgetPickerSheet(
            host = widgetHost,
            onBound = { placed ->
                val target = pickerTargetSlot
                if (target != null) {
                    widgets.addToStack(target, placed)
                } else {
                    widgets.add(placed, onDrawer = settings.drawerIsHome)
                }
            },
            onNeedsSystemBind = { appWidgetId, provider -> onBindWidget(appWidgetId, provider) },
            onDismiss = {
                showWidgetPicker = false
                pickerTargetSlot = null
            },
        )
    }

    editingSlot?.let { slot ->
        StackEditorDialog(
            slot = slot,
            onMove = { from, to -> widgets.reorder(slot.id, from, to) },
            onPullOut = { widget ->
                widgets.pullOut(widget.appWidgetId)
                editingSlot = null
            },
            onDismiss = { editingSlot = null },
        )
    }

    actionsTarget?.let { app ->
        val packageName = app.componentName.packageName
        val hasWidgets = remember(app) {
            runCatching { widgetOffers(context, packageName).isNotEmpty() }.getOrDefault(false)
        }
        AppActionsSheet(
            app = app,
            hasWidgets = hasWidgets,
            isPinned = packageName in settings.pinnedApps,
            onDismiss = { actionsTarget = null },
            onSelect = {
                selection = setOf(packageName)
                actionsTarget = null
            },
            onAddToHome = {
                settings.togglePinned(packageName)
                actionsTarget = null
            },
            onOpenAppInfo = {
                actionsTarget = null
                onOpenAppInfo(app)
            },
            onUninstall = {
                actionsTarget = null
                onUninstall(app)
            },
            onWidgets = {
                actionsTarget = null
                widgetAppPackage = packageName
                widgetAppLabel = app.label
                widgetAppIcon = app.icon
                widgetOffers = widgetOffers(context, packageName)
            },
        )
    }

    widgetAppPackage?.let { packageName ->
        AppWidgetsSheet(
            appLabel = widgetAppLabel,
            appIcon = widgetAppIcon,
            offers = widgetOffers,
            onPick = { offer ->
                placeWidget(
                    context = context,
                    host = widgetHost,
                    offer = offer,
                    onBound = { placed -> widgets.add(placed, onDrawer = settings.drawerIsHome) },
                    onNeedsSystemBind = onBindWidget,
                )
                widgetAppPackage = null
            },
            onDismiss = { widgetAppPackage = null },
        )
    }

    if (showWidgetApps) {
        val apps = remember { widgetOffersByApp(context) }
        WidgetAppsSheet(
            apps = apps,
            onPickApp = { packageName ->
                val offers = apps.firstOrNull { it.first == packageName }?.second.orEmpty()
                widgetAppPackage = packageName
                widgetAppLabel = offers.firstOrNull()?.appLabel ?: packageName
                widgetAppIcon = appIcon(context, packageName)
                widgetOffers = offers
                showWidgetApps = false
            },
            onDismiss = { showWidgetApps = false },
        )
    }

    if (selection.isNotEmpty()) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            SelectionBar(
                count = selection.size,
                onUninstall = {
                    state.apps
                        .filter { it.componentName.packageName in selection }
                        .forEach(onUninstall)
                    selection = emptySet()
                },
                onCancel = { selection = emptySet() },
                modifier = Modifier.padding(bottom = 88.dp + navBarBottom),
            )
        }
    }
}

/** What a selection shows: how many, and the two things that can be done with them. */
@Composable
private fun SelectionBar(
    count: Int,
    onUninstall: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        contentColor = MaterialTheme.colorScheme.onSurface,
        tonalElevation = 3.dp,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(start = 20.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
        ) {
            Text(
                text = stringResource(R.string.selection_count, count),
                style = MaterialTheme.typography.labelLarge,
            )
            TextButton(onClick = onUninstall) {
                Text(stringResource(R.string.selection_uninstall))
            }
            TextButton(onClick = onCancel) {
                Text(stringResource(R.string.selection_cancel))
            }
        }
    }
}

/**
 * The pill at the bottom of the screen that moves between the home screen and the drawer.
 *
 * Long press shows the build. The settings mark is the usual way to find that out, and when the
 * mark has been broken the version was the one thing nobody could report, so the pill answers it
 * without opening anything.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HomeBar(
    @StringRes labelRes: Int,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val interactionSource = remember { MutableInteractionSource() }
    Surface(
        modifier = modifier.combinedClickable(
            interactionSource = interactionSource,
            indication = ripple(),
            onClick = onClick,
            onLongClick = {
                Toast.makeText(
                    context,
                    "uncomplace ${BuildInfo.VERSION_LABEL}",
                    Toast.LENGTH_SHORT,
                ).show()
            },
        ),
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.92f),
        contentColor = MaterialTheme.colorScheme.onSurface,
    ) {
        Text(
            text = stringResource(labelRes),
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.padding(horizontal = 22.dp, vertical = 10.dp),
        )
    }
}

/**
 * A dark gradient over the wallpaper. It is what makes white labels legible on a bright
 * photo without drawing a card behind every icon.
 */
@Composable
private fun WallpaperScrim() {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to Color.Black.copy(alpha = 0.46f),
                    0.32f to Color.Black.copy(alpha = 0.14f),
                    1f to Color.Black.copy(alpha = 0.34f),
                ),
            ),
    )
}

@Composable
private fun SetAsHomeCard(onSetAsDefault: () -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = 0.94f),
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                text = stringResource(R.string.set_home_title),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.set_home_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            Button(onClick = onSetAsDefault) {
                Text(stringResource(R.string.set_home_action))
            }
        }
    }
}

@Composable
private fun LoadingRow() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
        horizontalArrangement = Arrangement.Center,
    ) {
        CircularProgressIndicator(strokeWidth = 3.dp)
    }
}

@Composable
private fun EmptyRow() {
    Text(
        text = stringResource(R.string.apps_empty),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
    )
}

/** Ticks the clock over only when the displayed minute actually changes. */
@Composable
private fun rememberNow(): State<LocalDateTime> =
    produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            val current = LocalDateTime.now()
            value = current
            val millisIntoMinute = current.second * 1_000L + current.nano / 1_000_000L
            delay((60_000L - millisIntoMinute).coerceAtLeast(500L))
        }
    }

private fun formatTime(context: Context, time: LocalDateTime): String {
    val pattern = if (DateFormat.is24HourFormat(context)) "HH:mm" else "h:mm"
    return time.format(DateTimeFormatter.ofPattern(pattern))
}

private fun formatDate(date: LocalDateTime): String =
    date.format(DateTimeFormatter.ofPattern("EEEE d MMMM"))

private const val WIDTH_COMPACT_DP = 360
private const val WIDTH_MEDIUM_DP = 600
private const val WIDTH_EXPANDED_DP = 840

/** Space between the settings mark and the screen edge, before the gesture strip is added. */
private const val MARK_END_DP = 12

/** Selection is a set of package names, because that is what the actions take. */
private fun Set<String>.toggle(packageName: String): Set<String> =
    if (contains(packageName)) this - packageName else this + packageName

package app.uncomplace.ui

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import android.graphics.Rect as AndroidRect
import android.text.format.DateFormat
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.SettingsStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.components.AppActionsSheet
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.components.SettingsRing
import app.uncomplace.ui.settings.SettingsScreen
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.Motion
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay

/**
 * The home screen. Wallpaper underneath, the clock in a large flexible app bar, and every
 * launchable app on the device in a grid that reflows by window size class.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    settings: SettingsStore,
    frameStats: FrameStats,
    onLaunch: (InstalledApp, AndroidRect) -> Unit,
    onSetAsDefault: () -> Unit,
    onOpenAppInfo: (InstalledApp) -> Unit,
    onUninstall: (InstalledApp) -> Unit,
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var actionsTarget by remember { mutableStateOf<InstalledApp?>(null) }
    var showSettings by remember { mutableStateOf(false) }

    val windowSizeClass = currentWindowAdaptiveInfoV2().windowSizeClass
    val autoColumns = when {
        windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_EXPANDED_DP) -> 6
        windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_MEDIUM_DP) -> 5
        windowSizeClass.isWidthAtLeastBreakpoint(WIDTH_COMPACT_DP) -> 4
        else -> 3
    }
    val columns = if (settings.gridColumns == SettingsStore.COLUMNS_AUTO) autoColumns else settings.gridColumns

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
        WallpaperScrim()
        // The mark that names the app is the door into its settings. It sits in the status bar
        // band, 16dp from the right edge, centred on the time's cap height, and it is a sibling
        // of the app bar rather than an action inside it, so the clock and date never reflow.
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .windowInsetsTopHeight(WindowInsets.statusBars)
                // Above the app bar: the bar paints a surface once it collapses, and the mark
                // has to stay on top of it.
                .zIndex(1f),
        ) {
            SettingsRing(
                contentDescriptionText = stringResource(R.string.settings_content_description),
                onClick = { showSettings = true },
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .padding(end = 16.dp),
            )
        }
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = Color.Transparent,
            topBar = {
                LargeFlexibleTopAppBar(
                    title = { Text(timeText) },
                    subtitle = { Text(dateText) },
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
                    .graphicsLayer { alpha = contentAlpha.value },
                contentPadding = PaddingValues(
                    start = 12.dp,
                    end = 12.dp,
                    top = innerPadding.calculateTopPadding() + 4.dp,
                    bottom = innerPadding.calculateBottomPadding() + 28.dp,
                ),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                if (!state.isDefaultLauncher) {
                    item(key = "home-role", span = { GridItemSpan(maxLineSpan) }) {
                        SetAsHomeCard(onSetAsDefault = onSetAsDefault)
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
                items(state.apps, key = { it.componentName.flattenToString() }) { app ->
                    AppTile(
                        app = app,
                        onClick = { bounds -> onLaunch(app, bounds) },
                        onLongClick = { actionsTarget = app },
                        iconSizeDp = settings.iconSizeDp,
                        labelLines = settings.labelLines,
                        modifier = Modifier.animateItem(),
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
                )
            }
        }

    }

    actionsTarget?.let { app ->
        AppActionsSheet(
            app = app,
            onDismiss = { actionsTarget = null },
            onOpenAppInfo = {
                actionsTarget = null
                onOpenAppInfo(app)
            },
            onUninstall = {
                actionsTarget = null
                onUninstall(app)
            },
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

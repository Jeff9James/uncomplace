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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetProviderInfo
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LargeFlexibleTopAppBar
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.adaptive.ExperimentalMaterial3AdaptiveApi
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfoV2
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import android.util.Log
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.material3.ripple
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.annotation.StringRes
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.uncomplace.BuildInfo
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedStore
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.WidgetSlot
import app.uncomplace.data.WidgetStore
import app.uncomplace.json.Capability
import app.uncomplace.json.JsonDocs
import app.uncomplace.json.JsonKind
import app.uncomplace.json.JsonModel
import app.uncomplace.json.JsonRunner
import app.uncomplace.json.JsonStore
import app.uncomplace.json.JsonTileRow
import app.uncomplace.json.JsonWidgetView
import app.uncomplace.json.JsonAppScreen
import app.uncomplace.json.ModOverlay
import app.uncomplace.json.rememberJsonFacts
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.components.ArtworkBackdrop
import app.uncomplace.ui.components.LocalLiquidBackdrop
import app.uncomplace.ui.components.liquidSource
import app.uncomplace.ui.components.rememberLiquidBackdrop
import app.uncomplace.ui.components.AppActionsSheet
import app.uncomplace.ui.components.AppGlyph
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.components.AppCard
import app.uncomplace.ui.home.GlassControlCenter
import app.uncomplace.ui.home.GlassHomeTiles
import app.uncomplace.ui.components.GlassSearchField
import app.uncomplace.ui.components.ThemeClock
import app.uncomplace.ui.components.TextureLayer
import app.uncomplace.ui.components.LATTICE_ALPHA
import app.uncomplace.ui.components.LATTICE_SPACING
import app.uncomplace.ui.panel.PanelFooter
import app.uncomplace.ui.panel.XpFolderWindow
import app.uncomplace.ui.panel.XpTaskbar
import app.uncomplace.ui.panel.PanelHeader
import app.uncomplace.ui.panel.PanelHeaderBlock
import app.uncomplace.ui.panel.PanelBand
import app.uncomplace.ui.panel.PanelBlock
import app.uncomplace.ui.panel.PanelCodeBlock
import app.uncomplace.ui.panel.SteppedChart
import app.uncomplace.ui.panel.DitheredBars
import app.uncomplace.ui.panel.DitherObject
import app.uncomplace.ui.panel.PanelMeters
import app.uncomplace.ui.panel.PanelDotPlot
import app.uncomplace.ui.panel.PanelGlyphRow
import app.uncomplace.ui.panel.PanelSpectrum
import app.uncomplace.ui.panel.PanelTable
import app.uncomplace.ui.panel.percent
import app.uncomplace.ui.panel.PanelLabel
import app.uncomplace.ui.panel.PanelPlotBlock
import app.uncomplace.ui.panel.PanelReadoutBlock
import app.uncomplace.ui.panel.PanelStatusLine
import app.uncomplace.ui.panel.PanelReadings
import app.uncomplace.ui.panel.rememberPanelReadings
import app.uncomplace.ui.components.SettingsRing
import app.uncomplace.ui.settings.SettingsPage
import app.uncomplace.ui.settings.SettingsScreen
import app.uncomplace.ui.components.AppWidgetsSheet
import app.uncomplace.ui.onehanded.OneHandedLayer
import app.uncomplace.ui.widgets.StackEditorDialog
import app.uncomplace.ui.widgets.WidgetOffer
import app.uncomplace.ui.widgets.appIcon
import app.uncomplace.ui.widgets.placeWidget
import app.uncomplace.ui.widgets.widgetOffers
import app.uncomplace.ui.widgets.widgetOffersByApp
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import app.uncomplace.data.WallpaperBackdrop
import app.uncomplace.ui.widgets.WidgetPickerSheet
import app.uncomplace.ui.widgets.WidgetArea
import app.uncomplace.ui.widgets.WidgetSlotSheet
import app.uncomplace.ui.widgets.rememberWidgetHost
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clipToBounds
import app.uncomplace.data.ClockStyle
import app.uncomplace.data.GridStyle
import app.uncomplace.data.Themeset
import app.uncomplace.ui.theme.LocalMotionTokens
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.LocalResolvedPalette
import app.uncomplace.ui.theme.LocalThemeset
import app.uncomplace.ui.theme.LocalThemesetStore
import app.uncomplace.ui.theme.Motion
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import app.uncomplace.data.IconOverrides
import app.uncomplace.ui.components.IconPickerSheet
import app.uncomplace.ui.components.IconComposition
import app.uncomplace.ui.components.plateColorFor

/**
 * The home screen: widgets at the top, the app grid below, one scroll. It is the launcher's only
 * surface, so every installed app is reachable here. The status bar mark and the settings page sit
 * above it.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalMaterial3AdaptiveApi::class)
@Composable
fun HomeScreen(
    state: HomeUiState,
    settings: SettingsStore,
    widgets: WidgetStore,
    pie: OneHandedStore? = null,
    frameStats: FrameStats,
    onLaunch: (InstalledApp, AndroidRect) -> Unit,
    onSetAsDefault: () -> Unit,
    onOpenAppInfo: (InstalledApp) -> Unit,
    onUninstall: (InstalledApp) -> Unit,
    onBindWidget: (Int, AppWidgetProviderInfo) -> Unit = { _, _ -> },
    onRescan: () -> Unit = {},
    // The accessibility disclosure, opened again from the Flow page on request.
    onOpenAccessibilityDisclosure: () -> Unit = {},
    json: JsonStore? = null,
    /**
     * Readings for the panel's header, when a caller already has them: the proof renders and the
     * previews draw the instrument's readouts from fixed values, because a test harness has no
     * battery and no memory stats. Null on the phone, which is where they are read for real.
     */
    readingsOverride: PanelReadings? = null,
    /**
     * A settings page to open on the first frame, named by its enum constant.
     *
     * It exists so a frame of a page never depends on a walk finding a row: the smoke starts the
     * activity with this extra and lands on the page. It opens a page of this app's own settings
     * and does nothing else, so it is safe in a release build, which is the build the smoke runs.
     */
    startSettingsPage: String? = null,
    // The filter's page, named the same way: the Privacy display section lives on it.
    startFilterPage: String? = null,
    /**
     * A JSON app to open on the first frame, by its key. Same reason as [startSettingsPage]: a
     * frame of an app page must not depend on a walk finding the row that opens it.
     */
    startJsonApp: String? = null,
    /**
     * Drops the grid's own horizontal padding, for one frame.
     *
     * The material's band reaches 52 px in from the sheet's rim, and the blocks' left border sits
     * 75 px in, so on the real geometry no straight edge ever passes through the place the bend
     * acts. This moves the content, not the sheet: the product keeps the inset a dock should have,
     * and the frame that proves the bend is taken with the content flush.
     */
    flushContentPadding: Boolean = false,
    /** A document to put in the paste field, base64, for a caller that cannot type it. */
    startJsonDocument: String? = null,
) {
    val context = LocalContext.current
    val reducedMotion = LocalReducedMotion.current
    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    var actionsTarget by remember { mutableStateOf<InstalledApp?>(null) }

    // The app whose icon he is replacing, and the picker that does it. Its own sheet rather than a
    // row inside the actions list: the choice is three pictures of the same app, and a list of app
    // actions is the wrong place to make it.
    var iconTarget by remember { mutableStateOf<InstalledApp?>(null) }
    val pickIconImage = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        val target = iconTarget
        if (uri != null && target != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
            }
            // Decoded to at most 1024 on its long side before it is handed over: a phone photo is
            // twelve megapixels, and decoding that to draw a 72dp tile is the lag this feature
            // would otherwise be blamed for.
            val bitmap = decodeBoundedIcon(context, uri, 1024)
            if (bitmap != null) {
                IconOverrides.set(context, target.packageName, bitmap, "image")
            }
        }
        iconTarget = null
    }
    var showSettings by remember { mutableStateOf(startSettingsPage != null) }

    // And open it when the page arrives after the first frame. The initial value above only
    // covers a cold start: when the activity is already in a task, the intent is delivered to the
    // running instance, startSettingsPage changes, and a remembered value that was initialised
    // before it arrived would stay false for ever. That is why the page opened on a cold start and
    // not on a warm one, with the same command.
    LaunchedEffect(startSettingsPage) {
        if (startSettingsPage != null) showSettings = true
    }

    // Widgets: hosted here, added through the picker, and hidden per surface rather than
    // deleted, so a long press on the surface they are hidden on brings the same ones back.
    val widgetHost = rememberWidgetHost()
    var showWidgetPicker by remember { mutableStateOf(false) }
    var pickerGroups by remember { mutableStateOf(emptyList<Pair<String, List<WidgetOffer>>>()) }
    var pickerTargetSlot by remember { mutableStateOf<String?>(null) }
    var editingSlot by remember { mutableStateOf<WidgetSlot?>(null) }
    var menuSlot by remember { mutableStateOf<WidgetSlot?>(null) }
    var homePeek by remember { mutableStateOf(false) }
    var selection by remember { mutableStateOf<Set<String>>(emptySet()) }
    // The pinned readout table and footer are measured, not guessed: the grid's viewport ends
    // exactly where they begin, so no row and no label can be drawn underneath them.
    var bottomBandsPx by remember { mutableStateOf(0) }
    // The dock sheet's own height, measured apart from the bands it sits in: the grid has to end
    // above the readout table and the footer, which it may not scroll under, and at the same time
    // run behind the sheet, which it must. Two different numbers, so two measurements.
    // The dock's height used to be measured here and given back to the grid as padding. There is
    // no dock to measure.
    // The pinned bands at the foot of the home are measured, not guessed, and the grid's viewport
    // ends above them. On the first frame that measurement is not known yet, and a grid that draws
    // before it is known puts a row into space the bands own and then corrects it, which is a row
    // half drawn and then moved. So nothing is drawn until the bands have said how tall they are.
    var bandsMeasured by remember { mutableStateOf(false) }
    var widgetAppPackage by remember { mutableStateOf<String?>(null) }
    var widgetAppLabel by remember { mutableStateOf("") }
    var widgetAppIcon by remember { mutableStateOf<ImageBitmap?>(null) }
    var widgetOffers by remember { mutableStateOf<List<WidgetOffer>>(emptyList()) }
    // Widgets have one home. Peek only ever reveals what the setting hides; it never adds.
    val homeSlots = if (settings.widgetsOnHome || homePeek) widgets.slots else emptyList()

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
    val themeset = LocalThemeset.current
    // The home's structure is the home's, not the theme's. The clock, the status line, the frame,
    // the load and segment blocks, the apps readout, the grid with its labels and the footer are
    // drawn by every themeset; a theme supplies colour, texture and type. It used to be one field
    // in the theme JSON — `"layout": "panel"` — which meant a theme could delete the whole home
    // and leave a bare grid, and every set except instrument did exactly that.
    // The panel blocks are the Instrument look, which he set as the app's own; a glass theme is
    // their page, so it draws none of that furniture.
    val panel = !LocalThemeset.current.glass.draws()
    val liveReadings by if (readingsOverride == null) {
        rememberPanelReadings(state.apps.size)
    } else {
        remember { mutableStateOf(PanelReadings()) }
    }
    val readings = readingsOverride ?: liveReadings
    // What the enabled modifications change, read once per change to the library. A mod is an
    // overlay over this install, so nothing below is written anywhere: turning it off is all
    // there is to undoing it.
    // A caller that does not pass a library (a preview, a test) still gets a working home screen:
    // the store is this app's own storage, and an empty one changes nothing.
    val jsonStore = json ?: remember(context) { JsonStore(context) }
    val overlay = remember(jsonStore.items) { ModOverlay.of(jsonStore.of(JsonKind.MOD)) }
    val listFlow = themeset.grid.flow == GridStyle.FLOW_LIST
    val glassCards = themeset.glass.draws()
    val columns = if (glassCards) {
        // A glass theme is their home screen: a grid of icons, four across on a phone, and the
        // theme's own count is the design. It used to be pinned to two, which is what made the
        // page read as a list of wide cards instead of a home screen.
        themeset.grid.columns.coerceIn(3, 6)
    } else if (listFlow) {
        1
    } else {
        overlay.gridColumns
            ?: if (settings.gridColumns == SettingsStore.COLUMNS_AUTO) {
                if (themeset.grid.columns in 3..6) themeset.grid.columns else autoColumns
            } else {
                settings.gridColumns
            }
    }
    // The switch writes SettingsStore.wallpaperBlur and nothing used to read it, so the toggle
    // flipped a preference no code consumed. The user's switch is the first word on this, then a
    // JSON mod's override, then the theme's own default.
    val wallpaperBlur = settings.wallpaperBlur && (overlay.wallpaperBlur ?: true)
    val iconSizeDp = themeset.grid.iconSizeDp
    // A theme styles the label; it does not get to remove it. A grid with no labels is a wall of
    // icons nobody can name.
    val labelLines = themeset.grid.labelLines.coerceAtLeast(1)

    // Pinned apps first, in the order they were already in; sortedBy is stable, so nothing else
    // moves when one is pinned.
    val orderedApps = remember(state.apps, settings.pinnedApps, overlay) {
        val pinned = settings.pinnedApps
        val visible = state.apps
            .filterNot { it.packageName in overlay.hidden }
            .map { app -> overlay.renamed[app.packageName]?.let { app.copy(label = it) } ?: app }
        if (pinned.isEmpty()) visible else visible.sortedBy { app -> if (app.componentName.packageName in pinned) 0 else 1 }
    }

    // A glass theme puts their search field at the top of the page and its cards below it, so the
    // grid is a list of apps that can be narrowed rather than a wall of squares.
    val glassHome = themeset.glass.draws()
    var appQuery by remember { mutableStateOf("") }
    // Their launcher has a search screen of its own: the field moves to the top of the page and
    // the grid fills everything under it, with the clock and calendar tiles out of the way. It is
    // the state the field's focus puts the page in, and back leaves it.
    var glassSearching by remember { mutableStateOf(false) }
    // The render script reads this back from the log, so a frame of the search page proves the
    // page was the one open rather than a home that happened to be empty.
    LaunchedEffect(glassSearching) {
        if (glassSearching) android.util.Log.i("uncomplace", "glass search: page open")
    }
    // Their Control Center, opened by the swipe down from the top right. It is also where this
    // home's settings door lives now: their launcher carries Settings as one of its tiles.
    var showControlCenter by remember { mutableStateOf(false) }
    // The render script reads this back from the log, so a frame of Control Center proves the
    // panel was open rather than the home page or Android's own notification shade, which a swipe
    // starting in the status bar pulls down instead.
    LaunchedEffect(showControlCenter) {
        if (showControlCenter) android.util.Log.i("uncomplace", "control center: open")
    }
    var openFilterFromPanel by remember { mutableStateOf(false) }
    val shownApps = remember(orderedApps, appQuery) {
        if (appQuery.isBlank()) {
            orderedApps
        } else {
            orderedApps.filter { it.label.contains(appQuery, ignoreCase = true) }
        }
    }

    // The JSON documents that are on: features and apps as tiles, widgets above the app grid.
    val jsonTiles = remember(jsonStore.items) {
        jsonStore.enabled(JsonKind.APP) + jsonStore.enabled(JsonKind.FEATURE)
    }
    val jsonWidgets = remember(jsonStore.items) { jsonStore.enabled(JsonKind.WIDGET) }
    val jsonFacts = rememberJsonFacts(state.apps.size)
    val jsonThemes = LocalThemesetStore.current
    var openJsonApp by remember { mutableStateOf<app.uncomplace.json.JsonItem?>(null) }
    // A feature or a widget is the user's own document, so every action in the vocabulary is
    // allowed; the capability gate exists for apps, which are a different promise.
    val jsonRunner = remember(jsonThemes, settings) {
        JsonRunner(
            context = context,
            settings = settings,
            themes = jsonThemes,
            capabilities = Capability.entries.map { it.id }.toSet(),
        )
    }

    val gridState = rememberLazyGridState()
    val now by rememberNow()
    val timeText = remember(now) { formatTime(context, now) }
    val dateText = remember(now) { formatDate(now) }
    val shortDateText = remember(now) { formatShortDate(now) }

    // One fade on first paint, not a stagger per tile: a hundred icons arriving one by one
    // reads as slow, not as considered.
    val contentAlpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        if (reducedMotion) contentAlpha.snapTo(1f) else contentAlpha.animateTo(1f, Motion.enterSpec())
    }

    // The photo the launcher draws, read once for the whole screen.
    //
    // The material used to make its own capture of the wallpaper, on its own coroutine, at its own
    // moment, and on the device that capture came back empty while the photo underneath was on
    // screen: two reads of one thing, one of which worked. A glass surface with no backdrop draws
    // a rim and nothing else, which is what the dock became. So there is one read now, it is the
    // bitmap the screen actually draws, and the material samples that same bitmap: no second
    // capture, no null path, and what the shader bends is exactly what the eye sees behind it.
    val screenWidthPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.toPx()
    }
    val wallpaperBitmap by produceState<android.graphics.Bitmap?>(
        initialValue = null,
        screenWidthPx,
    ) {
        value = WallpaperBackdrop.get(context, screenWidthPx.toInt(), false)
    }
    // The glass theme records one source layer per screen and every pane samples it. Their effect
    // reads a layer, not the window's own content, so the layer is created here and handed down,
    // and what it records is the wallpaper behind the page - never the page itself.
    // The panes are only given a backdrop once there is something in it. Their sample is recorded
    // once per alignment and then reused, so a pane that sampled the layer on the frame before the
    // wallpaper arrived keeps that empty sample for as long as it does not move - which on a still
    // home is forever, and reads as a material that never loaded.
    // A glass theme always has a ground, because a pane with nothing behind it is a flat rounded
    // square and the material is invisible. The wallpaper when the app can read it; when it cannot,
    // the ground the theme ships for exactly this - a picture with edges in it, small enough not to
    // matter in the APK, because a lens can only be seen bending something.
    val themeGround = remember(themeset.id, themeset.glass.draws()) {
        if (themeset.glass.draws()) themeGroundFor(context, themeset.id) else null
    }
    // The ground a glass theme samples is the theme's own bright one, first: their home reads as
    // glass because their wallpaper has colour and edges in it, and a dark photograph under the same
    // pane reads as a flat plate. The user's wallpaper stays the launcher's background and sits
    // under this, so a person's own picture is still what they see behind everything else.
    val glassGround = themeGround ?: wallpaperBitmap
    val glassNoGround = themeset.glass.draws() && glassGround == null
    val liquidBackdrop = if (themeset.glass.draws()) rememberLiquidBackdrop() else null
    LaunchedEffect(wallpaperBitmap, themeGround) {
        android.util.Log.i(
            "uncomplace",
            "glass ground=" + when {
                themeset.wallpaper.solid -> "theme"
                wallpaperBitmap != null -> "wallpaper " + wallpaperBitmap?.width + "x" + wallpaperBitmap?.height
                themeGround != null -> "theme asset " + themeGround.width + "x" + themeGround.height
                else -> "none"
            },
        )
    }
    CompositionLocalProvider(
        app.uncomplace.ui.panel.LocalFlushContent provides flushContentPadding,
        LocalLiquidBackdrop provides liquidBackdrop,
    ) {
    Box(modifier = Modifier.fillMaxSize()) {
        // The glass records only what is behind it, and the page is a sibling of that layer rather
        // than a child of it: a pane inside the content the layer records is the layer drawing
        // itself. So the wallpaper, its scrim and the texture are one layer, and everything the
        // panes are drawn over is the other.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .liquidSource(liquidBackdrop),
        ) {
            // The wallpaper is the launcher's background now, and a photo is not something white
            // labels can be read on, so the blurred capture goes under everything when it is on.
            // With it off the window stays transparent and the system's own wallpaper shows through.
            if (themeset.wallpaper.solid || glassNoGround) {
                // The theme is its own ground: an instrument panel is a painted panel, not a
                // photograph with things on it, so the wallpaper is not behind it at all.
                Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background))
            } else {
                if (themeset.glass.draws()) {
                    // The glass samples the layer this app draws, not the window behind it: with
                    // the window left transparent the wallpaper is the system's, outside the
                    // recorded layer, and every pane came back as its flat fallback colour. A glass
                    // theme draws the photo itself, sharp, because a bend is only visible where
                    // there is an edge to bend.
                    SharpWallpaper(glassGround)
                } else if (wallpaperBlur) {
                    BlurredWallpaper()
                }
                WallpaperScrim(themeset.wallpaper.scrim, themeset.surfaces.scrimColor)
            }
            TextureLayer(texture = themeset.texture, color = MaterialTheme.colorScheme.onSurface)
        }

        // The header is content, not a bar.
        //
        // It used to be a top app bar drawn over the grid, which is why a setup card that
        // scrolled under it was drawn on top of the clock: two things in one place. As the first
        // item of the same list the apps are in, a header and a card cannot occupy the same
        // pixels in any theme, and a theme can put its clock at the foot of the screen instead.
        Scaffold(
            modifier = Modifier.fillMaxSize(),
            containerColor = Color.Transparent,
            // Every inset is applied by hand below, so nothing has to guess who owns the band
            // under the status bar.
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
        ) { innerPadding ->
                // The settings page is opaque and covers the screen, so the grid is not composed
                // behind it. A row of home icons drawing over the page is a z-order fault whatever
                // puts it there, and the one way for it not to draw is not to have it composed.
                if (!showSettings) {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    // Hoisted so the glass material can tell when the grid moved: what it bends is
                    // this content, so a scroll is a new backdrop.
                    state = gridState,
                    modifier = Modifier
                        .fillMaxSize()
                        // The footer band is gone, so the grid runs to the bottom of the screen and
                        // clears only the system's own bar. Bottom content padding would move where
                        // the scroll ends, not where the viewport ends; padding the viewport is what
                        // lets the last row sit in the space the band used to take.
                        // The pinned bands are drawn over the bottom of the screen, so the grid's
                        // own viewport ends above them rather than scrolling under them.
                        .padding(
                            // A glass dock is a sheet over the content, not a band that takes
                            // the content's space: the grid runs to the bottom of the screen and
                            // its icons pass under the sheet, which is the only thing the
                            // material can refract on a home screen. The band's height moves to
                            // the content padding below, so the last row can still be scrolled
                            // clear of the sheet instead of ending underneath it.
                            bottom = if (panel) {
                                with(androidx.compose.ui.platform.LocalDensity.current) {
                                    // Everything the bands take: the readout and the footer are not
                                    // content the grid may slide under. With the dock gone there is
                                    // no sheet to give that space back for.
                                    bottomBandsPx.coerceAtLeast(0).toDp() +
                                        navBarBottom + 2.dp
                                }
                            } else {
                                navBarBottom
                            },
                        )
                        // Nothing is drawn until the foot of the screen has said how tall it is:
                        // a row drawn before then lands in the bands' space and moves afterwards,
                        // which reads as a half-drawn row.
                        // The viewport ends above the bands, and it is clipped there: a row may
                        // not be drawn into the space the footer owns even by a pixel.
                        .clipToBounds()
                        .graphicsLayer {
                            // The bands are the panel layout's own furniture. A page that draws
                            // none of them has nothing to wait for, and waiting anyway is why a
                            // glass home came back as the ground and nothing else.
                            alpha = contentAlpha.value * if (bandsMeasured || !panel) 1f else 0f
                        }
                        // Empty space: a long press brings hidden widgets back, or offers the
                        // picker when they are already showing.
                        .pointerInput(settings.widgetsOnHome) {
                            detectTapGestures(
                                onTap = { homePeek = false },
                                // Empty space does the one thing it can: it brings hidden widgets
                                // back when the setting is off, and opens the widget picker when
                                // they are showing.
                                onLongPress = {
                                    if (settings.widgetsOnHome) {
                                        pickerTargetSlot = null
                                        pickerGroups = widgetOffersByApp(context)
                                        showWidgetPicker = true
                                    } else {
                                        homePeek = true
                                        settings.updateWidgetHintSeen(true)
                                    }
                                },
                            )
                        },
                    // Asymmetric on purpose: the left edge carries the theme's own padding
                    // plus 8dp, the right keeps the theme's. A grid that starts and ends at the
                    // same inset reads as a printed page, not as a home screen.
                    contentPadding = PaddingValues(
                        start = if (flushContentPadding) 0.dp
                        else themeset.grid.edgePaddingDp.dp + 8.dp,
                        end = if (flushContentPadding) 0.dp else themeset.grid.edgePaddingDp.dp,
                        top = innerPadding.calculateTopPadding() + if (panel) 6.dp else 4.dp,
                        // The panel's readout table and footer are pinned at the foot of the
                        // screen, so the grid ends above them instead of scrolling under them.
                        // A glass dock is different: the viewport runs behind the sheet and the
                        // sheet bends what is under it, so its height is not given back here. The
                        // grid's own content runs under the sheet, which is the thing the material
                        // refracts on a home screen, and a bend that only ever happens inside a
                        // debug geometry is not a material anyone sees.
                        bottom = innerPadding.calculateBottomPadding() + 8.dp,
                    ),
                    // The theme's own spacing, which until now was parsed and then ignored: the
                    // grid hardcoded 4dp, so Windows XP's 0dp and Instrument's 8dp never applied.
                    horizontalArrangement = Arrangement.spacedBy(themeset.grid.columnSpacingDp.dp),
                    verticalArrangement = Arrangement.spacedBy(themeset.grid.rowSpacingDp.dp),
                ) {
                    if (glassHome && glassSearching) {
                        // The search page's own top: their field, full width, at the head of the
                        // page, with the grid of apps under it. Nothing else of the home is here.
                        item(key = "glass-search-top", span = { GridItemSpan(maxLineSpan) }) {
                            val focus = remember { FocusRequester() }
                            LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
                            GlassSearchField(
                                query = appQuery,
                                onQuery = { appQuery = it },
                                placeholder = "Filter apps",
                                modifier = Modifier
                                    .padding(top = topInset + 10.dp, bottom = 10.dp)
                                    .focusRequester(focus),
                                onFocusChange = { focused ->
                                    // Leaving the field with nothing typed goes back to the home:
                                    // the page is the field's own state, and an empty one has no
                                    // reason to hold the whole screen.
                                    if (!focused && appQuery.isEmpty()) glassSearching = false
                                },
                            )
                        }
                    }
                    if (glassHome && !glassSearching) {
                        item(key = "glass-header", span = { GridItemSpan(maxLineSpan) }) {
                            // The page's own top starts below the status bar: the window is
                            // edge to edge, so the title would otherwise be cut by the clock in
                            // the corner.
                            Column(
                                modifier = Modifier.padding(
                                    top = topInset + 8.dp,
                                    bottom = 8.dp,
                                ),
                            ) {
                                // Their home opens on two glass tiles, a clock and a calendar,
                                // and the app grid follows. The search field is not in this band:
                                // on their home it is a pill under the grid, so it is drawn there.
                                GlassHomeTiles(now = now)
                            }
                        }
                    }
                    if (!state.isDefaultLauncher) {
                        item(key = "home-role", span = { GridItemSpan(maxLineSpan) }) {
                            SetAsHomeCard(onSetAsDefault = onSetAsDefault)
                        }
                    }
                    // The long press that brings hidden widgets back has no other signifier on this
                    // screen, so it says itself here until the gesture has been used once.
                    if (!settings.widgetsOnHome && !settings.widgetHintSeen) {
                        item(key = "widget-hint", span = { GridItemSpan(maxLineSpan) }) {
                            Text(
                                text = stringResource(R.string.widget_reveal),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(vertical = 4.dp),
                            )
                        }
                    }
                    if (jsonWidgets.isNotEmpty()) {
                        item(key = "json-widgets", span = { GridItemSpan(maxLineSpan) }) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                jsonWidgets.forEach { widget ->
                                    JsonWidgetView(
                                        item = widget,
                                        facts = jsonFacts,
                                        onAction = jsonRunner::run,
                                    )
                                }
                            }
                        }
                    }
                    if (jsonTiles.isNotEmpty()) {
                        item(key = "json-tiles", span = { GridItemSpan(maxLineSpan) }) {
                            JsonTileRow(
                                items = jsonTiles,
                                appsCount = state.apps.size,
                                onOpen = { item ->
                                    if (item.kind == JsonKind.APP) {
                                        openJsonApp = item
                                    } else {
                                        val model = JsonDocs.validate(item.json).model
                                        if (model is JsonModel.Feature) jsonRunner.run(model.actions)
                                    }
                                },
                            )
                        }
                    }
                    if (homeSlots.isNotEmpty()) {
                        item(key = "widgets", span = { GridItemSpan(maxLineSpan) }) {
                            WidgetArea(
                                slots = homeSlots,
                                host = widgetHost,
                                onActiveChange = { slot, index -> widgets.setActive(slot.id, index) },
                                onReorder = { from, to -> widgets.moveSlot(from, to) },
                                onLongPress = { slot -> menuSlot = slot },
                            )
                        }
                    }
                    if (panel && themeset.clock.placement != ClockStyle.PLACEMENT_BOTTOM) {
                        // Band 1: the clock, the date, and one hairline. Nothing else.
                        item(key = "panel-header", span = { GridItemSpan(maxLineSpan) }) {
                            PanelHeaderBlock(
                                time = timeText,
                                date = dateText,
                                modifier = Modifier.padding(bottom = 2.dp),
                                // The XP desktop's date is white on teal, like its app names.
                                inkOverride = if (themeset.id == "windows-xp") {
                                    androidx.compose.ui.graphics.Color.White
                                } else {
                                    null
                                },
                            )
                        }
                        // The instrument blocks are the instrument set's furniture. Windows XP is a
                        // desktop: the picture he sent has a bare teal ground with icons on it and
                        // a taskbar at the foot, and no bracketed readout blocks above the grid.
                        // The clock above stays, because a desktop still says the time.
                        if (themeset.id != "windows-xp") {
                        // Band 2: what the phone is doing, drawn as squares and brackets.
                        item(key = "panel-glyphs", span = { GridItemSpan(maxLineSpan) }) {
                            PanelBlock {
                                Column {
                                    PanelLabel("CORE")
                                    DitherObject(
                                        level = (readings.batteryPercent ?: 0) / 100f,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.fillMaxWidth().height(96.dp),
                                    )
                                }
                            }
                        }
                        item(key = "panel-status-block", span = { GridItemSpan(maxLineSpan) }) {
                            PanelBlock {
                                Column {
                                    PanelLabel("STATUS")
                                    PanelGlyphRow(
                                        batteryPercent = readings.batteryPercent,
                                        charging = readings.charging,
                                        network = readings.network,
                                    )
                                }
                            }
                        }
                        // Band 3: the dot plot, from real frame samples. An empty band does not
                        // ship, so it is only here when there are samples to draw.
                        val samples = frameStats.recentFrameMs.map { it.toFloat() }
                        if (samples.isNotEmpty()) {
                            val ceiling = (samples.maxOrNull() ?: 16f).coerceAtLeast(16f)
                            item(key = "panel-plot", span = { GridItemSpan(maxLineSpan) }) {
                                PanelBlock {
                                    Column {
                                        PanelLabel("FRAME")
                                        SteppedChart(
                                            values = samples.map { (it / ceiling).coerceIn(0f, 1f) },
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                        // Band 4: the tick spectrum, the same samples read as a shape.
                        if (samples.isNotEmpty()) {
                            item(key = "panel-spectrum", span = { GridItemSpan(maxLineSpan) }) {
                                PanelBlock {
                                    Column {
                                        PanelLabel("LOAD")
                                        DitheredBars(
                                            values = samples.takeLast(24).map {
                                                (it / (samples.maxOrNull() ?: 16f)).coerceIn(0f, 1f)
                                            },
                                            color = MaterialTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                        // The meter table: three readings with their meters and percentages.
                        // A block with a label and nothing under it is the same lie as a button
                        // that does nothing, so a block with no readings is not drawn at all.
                        val meters = listOfNotNull(
                            readings.batteryPercent?.let { Triple("BATT", it / 100f, "$it%") },
                            readings.memoryFraction?.let { Triple("MEM", it, percent(it).orEmpty()) },
                            readings.storageFraction?.let { Triple("STORE", it, percent(it).orEmpty()) },
                        )
                        if (meters.isNotEmpty()) {
                            item(key = "panel-meters", span = { GridItemSpan(maxLineSpan) }) {
                                PanelBlock {
                                    Column {
                                        PanelLabel("SEGMENT")
                                        PanelMeters(rows = meters)
                                    }
                                }
                            }
                        }
                        // Band 5's label.
                        item(key = "panel-apps", span = { GridItemSpan(maxLineSpan) }) {
                            PanelBlock {
                                Column {
                                    PanelLabel("APPS")
                                    // Real readings in whole megabytes and gigabytes, so the
                                    // groups are digits a person could check against the table.
                                    PanelCodeBlock(
                                        numbers = listOfNotNull(
                                            readings.memoryUsedBytes?.div(1_000_000L),
                                            readings.storageUsedBytes?.div(1_000_000_000L),
                                            readings.uptime.filter { it.isDigit() }.toLongOrNull(),
                                            readings.appCount.toLong(),
                                        ),
                                    )
                                }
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
                            EmptyRow(onRescan)
                        }
                    }
                    itemsIndexed(
                        shownApps,
                        key = { _, app -> app.componentName.flattenToString() },
                    ) { index, app ->
                        if (glassHome) {
                            // Their icons: a squircle of glass with the name under it, four to a
                            // row. The card with a picture in it belongs to their browse page, not
                            // to their home.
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
                                iconSizeDp = iconSizeDp,
                                labelLines = labelLines,
                                modifier = Modifier.animateItem(),
                            )
                        } else {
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
                            iconSizeDp = iconSizeDp,
                            labelLines = labelLines,
                            modifier = Modifier.animateItem(),
                            row = listFlow,
                            index = if (themeset.grid.listIndex) index else -1,
                        )
                        }
                    }
                    if (glassHome && !glassSearching) {
                        // Their search pill sits under the grid, centred and narrower than the
                        // page. Tapping it opens their search page: the same field, full width at
                        // the top, with the grid under it.
                        item(key = "glass-search", span = { GridItemSpan(maxLineSpan) }) {
                            Box(
                                modifier = Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 6.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                GlassSearchField(
                                    query = appQuery,
                                    onQuery = { appQuery = it },
                                    placeholder = "Search",
                                    modifier = Modifier.width(196.dp),
                                    onFocusChange = { focused -> if (focused) glassSearching = true },
                                )
                            }
                        }
                    }
                    if (themeset.clock.placement == ClockStyle.PLACEMENT_BOTTOM) {
                        item(key = "clock-foot", span = { GridItemSpan(maxLineSpan) }) {
                            ThemeClock(
                                themeset = themeset,
                                timeText = timeText,
                                dateText = dateText,
                                shortDateText = shortDateText,
                                batteryPercent = readings.batteryPercent,
                                charging = readings.charging,
                                modifier = Modifier.padding(top = 14.dp, end = 56.dp),
                            )
                        }
                    }
                    // The footer strip is the shared readout's last band. Windows XP has a taskbar
                    // instead, and its taskbar carries the clock and the tray, so the strip would
                    // be a second band under a band: not drawn in that set at all.
                    if (panel && themeset.id != "windows-xp") {
                        item(key = "panel-footer", span = { GridItemSpan(maxLineSpan) }) {
                            PanelFooter(readings, Modifier.padding(top = 12.dp))
                        }
                    }
                }
                }
            }


        // The pie: a handle on the edge and the ring it opens. It sits above the grid and below
        // the settings page, so the ring draws over icons but never over a sheet.
        // One handle, not two. When the overlay is drawing, it is the one that draws, here as
        // well as over other apps: it is the only one of the two that can be over an app, and two
        // overlapping handles on the home screen is the defect that makes that obvious.
        val overlayDraws = pie != null &&
            pie.setup.overAnyApp &&
            app.uncomplace.onehanded.OneHandedOverlay.running
        if (pie != null && !overlayDraws) {
            OneHandedLayer(
                setup = pie.setup,
                apps = state.apps,
                recent = pie.recent,
                onLaunch = onLaunch,
                onRecordLaunch = pie::recordLaunch,
                hintShown = pie.hintShown,
                onHintSeen = pie::markHintShown,
                // On the home screen the app in front is this launcher, so that is the package
                // the list is checked against: the list fires here as well as in the overlay,
                // rather than only where a foreground is passed in.
                foreground = context.packageName,
                stepAside = pie.setup.stepAside,
            )
        }

        // The mark that names the app is the door into its settings. It sits in the launcher's
        // own top band, under the status bar inset rather than inside the system's status bar,
        // because the system owns that band and eats touches there. It is a sibling of the
        // surface below rather than an action inside it, so the clock never reflows, and it
        // keeps clear of the right edge: on gesture navigation that edge is the back strip.
        // It is not drawn while the page is open: the page is opaque and covers the screen, and a
        // button from the screen underneath it has no business floating over the page's title.
        // A glass theme is their home screen, and their home carries no mark in the corner: the
        // ring is our furniture, and on this page it sat on top of their calendar tile. The door it
        // is has to live somewhere on that page, which is a decision rather than a tidy-up, so it
        // is out of the frame until that is settled.
        if (!showSettings && !glassHome) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .windowInsetsPadding(bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    .height(SettingsMarkBandHeight),
            ) {
                SettingsRing(
                    contentDescriptionText = stringResource(R.string.settings_content_description),
                    onClick = { showSettings = true },
                    modifier = Modifier
                        .align(Alignment.CenterEnd)
                        .padding(end = MARK_END_DP.dp + gestureEnd),
                )
            }
        }

        // Their gesture: a swipe down from the top right opens Control Center. The zone is small and
        // sits over the corner of the page rather than over the grid, so it cannot eat a scroll.
        if (glassHome && !showSettings) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .windowInsetsPadding(bars.only(WindowInsetsSides.Top))
                    .size(width = 120.dp, height = 96.dp)
                    .pointerInput(Unit) {
                        detectVerticalDragGestures(
                            onDragEnd = { },
                        ) { _, dragAmount ->
                            if (dragAmount > 6f) showControlCenter = true
                        }
                    },
            )
        }
        if (glassHome && showControlCenter && !showSettings) {
            GlassControlCenter(
                onDismiss = { showControlCenter = false },
                onOpenSettings = {
                    openFilterFromPanel = false
                    showSettings = true
                },
                onOpenFilter = {
                    openFilterFromPanel = true
                    showSettings = true
                },
            )
        }

        // The instrument status line: pinned to the foot of the screen above the gesture bar, a left
        // cluster and a right cluster, dot separated. It has no ground of its own and nothing behind it,
        // so it is not the footer band he had removed.
        if (panel && !showSettings) {
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .onGloballyPositioned {
                        bottomBandsPx = it.size.height
                        if (it.size.height > 0) bandsMeasured = true
                    }
                    .padding(bottom = navBarBottom + 2.dp),
            ) {
                // The dock is part of this stack and not a sheet pinned over it.
                //
                // It used to be aligned to the bottom of the screen on its own, while this column
                // was aligned to the bottom of the screen too, so the two were laid out into the
                // same pixels: the readout printed across the dock's icons, and the grid's last
                // row scrolled under both, because the height the grid made room for was this
                // column's and never the dock's. The measurement below is of the whole stack now,
                // so the space the grid gives up is the space the dock and the readout take, at
                // any app count and in any theme. A render with six apps and one with twenty-six
                // both showed the overlap, which is what said it was structural and not the
                // scroll edge.
                // There is no dock. He is certain the strip does not belong on his home screen and
                // that he had said so, so it is gone: not hidden, not a setting, not behind a flag.
                // The grid takes the height it used to take, and the glass moves to the app tiles,
                // which are the surface he actually looks at.
                // Windows XP draws its own band: a taskbar with a Start button, a quick launch
                // strip and a tray, and no readout table or status line at all. It is laid out in
                // this same column, so the grid's viewport ends above it exactly as it ends above
                // the readout everywhere else.
                if (themeset.id == "windows-xp") {
                    XpTaskbar(
                        appCount = state.apps.size,
                        clock = remember {
                            java.time.LocalTime.now().format(
                                java.time.format.DateTimeFormatter.ofPattern("h:mm a"),
                            )
                        },
                    )
                } else {
                // Band 6: the readout table, label left, value right.
                PanelTable(
                    // Three facts, once each. APPS and NETWORK belong to the status line under
                    // this table, and printing them in both made the foot of the home read as one
                    // table with its rows out of step.
                    rows = listOfNotNull(
                        readings.batteryPercent?.let { "BATTERY" to "$it%" },
                        readings.memoryFraction?.let { "MEMORY" to percent(it).orEmpty() },
                        readings.storageFraction?.let { "STORAGE" to percent(it).orEmpty() },
                    ),
                )
                // Band 7: the footer, four tiny readouts, dot separated.
                PanelStatusLine(
                    readings = readings,
                    modifier = Modifier.padding(top = 1.dp),
                )
                }
            }
        }
        
        BackHandler(enabled = showSettings) { showSettings = false }
        // Back out of their search page before back leaves the launcher: the page is a state of
        // the home, and the way off it is the same key that got here.
        BackHandler(enabled = glassSearching) {
            glassSearching = false
            appQuery = ""
        }

        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally(
                animationSpec = tween(Motion.MEDIUM_MS, easing = Motion.EaseSheet),
            ) { fullWidth -> fullWidth } + fadeIn(tween(Motion.SMALL_MS)),
            exit = slideOutHorizontally(
                animationSpec = tween(Motion.MEDIUM_MS, easing = Motion.EaseSheet),
            ) { fullWidth -> fullWidth } + fadeOut(tween(Motion.SMALL_MS)),
        ) {
            // The page draws its own ground, but only where the page is: the theme's top bar and
            // the strip past the last row are outside it, and with nothing behind them the
            // launcher's own screen showed through there. So the screen's ground is painted here,
            // once, under everything the page draws: the theme's surface and its texture, edge to
            // edge, on the same plane the page paints.
            Surface(
                modifier = Modifier.fillMaxSize(),
                color = MaterialTheme.colorScheme.surface,
            ) {
                ArtworkBackdrop(uri = settings.artworkUri)
                TextureLayer(texture = themeset.texture, color = MaterialTheme.colorScheme.onSurface)
                SettingsScreen(
                    settings = settings,
                    frameStats = frameStats,
                    startPage = when {
                        openFilterFromPanel -> SettingsPage.FILTER
                        else -> startSettingsPage?.let {
                            runCatching { SettingsPage.valueOf(it) }.getOrNull()
                        }
                    },
                    startFilterPage = startFilterPage,
                    initialPaste = startJsonDocument,
                    onBack = { showSettings = false },
                    // The theme picker previews the home screen with the icons already in hand,
                    // so a theme can be judged without applying it first.
                    previewApps = state.apps.take(PREVIEW_APP_COUNT),
                    apps = state.apps,
                    pie = pie,
                    onOpenAccessibilityDisclosure = onOpenAccessibilityDisclosure,
                )
            }
        }
    }

    // Opened by name, once the store has its items: the harness asks for an app page the same way
    // it asks for a settings page, instead of walking to it.
    LaunchedEffect(startJsonApp, jsonStore.items.size) {
        if (openJsonApp == null && startJsonApp != null) {
            openJsonApp = jsonStore.items.firstOrNull { it.key() == startJsonApp }
        }
    }

    openJsonApp?.let { item ->
        BackHandler { openJsonApp = null }
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background,
        ) {
            JsonAppScreen(
                item = item,
                appsCount = state.apps.size,
                store = jsonStore,
                settings = settings,
                themes = jsonThemes,
                onClose = { openJsonApp = null },
            )
        }
    }

    menuSlot?.let { slot ->
        WidgetSlotSheet(
            onRemove = {
                slot.active?.let { widget ->
                    widgets.remove(widget.appWidgetId)
                    widgetHost.deleteAppWidgetId(widget.appWidgetId)
                }
            },
            onStack = {
                pickerTargetSlot = slot.id
                showWidgetPicker = true
            },
            onDismiss = { menuSlot = null },
        )
    }

    if (showWidgetPicker) {
        WidgetPickerSheet(
            groups = pickerGroups,
            host = widgetHost,
            onRefresh = { pickerGroups = widgetOffersByApp(context) },
            onPick = { offer ->
                val target = pickerTargetSlot
                placeWidget(
                    context = context,
                    host = widgetHost,
                    offer = offer,
                    onBound = { placed ->
                        if (target != null) widgets.addToStack(target, placed) else widgets.add(placed)
                    },
                    onNeedsSystemBind = onBindWidget,
                )
                showWidgetPicker = false
                pickerTargetSlot = null
            },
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
            onDismiss = { actionsTarget = null },
            onSelect = {
                selection = setOf(packageName)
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
                pickerTargetSlot = null
                pickerGroups = listOf(packageName to widgetOffers(context, packageName))
                showWidgetPicker = true
            },
            onChangeIcon = {
                iconTarget = app
                actionsTarget = null
            },
        )
    }

    // The theme's own drawing of an app's icon, frozen into a picture when he asks for it. It goes
    // through the same renderer the grid uses, at twice the largest icon size so it still looks
    // right if the icon size is raised, and it is stored as pixels rather than as a theme
    // reference: that is what makes it survive a theme change.
    val iconPalette = LocalResolvedPalette.current
    val iconDensity = androidx.compose.ui.platform.LocalDensity.current
    iconTarget?.let { app ->
        IconPickerSheet(
            app = app,
            hasOverride = IconOverrides.has(app.packageName),
            onDismiss = { iconTarget = null },
            onChooseImage = { pickIconImage.launch(arrayOf("image/*")) },
            onUseTheme = {
                val sidePx = with(iconDensity) { ICON_OVERRIDE_SOURCE_DP.dp.roundToPx() }
                val rendered = runCatching {
                    IconComposition.render(
                        source = app.icon,
                        glyph = app.glyph,
                        componentKey = app.componentName.flattenToString(),
                        icon = themeset.icon,
                        palette = iconPalette,
                        plateColor = plateColorFor(themeset.icon, iconPalette),
                        sizePx = sidePx,
                    ).asAndroidBitmap()
                }.getOrNull()
                if (rendered != null) {
                    IconOverrides.set(context, app.packageName, rendered, "theme")
                }
                iconTarget = null
            },
            onReset = {
                IconOverrides.clear(context, app.packageName)
                iconTarget = null
            },
        )
    }

    // The dock is one sheet of the material, not a row of separate pills: one refraction across
    // the whole width, with the apps inside it at the concentric radius.
    //
    // It lives inside the pinned bottom column above, with the readout table and the status line,
    // because a sheet aligned to the bottom of the screen and a column aligned to the bottom of the
    // screen are two things in one place. Not while the settings page is open: the page is opaque
    // and covers the screen, and only a glass theme has a dock, which is why the overlap showed on
    // liquid glass and nowhere else.

    // The XP folder window floats over the desktop rather than taking a block in the list. A window
    // that pushes the grid down is a widget stacked on a page; a window that sits on top of the
    // icons is a desktop with a window open on it, which is the whole reading. It has no pointer
    // handling of its own, so a tap on the desktop around it still reaches the grid underneath.
    // A desktop has no status bar: the theme's own taskbar carries the clock and the tray, and
    // two clocks on one screen is the kind of detail that makes a set look assembled rather than
    // designed. The system bar is hidden for this set only, and put back for every other one.
    val hostView = androidx.compose.ui.platform.LocalView.current
    // The theme actually in force, once per change. The smoke's dock check greps the tree for an
    // app label, which every theme has, so a walk that failed to select Liquid glass passed its
    // own precondition and produced a set of frames of the wrong home. A frame that cannot say
    // which theme it is, is not evidence of anything.
    androidx.compose.runtime.LaunchedEffect(themeset.id) {
        android.util.Log.i(
            "uncomplace",
            "theme id=" + themeset.id,
        )
    }
    androidx.compose.runtime.LaunchedEffect(themeset.id) {
        val window = (hostView.context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val controller = androidx.core.view.WindowCompat.getInsetsController(window, hostView)
        if (themeset.id == "windows-xp") {
            controller.hide(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        } else {
            controller.show(androidx.core.view.WindowInsetsCompat.Type.statusBars())
        }
    }

    if (themeset.id == "windows-xp" && !showSettings) {
        Box(Modifier.fillMaxSize()) {
            // Sized and placed so the desktop reads as a desktop: the window covers most of the
            // middle, and the first row of icons sits above it with the last column showing beside
            // it. Full width at the top hid the whole grid, which is a window on a blank page.
            // A window, not a panel: half the width, its own height from the three dialogs, and
            // the desktop showing on all four sides of it. Full width at the top hid the grid and
            // read as a page with a window on it rather than a desktop with a window open.
            XpFolderWindow(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(end = 10.dp, top = 230.dp)
                    .fillMaxWidth(0.52f),
            )
        }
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
            TextButton(shape = MaterialTheme.shapes.small, onClick = onUninstall) {
                Text(stringResource(R.string.selection_uninstall))
            }
            TextButton(shape = MaterialTheme.shapes.small, onClick = onCancel) {
                Text(stringResource(R.string.selection_cancel))
            }
        }
    }
}

/**
 * The wallpaper, blurred, drawn by the launcher.
 *
 * App names sit on a photo, and a photo is not a background white text can be read on. The blur
 * comes from one cached capture ([WallpaperBackdrop]) rather than a live effect, so it costs one
 * bitmap per frame instead of a blur per frame.
 */
@Composable
private fun BlurredWallpaper() {
    val context = LocalContext.current
    val widthPx = with(LocalDensity.current) {
        LocalConfiguration.current.screenWidthDp.dp.roundToPx()
    }
    val backdrop by produceState<android.graphics.Bitmap?>(initialValue = null, widthPx) {
        value = WallpaperBackdrop.get(context, widthPx, true)
    }
    backdrop?.let { bitmap ->
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * The ground a glass theme ships for a phone whose wallpaper the app cannot read.
 *
 * One file per theme id under `assets/themes/grounds`, so a theme that is made of glass brings the
 * thing its panes bend with it. Nothing else reads these, and a theme without one falls back to its
 * own dark ground.
 */
private fun themeGroundFor(context: android.content.Context, themeId: String): android.graphics.Bitmap? =
    runCatching {
        context.assets.open("themes/grounds/$themeId.jpg").use {
            android.graphics.BitmapFactory.decodeStream(it)
        }
    }.getOrNull()

/**
 * The wallpaper, sharp, drawn by the launcher.
 *
 * A glass theme needs the photo itself, not a blurred average of it: the bend at a glass rim is
 * only visible where the wallpaper has an edge to bend, and a blur is the one thing that removes
 * every edge. This is the same cached capture the blurred path uses, with the blur left off.
 */
@Composable
private fun SharpWallpaper(backdrop: android.graphics.Bitmap?) {
    backdrop?.let { bitmap ->
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * A dark gradient over the wallpaper. It is what makes white labels legible on a bright
 * photo without drawing a card behind every icon.
 */
@Composable
internal fun WallpaperScrim(strength: Float, color: Color = Color.Black) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    0f to color.copy(alpha = strength * 1.3f),
                    0.32f to color.copy(alpha = strength * 0.4f),
                    1f to color.copy(alpha = strength),
                ),
            ),
    )
}

/**
 * The band at the foot of the screen.
 *
 * `rule` is a hairline, the way a printed panel is closed off at the bottom. `status` is the
 * launcher's own status line, and it carries only what is true: how many apps are installed and
 * which theme is drawing them. A theme that asks for neither gets neither.
 */
@Composable
private fun SetAsHomeCard(onSetAsDefault: () -> Unit) {
    Card(modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 4.dp, vertical = 12.dp),
        shape = MaterialTheme.shapes.extraLarge,
        // Opaque, not nearly opaque. At 94% the wallpaper came through this card's own text
        // block and the clock read straight over the top of it, which is what his screen showed.
        // A card that holds text has to be a surface, not a tint.
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            // One accent per screen, and on this card the accent is the button: it is the thing
            // to press. The title was onSurface, which in a one-hue theme is the same saturated
            // ink as the button, so the card carried the accent twice. It is onSurfaceVariant
            // now, the theme's second ink, and the 600 weight is what makes it a title.
            Text(
                text = stringResource(R.string.set_home_title),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight(600)),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = stringResource(R.string.set_home_body),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(14.dp))
            // The button takes the theme's own corner radius. A pill inside a theme whose tiles
            // are square is the one shape on the screen that belongs to no theme at all.
            Button(
                onClick = onSetAsDefault,
                shape = RoundedCornerShape(LocalThemeset.current.grid.tileCornerRadiusDp.dp),
            ) {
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
private fun EmptyRow(onRescan: () -> Unit) {
    // An empty list with nothing to tap is a dead end: the one action that can change it is a
    // rescan, so it is here rather than only in the system settings.
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 40.dp),
    ) {
        Text(
            text = stringResource(R.string.apps_empty),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        TextButton(shape = MaterialTheme.shapes.small, onClick = onRescan) {
            Text(stringResource(R.string.apps_empty_action))
        }
    }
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

/** The compact clock's date: short enough to sit beside the time without being cut off. */
private fun formatShortDate(date: LocalDateTime): String =
    date.format(DateTimeFormatter.ofPattern("EEE d MMM"))

private const val WIDTH_COMPACT_DP = 360
private const val WIDTH_MEDIUM_DP = 600
private const val WIDTH_EXPANDED_DP = 840

/** How many icons a theme preview draws: two rows on a phone, whatever the theme's density. */
private const val PREVIEW_APP_COUNT = 12

/** Space between the settings mark and the screen edge, before the gesture strip is added. */
private const val MARK_END_DP = 12

/** Selection is a set of package names, because that is what the actions take. */
private fun Set<String>.toggle(packageName: String): Set<String> =
    if (contains(packageName)) this - packageName else this + packageName

/**
 * A picked picture, decoded to at most [maxSide] on its long side.
 *
 * The bounds are read first and a power-of-two sample is chosen from them, which is the only way to
 * decode a twelve-megapixel photo on a phone without holding the whole thing in memory. The store
 * centre-crops and scales it to its own size afterwards.
 */
private const val ICON_OVERRIDE_SOURCE_DP = 144f

private fun decodeBoundedIcon(
    context: android.content.Context,
    uri: android.net.Uri,
    maxSide: Int,
): android.graphics.Bitmap? = runCatching {
    val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, bounds)
    }
    var sample = 1
    val longest = maxOf(bounds.outWidth, bounds.outHeight)
    while (longest / sample > maxSide) sample *= 2
    val options = android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use {
        android.graphics.BitmapFactory.decodeStream(it, null, options)
    }
}.getOrNull()

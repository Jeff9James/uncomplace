package app.uncomplace.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.annotation.StringRes
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.uncomplace.BuildInfo
import app.uncomplace.R
import app.uncomplace.ui.components.ControlSurface
import app.uncomplace.data.Control
import androidx.compose.foundation.layout.RowScope
import app.uncomplace.ui.components.ControlSlider
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.ui.components.ControlSwitch
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.panel.PanelBlock
import app.uncomplace.ui.panel.PanelLabel
import app.uncomplace.ui.panel.PanelLabelStrong
import app.uncomplace.ui.panel.PanelSectionStrip
import app.uncomplace.ui.components.TextureLayer
import app.uncomplace.capsule.CapsuleRuntime
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedStore
import app.uncomplace.data.SettingsStore
import app.uncomplace.data.WallpaperBackdrop
import app.uncomplace.flow.FlowStore
import app.uncomplace.perf.FrameStats
import app.uncomplace.ui.flow.FlowScreen
import app.uncomplace.ui.rules.RulesScreen
import app.uncomplace.ui.theme.LocalThemeset
import app.uncomplace.ui.theme.LocalThemesetStore
import app.uncomplace.perf.StartupTiming
import app.uncomplace.ui.components.AppMark
import app.uncomplace.ui.components.ControlTopBar
import app.uncomplace.ui.systemBarsInsets
import java.util.Locale

/**
 * The settings page. Full screen, back returns home. Section headers use the 12/700 uppercase
 * role from docs/TYPE-SCALE.md; everything else is Material components on the launcher's type
 * scale, so the page carries the same ROND as the home screen.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: SettingsStore,
    frameStats: FrameStats,
    onBack: () -> Unit,
    previewApps: List<InstalledApp> = emptyList(),
    apps: List<InstalledApp> = emptyList(),
    pie: OneHandedStore? = null,
    // A proof render opens one page directly. The hub is the default, as it is for a person.
    startPage: SettingsPage? = null,
    // The filter's own page, named by the caller: "am start ... --es filter_page FILTER".
    startFilterPage: String? = null,
    // Play requires the disclosure to be reachable on request, not only on the first launch.
    onOpenAccessibilityDisclosure: () -> Unit = {},
    // A document to put in the paste field, for a caller that cannot type it.
    initialPaste: String? = null,
) {
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    // A page opened by name opens the page itself, not just the hub row that leads to it.
    //
    // These flags were only ever set by a tap, so startPage = JSON put the hub into its JSON
    // state and left the paste page uncomposed: the header and footer drew and the body was
    // empty, which is what the tester saw four times and what I misread as a state write.
    var showThemes by remember { mutableStateOf(false) }
    var showFilter by remember { mutableStateOf(startPage == SettingsPage.FILTER) }
    // The paste page is the one opened by name from outside, so it is the one that has to start
    // open. The rest are still reached by tapping the hub, as they always were.
    var showJson by remember { mutableStateOf(startPage == SettingsPage.JSON) }
    var showIsland by remember { mutableStateOf(startPage == SettingsPage.DYNAMIC_ISLAND) }
    var showFlow by remember { mutableStateOf(false) }
    var showRules by remember { mutableStateOf(false) }
    var showOneHanded by remember { mutableStateOf(startPage == SettingsPage.ONE_HAND) }
    var page by remember { mutableStateOf<SettingsPage?>(startPage) }
    var showNumbers by remember { mutableStateOf(false) }
    val themesetStore = LocalThemesetStore.current
    val bars = systemBarsInsets()
    val barsPadding = bars.asPaddingValues()
    val navBarBottom = barsPadding.calculateBottomPadding()

    if (showFilter) {
        PlainSettings {
            FilterScreen(onBack = { showFilter = false }, startPage = startFilterPage)
        }
        return
    }

    if (showJson) {
        PlainSettings { JsonScreen(onBack = { showJson = false }, initialPaste = initialPaste) }
        return
    }

    if (showFlow) {
        PlainSettings { FlowScreen(onBack = { showFlow = false }) }
        return
    }

    if (showIsland) {
        PlainSettings {
            CapsuleScreen(
                settings = CapsuleRuntime.settings(context),
                onBack = { showIsland = false },
            )
        }
        return
    }

    if (showRules) {
        PlainSettings { RulesScreen(onBack = { showRules = false }) }
        return
    }

    if (showThemes && themesetStore != null) {
        PlainSettings {
            ThemePickerScreen(
                store = themesetStore,
                apps = previewApps,
                onBack = { showThemes = false },
            )
        }
        return
    }

    if (showOneHanded && pie != null) {
        PlainSettings { OneHandedEditorScreen(store = pie, apps = apps, onBack = { showOneHanded = false }) }
        return
    }

    val themeset = LocalThemeset.current
    val surface = MaterialTheme.colorScheme.surface
    val ink = MaterialTheme.colorScheme.onSurface
    CompositionLocalProvider(
        // Settings is plain Material 3, every page of it: bare rows with no outline and no rule
        // between them, chips as rounded outlines with the chosen one filled, and the slider with
        // its tick marks. The themesets keep the home screen.
        app.uncomplace.ui.components.LocalPlainMaterial provides true,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(surface),
        ) {
            // The theme's ground, printed behind the page and edge to edge, so the launcher is not
            // showing under the last row.
            TextureLayer(texture = themeset.texture, color = ink)
            Scaffold(
                containerColor = Color.Transparent,
        // The insets are applied explicitly here for the same reason as on the home screen:
        // nothing on this page may sit under the status bar or the gesture bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        // The instrument's status line, on every page: what the page is on the left, what the app
        // is on the right. It is the Scaffold's own bottom bar, so no page can draw over it.
        bottomBar = {
            app.uncomplace.ui.panel.InstrumentStatusLine(
                left = (page?.labelRes?.let { context.getString(it) }
                    ?: context.getString(R.string.settings_title)).uppercase(),
                right = "UNCOMPLACE " + app.uncomplace.BuildInfo.VERSION_LABEL,
                modifier = Modifier.padding(bottom = navBarBottom + 4.dp),
            )
        },
        topBar = {
            // The theme's own top bar, not Material's in a different colour: a glass slab, a
            // terminal header or a printed band, whichever this theme says a top bar is.
            ControlTopBar(
                title = stringResource(page?.labelRes ?: R.string.settings_title),
                backLabel = stringResource(R.string.back),
                onBack = { if (page != null) page = null else onBack() },
                modifier = Modifier.windowInsetsPadding(
                    bars.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                ),
            )
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = navBarBottom + 24.dp),
        ) {
            if (page == null) {
                settingsHub(uriHandler) { opened ->
                    when (opened) {
                        SettingsPage.DYNAMIC_ISLAND -> showIsland = true
                        SettingsPage.FILTER -> showFilter = true
                        SettingsPage.JSON -> showJson = true
                        else -> page = opened
                    }
                }
            } else {
            if (page == SettingsPage.APPEARANCE) {
            item { SectionHeader(stringResource(R.string.theme_row)) }
            item {
                val themesetStore = LocalThemesetStore.current
                ControlRow(
                    modifier = Modifier.clickable { showThemes = true },
                    supporting = {
                        Text(
                            text = stringResource(R.string.theme_row_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        Text(
                            text = themesetStore?.current?.name.orEmpty(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.theme_row),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            item {
                ControlRow(
                    supporting = {
                        Text(
                            text = stringResource(R.string.setting_wallpaper_blur_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            checked = settings.wallpaperBlur,
                            onCheckedChange = settings::updateWallpaperBlur,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.setting_wallpaper_blur),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            item {
                // The person's own artwork, in place of a store: no paid tier, no download.
                val pickArtwork = androidx.activity.compose.rememberLauncherForActivityResult(
                    androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
                ) { uri ->
                    if (uri != null) {
                        runCatching {
                            context.contentResolver.takePersistableUriPermission(
                                uri,
                                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
                            )
                        }
                        settings.updateArtwork(uri.toString())
                    }
                }
                ControlRow(
                    supporting = {
                        Text(
                            text = if (settings.artworkUri == null) {
                                "A picture of your own behind the grid. No store, nothing bought."
                            } else {
                                "Your picture is behind the grid."
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            if (settings.artworkUri != null) {
                                TextButton(shape = MaterialTheme.shapes.small, onClick = { settings.updateArtwork(null) }) { Text("Clear") }
                            }
                            TextButton(shape = MaterialTheme.shapes.small, onClick = { pickArtwork.launch(arrayOf("image/*")) }) {
                                Text(if (settings.artworkUri == null) "Choose" else "Change")
                            }
                        }
                    },
                ) {
                    Text("Theme artwork", style = MaterialTheme.typography.bodyLarge)
                }
            }
            item {
                // A control gets its own band, labelled the way every other band is, so the
                // slider is a block with a reading rather than a line floating on the ground.
                PanelBlock(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                        ) {
                            PanelLabelStrong(stringResource(R.string.setting_icon_size))
                            Text(
                                text = "${settings.iconSizeDp} dp",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        ControlSlider(
                            value = settings.iconSizeDp.toFloat(),
                            onValueChange = { settings.updateIconSizeDp(it.toInt()) },
                            valueRange = SettingsStore.MIN_ICON_SIZE.toFloat()..SettingsStore.MAX_ICON_SIZE.toFloat(),
                            steps = 7,
                        )
                    }
                }
            }
            }

            if (page == SettingsPage.WIDGETS) {
            item {
                ControlRow(
                    supporting = {
                        Text(
                            text = stringResource(R.string.setting_widgets_home_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            checked = settings.widgetsOnHome,
                            onCheckedChange = settings::updateWidgetsOnHome,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.setting_widgets_home),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            }
            if (page == SettingsPage.ONE_HAND) {
            item {
                ControlRow(
                    modifier = Modifier.clickable { showOneHanded = true },
                    supporting = {
                        Text(
                            text = stringResource(R.string.pie_row_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        Text(
                            text = if (pie?.setup?.enabled == true) {
                                stringResource(R.string.pie_enabled)
                            } else {
                                stringResource(R.string.pie_disabled)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.pie_row),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            }
            if (page == SettingsPage.LOCK_SCREEN) {
            item { LockScreenSettings() }
            }

            if (page == SettingsPage.APPEARANCE) {
            // No strip here: GRID COLUMNS // and LABEL LINES // are blocks with their own labels,
            // and a strip above them would be a band with nothing of its own in it.
            item {
                ChoiceRow(
                    label = stringResource(R.string.setting_columns),
                    options = listOf(
                        SettingsStore.COLUMNS_AUTO to stringResource(R.string.setting_columns_auto),
                        4 to "4",
                        5 to "5",
                        6 to "6",
                    ),
                    selected = settings.gridColumns,
                    onSelect = settings::updateGridColumns,
                )
            }
            item {
                ChoiceRow(
                    label = stringResource(R.string.setting_label_lines),
                    options = listOf(
                        1 to "1",
                        2 to "2",
                    ),
                    selected = settings.labelLines,
                    onSelect = settings::updateLabelLines,
                )
            }
            // What the sliders above add up to: the grid itself, drawn at the current icon size,
            // column count and label lines. It fills the space under the last block with the one
            // thing that belongs there, a reading, rather than leaving a framed area empty.
            item {
                val themesetNow = LocalThemeset.current
                val previewThemeset = themesetNow.copy(
                    grid = themesetNow.grid.copy(
                        columns = settings.gridColumns,
                        iconSizeDp = settings.iconSizeDp,
                        labelLines = settings.labelLines,
                    ),
                )
                PanelBlock(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            PanelLabelStrong("Preview")
                            Text(
                                text = buildString {
                                    append(
                                        if (settings.gridColumns == 0) "AUTO" else
                                            "${settings.gridColumns} COLUMNS",
                                    )
                                    append(" · ${settings.iconSizeDp} DP")
                                    append(" · ${settings.labelLines} LINE")
                                    if (settings.labelLines > 1) append("S")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        app.uncomplace.ui.components.HomePreview(
                            themeset = previewThemeset,
                            apps = previewApps,
                            modifier = Modifier.fillMaxWidth().height(168.dp),
                        )
                    }
                }
            }
            }

            if (page == SettingsPage.ACTION_CENTER) {
            item {
                ControlRow(
                    modifier = Modifier.clickable { onOpenAccessibilityDisclosure() },
                    supporting = {
                        Text(
                            text = "What Flow can see through Android's accessibility service, " +
                                "and how to turn it off.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                ) {
                    Text(
                        text = "Accessibility disclosure",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            item {
                ControlRow(
                    modifier = Modifier.clickable { showFlow = true },
                    supporting = {
                        Text(
                            text = stringResource(R.string.flow_row_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        Text(
                            text = if (FlowStore(context).enabled) {
                                stringResource(R.string.flow_on)
                            } else {
                                stringResource(R.string.flow_off)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.flow_row),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            }

            if (page == SettingsPage.NOTIFICATIONS) {
            item { SectionHeader(stringResource(R.string.rules_title)) }
            item {
                ControlRow(
                    modifier = Modifier.clickable { showRules = true },
                    supporting = {
                        Text(
                            text = stringResource(R.string.rules_row_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.rules_row),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            }


            // The version rides on the section header, so a screenshot of this page answers
            // "which build is this" without scrolling to About.
            if (page == SettingsPage.PERFORMANCE) {
                item {
                    // The strip names the block's content, not the page: the page title already
                    // says Performance, so repeating it here would say nothing twice.
                    SectionHeader("Timings · " + BuildInfo.VERSION_LABEL)
                }
            item { ValueRow(stringResource(R.string.perf_cold_start), coldStartText()) }
            item { ValueRow(stringResource(R.string.perf_average), msText(frameStats.averageFrameMs)) }
            item { ValueRow(stringResource(R.string.perf_p95), msText(frameStats.p95FrameMs)) }
            item { ValueRow(stringResource(R.string.perf_jank), percentText(frameStats.jankPercent)) }
            item { ValueRow(stringResource(R.string.perf_refresh), "${frameStats.refreshHz} Hz") }
            // The raw numbers are for a bug report, not for the person reading the page, so they
            // sit behind one row instead of five.
            item {
                ControlRow(
                    modifier = Modifier.clickable { showNumbers = !showNumbers },
                    trailing = {
                        Text(
                            text = if (showNumbers) "-" else "+",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.perf_numbers),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (showNumbers) {
            // The insets the window actually reports, so a screenshot from a phone answers the
            // question "what did the app see" without a cable.
            item {
                ValueRow(
                    stringResource(R.string.perf_inset_top),
                    "${barsPadding.calculateTopPadding().value.toInt()} dp",
                )
            }
            // The drawer's backdrop is built once, off the main thread. This is that cost, so it
            // can be reported from a phone rather than guessed at.
            item {
                ValueRow(
                    stringResource(R.string.perf_backdrop),
                    if (WallpaperBackdrop.lastBuildMs < 0) {
                        "-"
                    } else {
                        "${WallpaperBackdrop.lastBuildMs} ms"
                    },
                )
            }
            item {
                ValueRow(
                    stringResource(R.string.perf_inset_bottom),
                    "${barsPadding.calculateBottomPadding().value.toInt()} dp",
                )
            }
            }
            }

            }
            item { HorizontalDivider() }
            item { Spacer(Modifier.height(24.dp)) }
            }
            }
        }
    }
}

/** One row on the settings hub. The order here is the order the hub shows. */
enum class SettingsPage(
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int,
) {
    APPEARANCE(R.string.section_appearance, R.string.page_appearance_desc),
    FILTER(R.string.page_filter, R.string.page_filter_desc),
    JSON(R.string.page_json, R.string.page_json_desc),
    WIDGETS(R.string.section_widgets, R.string.page_widgets_desc),
    ONE_HAND(R.string.pie_title, R.string.page_one_hand_desc),
    LOCK_SCREEN(R.string.section_lock_screen, R.string.page_lock_desc),
    DYNAMIC_ISLAND(R.string.page_dynamic_island, R.string.page_dynamic_island_desc),
    ACTION_CENTER(R.string.section_flow, R.string.page_action_center_desc),
    NOTIFICATIONS(R.string.page_notifications, R.string.page_notifications_desc),
    PERFORMANCE(R.string.section_performance, R.string.page_performance_desc),
}

/**
 * The hub: every subsection is one row with its name, a one-line description and a chevron.
 * About is content below a divider at the bottom of the hub itself, not a row and not a page.
 */
private fun LazyListScope.settingsHub(
    uriHandler: UriHandler,
    onOpen: (SettingsPage) -> Unit,
) {
    // One block, seven bands: the label strip, then every section closed by a single hairline,
    // which is how the references print a page of entries. The corner brackets belong to the
    // block, so the list reads as one framed panel rather than seven loose rows.
    item(key = "SECTIONS") {
        // A glass theme draws each row as its own pane, the way the reference does; every other
        // theme keeps one framed block whose rows are separated by hairlines, because that is what
        // a panel is. The row's own content is the same in both, so it is written once.
        val glassRows = LocalThemeset.current.glass.draws()
        val rows: @Composable () -> Unit = {
            Column {
                PanelLabel("SECTIONS")
                SettingsPage.values().forEachIndexed { index, page ->
                    if (index > 0 && !glassRows) {
                        HorizontalDivider(
                            thickness = 1.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
                        )
                    }
                    val row: @Composable RowScope.() -> Unit = {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(page.labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = stringResource(page.descRes),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Icon(
                            painter = painterResource(R.drawable.ic_chevron_right),
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (glassRows) {
                        ControlSurface(
                            control = Control.SETTINGS_ROW,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp)
                                .clickable { onOpen(page) }
                                .testTag("settings_row_${page.name}"),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                content = row,
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onOpen(page) }
                                .testTag("settings_row_${page.name}")
                                .padding(vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            content = row,
                        )
                    }
                }
            }
        }
        if (glassRows) {
            // No frame around the block: each row is its own card, and a bracket around a stack of
            // cards is two shapes saying the same thing.
            Box(modifier = Modifier.padding(horizontal = 4.dp)) { rows() }
        } else {
            PanelBlock(modifier = Modifier.padding(horizontal = 4.dp)) { rows() }
        }
    }
    // About is not a page. It sits at the foot of the hub as content: nothing here to tap but the
    // repository link.
    item(key = "ABOUT") {
        PanelBlock(modifier = Modifier.padding(horizontal = 4.dp, vertical = 8.dp)) {
            Column {
                PanelLabel("ABOUT")
                AppMark(modifier = Modifier.padding(bottom = 10.dp), size = 48.dp)
                Text(
                    text = "uncomplace ${BuildInfo.VERSION_LABEL}",
                    style = MaterialTheme.typography.bodyLarge,
                )
                Text(
                    text = stringResource(R.string.about_free),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = stringResource(R.string.about_licence),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(6.dp))
                TextButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = { uriHandler.openUri(BuildInfo.REPO_URL) },
                ) {
                    Text(BuildInfo.REPO_URL)
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    // Every section opens the way a band does: a bracketed strip with the label in the panel's
    // voice, closed by a hairline. The rows under it keep their own rules.
    PanelSectionStrip(
        label = text,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
        strong = true,
    )
}

@Composable
private fun ChoiceRow(
    label: String,
    options: List<Pair<Int, String>>,
    selected: Int,
    onSelect: (Int) -> Unit,
) {
    // A group of choices is a band too: its label in the panel's voice, the chips inside the
    // brackets, and the block closed by its own rule.
    PanelBlock(modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
        Column {
            PanelLabelStrong(label)
            Spacer(Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEach { (value, text) ->
                    ControlChip(
                        label = text,
                        selected = selected == value,
                        onClick = { onSelect(value) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ValueRow(label: String, value: String) {
    // The label was smaller than its own value, which is backwards: a setting's name is what you
    // scan for. Label at 14 in the theme's ink, the reading at 12 in the second ink set in
    // tracked caps, so the pair reads as name then reading rather than as two body lines.
    ControlRow(
        supporting = {
            Text(
                text = value.uppercase(),
                style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.08.em),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight(600)),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** One page in plain Material 3, for the pages hosted above the hub. */
@Composable
private fun PlainSettings(content: @Composable () -> Unit) {
    CompositionLocalProvider(app.uncomplace.ui.components.LocalPlainMaterial provides true) {
        content()
    }
}

private fun coldStartText(): String =
    if (StartupTiming.firstFrameMs < 0.0) "-" else msText(StartupTiming.firstFrameMs)

private fun msText(value: Double): String = String.format(Locale.US, "%.1f ms", value)

private fun percentText(value: Double): String = String.format(Locale.US, "%.1f%%", value)

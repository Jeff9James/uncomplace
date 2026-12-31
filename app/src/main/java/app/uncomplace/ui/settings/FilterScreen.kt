package app.uncomplace.ui.settings

import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import app.uncomplace.privacy.PrivacyVeil
import app.uncomplace.privacy.PrivacyVeilService
import app.uncomplace.privacy.PrivacyVeilStore
import app.uncomplace.ui.settings.PermissionBanner
import app.uncomplace.permissions.Access
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.annotation.StringRes
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.uncomplace.R
import app.uncomplace.ui.components.ControlSlider
import app.uncomplace.ui.components.ControlTopBar
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.DialogAction
import app.uncomplace.ui.components.ControlSwitch
import app.uncomplace.filter.ColorTemperature
import app.uncomplace.filter.FilterConfig
import app.uncomplace.filter.FilterPermissions
import app.uncomplace.filter.FilterReason
import app.uncomplace.filter.FilterRuntime
import app.uncomplace.filter.FilterService
import app.uncomplace.filter.FilterStore
import app.uncomplace.ui.systemBarsInsets
import java.util.Locale

/**
 * The screen filter's page: what it draws, when, for which apps, and the veil.
 *
 * Every number here is read back from what is actually in force: the dim is the layer's alpha,
 * the kelvin is the tint's temperature, the brightness is what the system reports, and the sun
 * times are the ones the schedule will use.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterScreen(onBack: () -> Unit, startPage: String? = null) {
    val context = LocalContext.current
    val store = remember(context) { FilterStore(context) }
    val config = store.config
    val runtime by FilterRuntime.state.collectAsStateWithLifecycle()
    val bars = systemBarsInsets()

    // The permission state lives in the system, so it is re-read whenever this page comes back
    // into view rather than cached in a remembered value.
    var permissionTick by remember { mutableIntStateOf(0) }
    // The page is a hub of five rows, the same pattern the settings page uses, so the filter's own
    // numbers are one tap in rather than at the bottom of everything the feature can do.
    // A page named by the caller opens on that page. The veil evidence needs the Screen filter
    // page, whose Privacy display section is the only place the stripes can be switched on, and a
    // tap on the hub row did not open it on the emulator: the harness lands here instead.
    var page by remember {
        mutableStateOf(
            startPage?.let { name -> FilterPage.entries.firstOrNull { it.name == name } },
        )
    }
    // A page named by a caller that arrives while this composition already exists - the harness
    // hands the intent to an app that is already running - still opens it.
    LaunchedEffect(startPage) {
        if (startPage != null) {
            page = FilterPage.entries.firstOrNull { it.name == startPage }
        }
    }
    var showMore by remember { mutableStateOf(false) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { permissionTick++ }

    val permissions = remember(permissionTick, context) {
        PermissionState(
            overlay = FilterPermissions.canDrawOverlays(context),
            writeSettings = FilterPermissions.canWriteSettings(context),
            usage = FilterPermissions.hasUsageAccess(context),
            notifications = FilterPermissions.canPostNotifications(context),
            location = FilterPermissions.canReadLocation(context),
            accessibility = FilterPermissions.hasAccessibility(context),
        )
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            // The theme's own top bar, not Material's in a different colour.
            ControlTopBar(
                title = stringResource(page?.labelRes ?: R.string.filter_title),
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
            contentPadding = PaddingValues(bottom = 32.dp),
        ) {
            if (page == null) {
                item(key = "filter-strip") {
                    app.uncomplace.ui.panel.PanelSectionStrip(
                        label = "Filter",
                        strong = true,
                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
                    )
                }
                FilterPage.entries.forEach { entry ->
                    item(key = entry.name) {
                        ControlRow(
                            modifier = Modifier.clickable { page = entry },
                            supporting = {
                                Text(
                                    text = stringResource(entry.descRes),
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            },
                            trailing = {
                                Icon(
                                    painter = painterResource(R.drawable.ic_chevron_right),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            },
                        ) {
                            Text(
                                text = stringResource(entry.labelRes),
                                style = MaterialTheme.typography.bodyLarge,
                            )
                        }
                    }
                }
            } else {
            if (page == FilterPage.FILTER) {
            // The overlay grant is a row further down this same page, with its own explanation.
            // It was also a banner here, so the same permission was offered twice.
            item {
                ControlRow(
                    supporting = {
                        Text(
                            text = statusLine(config, runtime.filterActive, runtime.reason, permissions.overlay),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            checked = config.enabled,
                            onCheckedChange = { on ->
                                store.update { it.copy(enabled = on, manualOverride = false) }
                                if (on) FilterService.start(context) else FilterService.stop(context)
                            },
                        )
                    },
                    headline = { Text(stringResource(R.string.filter_enabled)) },
                )
            }
            item {
                ControlRow(
                    headline = { Text(stringResource(R.string.filter_enabled_note)) },
                    supporting = {
                        Text(
                            text = if (runtime.serviceRunning) {
                                stringResource(R.string.filter_running_yes)
                            } else {
                                stringResource(R.string.filter_running_no)
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                )
            }

            item { FilterSectionHeader(stringResource(R.string.filter_dim)) }
            item {
                ListItem(
                    headlineContent = { Text(stringResource(R.string.filter_dim_shade)) },
                    supportingContent = {
                        Text(
                            text = if (permissions.accessibility) {
                                stringResource(R.string.filter_dim_shade_note)
                            } else {
                                stringResource(R.string.filter_dim_shade_off)
                            },
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailingContent = {
                        Switch(
                            checked = config.dimShade,
                            enabled = permissions.accessibility,
                            onCheckedChange = { on ->
                                store.update { it.copy(dimShade = on) }
                                if (on) FilterService.start(context)
                            },
                        )
                    },
                )
            }
            item {
                ValueSlider(
                    label = stringResource(R.string.filter_dim),
                    value = config.dimPercent.toFloat(),
                    valueRange = FilterConfig.MIN_DIM.toFloat()..FilterConfig.MAX_DIM.toFloat(),
                    steps = 19,
                    valueLabel = "${config.dimPercent}%",
                    onChange = { store.update { current -> current.withDim(it.toInt()) } },
                )
            }
            item {
                Text(
                    text = stringResource(R.string.filter_dim_full_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                ValueSlider(
                    label = stringResource(R.string.filter_temperature),
                    value = config.temperatureK.toFloat(),
                    valueRange = FilterConfig.MIN_KELVIN.toFloat()..FilterConfig.MAX_KELVIN.toFloat(),
                    steps = 22,
                    valueLabel = "${config.temperatureK} K",
                    enabled = !config.redLight,
                    onChange = { store.update { current -> current.withTemperature(it.toInt()) } },
                )
            }
            item {
                Text(
                    text = stringResource(R.string.filter_temperature_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                ControlRow(
                    headline = { Text(stringResource(R.string.filter_red_light)) },
                    supporting = {
                        Text(
                            text = stringResource(R.string.filter_red_light_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            checked = config.redLight,
                            onCheckedChange = { on -> store.update { it.copy(redLight = on) } },
                        )
                    },
                )
            }
            item {
                val tint = ColorTemperature.tintColor(config)
                val swatch = if (config.redLight) tint else ColorTemperature.rgbForKelvin(config.temperatureK)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = String.format(
                            Locale.US,
                            "#%06X",
                            swatch and 0xFFFFFF,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            item { FilterCustomTintSection(store) }

            item { FilterSectionHeader(stringResource(R.string.privacy_title)) }
            item {
                val veil = remember { PrivacyVeilStore(context) }
                var veilConfig by remember { mutableStateOf(veil.config) }
                Column {
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.privacy_toggle)) },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.privacy_toggle_note),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = veilConfig.enabled,
                                onCheckedChange = { on ->
                                    veilConfig = veil.update { it.copy(enabled = on) }
                                    if (on) {
                                        if (Settings.canDrawOverlays(context)) {
                                            PrivacyVeilService.start(context)
                                        } else {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(
                                                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                        Uri.parse("package:" + context.packageName),
                                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                )
                                            }
                                        }
                                    } else {
                                        PrivacyVeilService.stop(context)
                                    }
                                },
                            )
                        },
                    )
                    ValueSlider(
                        label = stringResource(R.string.privacy_angle),
                        value = veilConfig.blockingAngle.toFloat(),
                        valueRange = PrivacyVeil.MIN_ANGLE.toFloat()..PrivacyVeil.MAX_ANGLE.toFloat(),
                        steps = 15,
                        valueLabel = stringResource(R.string.privacy_angle_value, veilConfig.blockingAngle),
                        onChange = { value ->
                            veilConfig = veil.update { it.copy(blockingAngle = value.toInt()) }
                        },
                    )
                    Text(
                        text = stringResource(R.string.privacy_angle_note),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    ValueSlider(
                        label = stringResource(R.string.privacy_opacity),
                        value = veilConfig.opacity * 100f,
                        valueRange = 10f..100f,
                        steps = 0,
                        valueLabel = stringResource(
                            R.string.privacy_opacity_value,
                            (veilConfig.opacity * 100).toInt(),
                        ),
                        onChange = { value ->
                            veilConfig = veil.update { it.copy(opacity = value / 100f) }
                        },
                    )
                    Text(
                        text = stringResource(R.string.privacy_pitch_value, veilConfig.pitchDp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                    var showAutoApps by remember { mutableStateOf(false) }
                    val launchable = remember {
                        val manager = context.packageManager
                        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
                        manager.queryIntentActivities(intent, 0)
                            .map { it.loadLabel(manager).toString() to it.activityInfo.packageName }
                            .filter { it.second != context.packageName }
                            .distinctBy { it.second }
                            .sortedBy { it.first.lowercase() }
                    }
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.privacy_auto_apps)) },
                        supportingContent = {
                            Text(
                                text = when {
                                    !permissions.accessibility ->
                                        stringResource(R.string.privacy_auto_apps_needs_access)
                                    veilConfig.autoApps.isEmpty() ->
                                        stringResource(R.string.privacy_auto_apps_none)
                                    else ->
                                        stringResource(R.string.privacy_auto_apps_count, veilConfig.autoApps.size)
                                },
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = {
                            TextButton(shape = MaterialTheme.shapes.small, onClick = { showAutoApps = true }) {
                                Text(stringResource(R.string.privacy_auto_apps_pick))
                            }
                        },
                    )
                    if (showAutoApps) {
                        ControlDialogFrame(
                            title = null,
                            onDismiss = { showAutoApps = false },
                            confirm = DialogAction(stringResource(R.string.privacy_auto_apps_done)) {
                                showAutoApps = false
                            },
                        ) {
                                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                                    items(launchable) { entry ->
                                        val picked = entry.second in veilConfig.autoApps
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .clickable {
                                                    veilConfig = veil.update { current ->
                                                        current.copy(
                                                            autoApps = if (picked) {
                                                                current.autoApps - entry.second
                                                            } else {
                                                                current.autoApps + entry.second
                                                            },
                                                        )
                                                    }
                                                }
                                                .padding(vertical = 4.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(entry.first, modifier = Modifier.weight(1f))
                                            Switch(checked = picked, onCheckedChange = null)
                                        }
                                    }
                                }
                        }
                    }
                    ListItem(
                        headlineContent = { Text(stringResource(R.string.privacy_grant)) },
                        supportingContent = {
                            Text(
                                text = stringResource(R.string.privacy_overlay_note),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        trailingContent = {
                            Switch(
                                checked = Settings.canDrawOverlays(context),
                                onCheckedChange = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(
                                                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                                                Uri.parse("package:" + context.packageName),
                                            ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                        )
                                    }
                                },
                            )
                        },
                    )
                }
            }

            // Brightness, shake and pocket change how the filter behaves rather than what it looks
            // like, so they sit behind one row instead of lengthening the first read. The privacy
            // display is a mode of its own, asked for by name, so its switch sits above this row
            // where it can be seen rather than behind a bare "+".
            item {
                ControlRow(
                    modifier = Modifier.clickable { showMore = !showMore },
                    trailing = {
                        Text(
                            text = if (showMore) "-" else "+",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    },
                ) {
                    Text(
                        text = stringResource(R.string.filter_more),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                }
            }
            if (showMore) {
            item { FilterSectionHeader(stringResource(R.string.filter_brightness)) }
            item {
                ControlRow(
                    headline = { Text(stringResource(R.string.filter_brightness)) },
                    supporting = {
                        Text(
                            text = stringResource(R.string.filter_brightness_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            checked = config.applyBrightness,
                            onCheckedChange = { on -> store.update { it.copy(applyBrightness = on) } },
                        )
                    },
                )
            }
            if (config.applyBrightness) {
                item {
                    ValueSlider(
                        label = stringResource(R.string.filter_brightness_level),
                        value = config.brightnessLevel.toFloat(),
                        valueRange = FilterConfig.MIN_BRIGHTNESS.toFloat()..FilterConfig.MAX_BRIGHTNESS.toFloat(),
                        steps = 0,
                        valueLabel = "${config.brightnessLevel}/255",
                        onChange = { store.update { current -> current.copy(brightnessLevel = it.toInt()) } },
                    )
                }
                item {
                    Text(
                        text = stringResource(
                            R.string.filter_brightness_now,
                            FilterService.systemBrightnessLabel(context) ?: "-",
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }

            item { FilterSectionHeader(stringResource(R.string.section_behaviour)) }
            item {
                ControlRow(
                    headline = { Text(stringResource(R.string.filter_shake)) },
                    supporting = {
                        Text(
                            text = stringResource(R.string.filter_shake_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            checked = config.shakeToDisable,
                            onCheckedChange = { on -> store.update { it.copy(shakeToDisable = on) } },
                        )
                    },
                )
            }
            item {
                ControlRow(
                    headline = { Text(stringResource(R.string.filter_pocket)) },
                    supporting = {
                        Text(
                            text = stringResource(R.string.filter_pocket_note),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                    trailing = {
                        ControlSwitch(
                            checked = config.pocketMode,
                            onCheckedChange = { on -> store.update { it.copy(pocketMode = on) } },
                        )
                    },
                )
            }

            }

            }

            if (page == FilterPage.PERMISSIONS) { item { FilterPermissionsSection(permissions) } }
            if (page == FilterPage.SCHEDULES) {
                item { FilterSchedulesSection(store, runtime.sunriseMinute, runtime.sunsetMinute) }
            }
            if (page == FilterPage.RULES) { item { FilterRulesSection(store) } }
            if (page == FilterPage.VEIL) {
                item { FilterVeilSection(store, runtime) }
                item { FilterWidgetSection() }
            }
            }

            item { HorizontalDivider() }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

/** The permission state as it was read on the last resume. */
internal data class PermissionState(
    val overlay: Boolean,
    val writeSettings: Boolean,
    val usage: Boolean,
    val notifications: Boolean,
    val location: Boolean,
    val accessibility: Boolean,
)

@Composable
internal fun FilterSectionHeader(text: String) {
    // A section of the filter opens the way every band in the app opens.
    app.uncomplace.ui.panel.PanelSectionStrip(
        label = text,
        strong = true,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp),
    )
}

@Composable
internal fun ValueSlider(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueLabel: String,
    onChange: (Float) -> Unit,
    enabled: Boolean = true,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        ControlSlider(
            value = value,
            onValueChange = onChange,
            valueRange = valueRange,
            steps = steps,
            enabled = enabled,
        )
    }
}

@Composable
private fun statusLine(
    config: FilterConfig,
    active: Boolean,
    reason: FilterReason,
    overlayGranted: Boolean,
): String = when {
    !overlayGranted -> stringResource(R.string.filter_state_no_overlay)
    reason == FilterReason.APP_IGNORE -> stringResource(R.string.filter_state_ignored)
    active -> stringResource(
        R.string.filter_state_active,
        config.dimPercent,
        config.temperatureK,
    )

    config.enabled -> stringResource(R.string.filter_state_waiting)
    else -> stringResource(R.string.filter_state_off)
}

/**
 * The screen filter's five pages. The hub lists them in this order.
 */
internal enum class FilterPage(
    @StringRes val labelRes: Int,
    @StringRes val descRes: Int,
) {
    FILTER(R.string.filter_row, R.string.filter_row_note),
    VEIL(R.string.filter_veil, R.string.filter_veil_note),
    SCHEDULES(R.string.filter_schedules, R.string.filter_schedules_note),
    RULES(R.string.filter_rules, R.string.filter_rules_note),
    PERMISSIONS(R.string.filter_permissions, R.string.filter_permissions_note),
}

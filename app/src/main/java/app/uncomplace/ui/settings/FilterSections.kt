package app.uncomplace.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlErrorMark
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.R
import app.uncomplace.ui.components.ControlSwitch
import app.uncomplace.filter.FilterConfig
import app.uncomplace.filter.FilterPermissions
import app.uncomplace.filter.FilterRuntimeState
import app.uncomplace.filter.FilterWidget
import app.uncomplace.filter.FilterService
import app.uncomplace.filter.FilterStore
import app.uncomplace.filter.TintHex
import app.uncomplace.filter.VeilClock

/**
 * Every permission the filter can need, with its state read from the system and a button that
 * opens the screen which grants it. A permission that is refused costs exactly the one feature
 * that needs it, and the note says which.
 */
@Composable
internal fun FilterPermissionsSection(state: PermissionState) {
    val context = LocalContext.current
    val notificationPrompt = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    val locationPrompt = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }

    Column {
        FilterSectionHeader(stringResource(R.string.filter_permissions))
        Text(
            text = stringResource(R.string.filter_permissions_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        PermissionRow(
            title = stringResource(R.string.filter_perm_overlay),
            note = stringResource(R.string.filter_perm_overlay_note),
            granted = state.overlay,
            onGrant = { context.startActivity(FilterPermissions.overlaySettingsIntent(context)) },
        )
        PermissionRow(
            title = stringResource(R.string.filter_perm_write),
            note = stringResource(R.string.filter_perm_write_note),
            granted = state.writeSettings,
            onGrant = { context.startActivity(FilterPermissions.writeSettingsIntent()) },
        )
        PermissionRow(
            title = stringResource(R.string.filter_perm_usage),
            note = stringResource(R.string.filter_perm_usage_note),
            granted = state.usage,
            onGrant = { context.startActivity(FilterPermissions.usageAccessIntent()) },
        )
        PermissionRow(
            title = stringResource(R.string.filter_perm_notifications),
            note = stringResource(R.string.filter_perm_notifications_note),
            granted = state.notifications,
            onGrant = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    notificationPrompt.launch(Manifest.permission.POST_NOTIFICATIONS)
                } else {
                    context.startActivity(FilterPermissions.notificationSettingsIntent(context))
                }
            },
        )
        PermissionRow(
            title = stringResource(R.string.filter_perm_accessibility),
            note = stringResource(R.string.filter_perm_accessibility_note),
            granted = state.accessibility,
            onGrant = { context.startActivity(FilterPermissions.accessibilitySettingsIntent()) },
        )
        PermissionRow(
            title = stringResource(R.string.filter_perm_location),
            note = stringResource(R.string.filter_perm_location_note),
            granted = state.location,
            onGrant = {
                locationPrompt.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
        )
    }
}

/** The veil: the black screen, the clock on it, the way past it and the button that summons it. */
@Composable
internal fun FilterVeilSection(store: FilterStore, runtime: FilterRuntimeState) {
    val context = LocalContext.current
    val veil = store.config.veil

    Column {
        FilterSectionHeader(stringResource(R.string.filter_veil))
        Text(
            text = stringResource(R.string.filter_veil_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { FilterService.showVeil(context) }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.filter_veil_now),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
        FilterSectionHeader(stringResource(R.string.filter_veil_clock))
        ChipRow(
            options = listOf(
                stringResource(R.string.filter_veil_clock_always) to VeilClock.ALWAYS.name,
                stringResource(R.string.filter_veil_clock_tap) to VeilClock.TAP.name,
                stringResource(R.string.filter_veil_clock_off) to VeilClock.OFF.name,
            ),
            selected = veil.clock.name,
            onSelect = { name ->
                val clock = runCatching { VeilClock.valueOf(name) }.getOrDefault(VeilClock.TAP)
                store.update { it.copy(veil = it.veil.copy(clock = clock)) }
            },
        )
        Text(
            text = stringResource(R.string.filter_veil_clock_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.filter_veil_swipe)) },
            supportingContent = {
                Text(
                    text = stringResource(R.string.filter_veil_swipe_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailingContent = {
                Switch(
                    checked = veil.swipeToUnlock,
                    onCheckedChange = { on ->
                        store.update { it.copy(veil = it.veil.copy(swipeToUnlock = on)) }
                    },
                )
            },
        )
        ControlRow(
            headline = { Text(stringResource(R.string.filter_veil_unlock)) },
            supporting = {
                Text(
                    text = stringResource(R.string.filter_veil_unlock_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailing = {
                ControlSwitch(
                    checked = veil.requireUnlock,
                    onCheckedChange = { on ->
                        store.update { it.copy(veil = it.veil.copy(requireUnlock = on)) }
                    },
                )
            },
        )
        ControlRow(
            headline = { Text(stringResource(R.string.filter_veil_button)) },
            supporting = {
                Text(
                    text = stringResource(R.string.filter_veil_bubble_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailing = {
                ControlSwitch(
                    checked = veil.floatingButton,
                    onCheckedChange = { on ->
                        store.update { it.copy(veil = it.veil.copy(floatingButton = on)) }
                        if (on) FilterService.start(context)
                    },
                )
            },
        )
        ValueSlider(
            label = stringResource(R.string.filter_veil_timer),
            value = veil.sleepTimerMinutes.toFloat(),
            valueRange = 0f..FilterConfig.MAX_SLEEP_TIMER.toFloat(),
            steps = 11,
            valueLabel = pluralStringResource(
                R.plurals.filter_minutes,
                veil.sleepTimerMinutes,
                veil.sleepTimerMinutes,
            ),
            onChange = { minutes ->
                store.update { it.copy(veil = it.veil.copy(sleepTimerMinutes = minutes.toInt())) }
            },
        )
        Text(
            text = stringResource(R.string.filter_veil_timer_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(enabled = veil.sleepTimerMinutes > 0) {
                    FilterService.startSleepTimer(context)
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.filter_veil_timer_start),
                style = MaterialTheme.typography.bodyLarge,
            )
            val endsAt = runtime.sleepTimerEndsAt
            if (endsAt != null) {
                Text(
                    text = " · " + java.text.SimpleDateFormat("HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date(endsAt)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Any tint colour at all, by hex, which is the one thing a colour temperature cannot do.
 *
 * The field takes what people type; the strength slider says how heavily the colour is laid over
 * the screen, because a colour has no equivalent of "6500 K is no tint".
 */
/**
 * The filter's home-screen widget, off until it is asked for.
 *
 * The switch is the whole of the control: the widget's provider is declared disabled, so a launcher
 * offers no Widgets entry for this app until this is switched on, and switching it on is what
 * registers it. See FilterWidget.
 */
@Composable
internal fun FilterWidgetSection() {
    val context = LocalContext.current
    var on by remember { mutableStateOf(FilterWidget.isEnabled(context)) }
    Column {
        FilterSectionHeader(stringResource(R.string.filter_widget))
        Text(
            text = stringResource(R.string.filter_widget_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.filter_widget_switch)) },
            trailingContent = {
                Switch(
                    checked = on,
                    onCheckedChange = { want ->
                        FilterWidget.setEnabled(context, want)
                        on = want
                    },
                )
            },
        )
    }
}

@Composable
internal fun FilterCustomTintSection(store: FilterStore) {
    val config = store.config
    var text by remember { mutableStateOf(config.customTint?.let(TintHex::format) ?: "") }
    var bad by remember { mutableStateOf(false) }
    val applied = config.customTint

    Column {
        FilterSectionHeader(stringResource(R.string.filter_tint_custom))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 4.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                OutlinedTextField(
                    value = text,
                    onValueChange = {
                        text = it
                        bad = false
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    isError = bad,
                    label = { Text(stringResource(R.string.filter_tint_hex)) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Ascii),
                )
                // The mark, not a colour, and always with the sentence under it: a comb on its own
                // is decoration, and the words are what tell a person what to fix.
                ControlErrorMark(visible = bad)
                if (bad) {
                    Text(
                        text = "Not a colour. Six digits after the #, like #BCB0A0.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
            TextButton(shape = MaterialTheme.shapes.small, onClick = {
                    val colour = TintHex.parse(text)
                    if (colour == null) {
                        bad = true
                    } else {
                        store.update { it.withCustomTint(colour) }
                    }
                },
            ) { Text(stringResource(R.string.filter_tint_set)) }
            if (applied != null) {
                TextButton(shape = MaterialTheme.shapes.small, onClick = {
                    text = ""
                    store.update { it.withCustomTint(null) }
                }) { Text(stringResource(R.string.filter_tint_clear)) }
            }
        }
        if (bad) {
            Text(
                text = stringResource(R.string.filter_tint_bad),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
        Text(
            text = stringResource(R.string.filter_tint_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (applied != null) {
            ValueSlider(
                label = stringResource(R.string.filter_tint_strength),
                value = config.tintPercent.toFloat(),
                valueRange = FilterConfig.MIN_TINT.toFloat()..FilterConfig.MAX_TINT.toFloat(),
                steps = 9,
                valueLabel = "${config.tintPercent}%",
                onChange = { percent -> store.update { it.copy(tintPercent = percent.toInt()) } },
            )
        }
    }
}

package app.uncomplace.ui.settings

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.filter.FilterConfig
import app.uncomplace.filter.FilterPermissions
import app.uncomplace.filter.FilterRuntimeState
import app.uncomplace.filter.FilterService
import app.uncomplace.filter.FilterStore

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
            title = stringResource(R.string.filter_perm_location),
            note = stringResource(R.string.filter_perm_location_note),
            granted = state.location,
            onGrant = {
                locationPrompt.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
            },
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    note: String,
    granted: Boolean,
    onGrant: () -> Unit,
) {
    // The whole row is the target, with a ripple and a real touch height. Before this, only the
    // trailing button could be tapped, so a row that looked like a row did nothing.
    ListItem(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onGrant),
        headlineContent = { Text(title) },
        supportingContent = {
            Text(text = note, style = MaterialTheme.typography.bodySmall)
        },
        trailingContent = {
            // Every row states its state, in the same place. An empty space is not a state: the
            // list has to be readable at a glance.
            Text(
                text = if (granted) {
                    stringResource(R.string.filter_granted)
                } else {
                    stringResource(R.string.filter_not_granted)
                },
                style = MaterialTheme.typography.labelLarge,
                color = if (granted) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
        },
    )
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
        ListItem(
            headlineContent = { Text(stringResource(R.string.filter_veil_clock)) },
            trailingContent = {
                Switch(
                    checked = veil.showClock,
                    onCheckedChange = { on ->
                        store.update { it.copy(veil = it.veil.copy(showClock = on)) }
                    },
                )
            },
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.filter_veil_unlock)) },
            supportingContent = {
                Text(
                    text = stringResource(R.string.filter_veil_unlock_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailingContent = {
                Switch(
                    checked = veil.requireUnlock,
                    onCheckedChange = { on ->
                        store.update { it.copy(veil = it.veil.copy(requireUnlock = on)) }
                    },
                )
            },
        )
        ListItem(
            headlineContent = { Text(stringResource(R.string.filter_veil_button)) },
            supportingContent = {
                Text(
                    text = stringResource(R.string.filter_veil_button_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailingContent = {
                Switch(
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
            valueLabel = stringResource(R.string.filter_minutes, veil.sleepTimerMinutes),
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

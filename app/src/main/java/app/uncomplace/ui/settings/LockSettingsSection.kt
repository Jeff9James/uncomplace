package app.uncomplace.ui.settings

import app.uncomplace.ui.components.ControlSlider
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.panel.PanelSectionStrip
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.permissions.Access
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.ui.components.ControlSwitch
import app.uncomplace.lock.AccentSource
import app.uncomplace.lock.LockTabShape
import app.uncomplace.lock.WallpaperAccent
import app.uncomplace.lock.HiddenPart
import app.uncomplace.lock.LockNotifications
import app.uncomplace.lock.LockPage
import app.uncomplace.lock.LockPanelActivity
import app.uncomplace.lock.LockSettingsStore
import app.uncomplace.lock.LockTab
import app.uncomplace.lock.TabEdge
import app.uncomplace.lock.hasNotificationAccess

/**
 * The lock screen's own settings.
 *
 * Each row states the thing it changes and what the phone currently reports, so the page never
 * claims the panel is working when the service it needs is not enabled. The two switches that
 * matter most (the tab, and the accessibility service behind it) are separate on purpose: one is
 * this app's choice, the other is the phone's.
 */
@Composable
fun LockScreenSettings() {
    val context = LocalContext.current
    val settings = remember { LockSettingsStore(context) }
    // Re-queried on every resume and on focus gain, so a grant made in the system settings app
    // shows here the moment the user comes back.
    // A photo, read once, reduced to one colour and written to the accent.
    val photoPick = androidx.activity.compose.rememberLauncherForActivityResult(
        androidx.activity.result.contract.ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            WallpaperAccent.fromPhoto(context, uri)?.let { colour ->
                settings.updateAccentSource(AccentSource.PHOTO, colour)
            }
        }
    }
    val accessibilityOn = rememberAccessGranted(Access.ACCESSIBILITY)
    val notificationsOn = rememberAccessGranted(Access.NOTIFICATIONS)

    Column(modifier = Modifier.fillMaxWidth()) {
        // The two grants are offered once, as the rows below with their own explanations. They
        // were also offered as banners at the top of the same page, so the same permission was on
        // screen twice with two Allow buttons, and only one of them explained anything.
        ControlRow(
            supporting = {
                Text(
                    text = stringResource(R.string.lock_tab_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailing = {
                ControlSwitch(
                    checked = settings.tabEnabled,
                    onCheckedChange = settings::updateTabEnabled,
                )
            },
        ) {
            Text(
                text = stringResource(R.string.lock_tab),
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        PermissionRow(
            title = stringResource(R.string.lock_accessibility),
            note = stringResource(R.string.lock_accessibility_row_note),
            granted = accessibilityOn,
            onGrant = {
                runCatching {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
            },
        )

        PermissionRow(
            title = stringResource(R.string.lock_notifications),
            note = stringResource(R.string.lock_notifications_row_note),
            granted = notificationsOn,
            onGrant = {
                runCatching {
                    context.startActivity(
                        Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS"),
                    )
                }
            },
        )

        TextButton(shape = MaterialTheme.shapes.small, onClick = {
                runCatching { context.startActivity(Intent(context, LockPanelActivity::class.java)) }
            },
            modifier = Modifier.padding(horizontal = 8.dp),
        ) {
            Text(stringResource(R.string.lock_preview))
        }

        Label(stringResource(R.string.lock_pages), stringResource(R.string.lock_pages_note))
        ChipRow(
            options = LockPage.entries.map { page -> page.name to pageName(page) },
            selected = "",
            onSelect = {},
            multiSelected = settings.pages.map { it.name }.toSet(),
            onToggle = { id ->
                LockPage.entries.firstOrNull { it.name == id }?.let { settings.togglePage(it) }
            },
        )

        Label(stringResource(R.string.lock_tab_edge), stringResource(R.string.lock_tab_edge_note))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            TabEdge.entries.forEach { edge ->
                ControlChip(
                label = edge.name.lowercase().replaceFirstChar { it.uppercase() },
                selected = settings.tabEdge == edge,
                onClick = { settings.updateTabEdge(edge) },
            )
            }
        }

        SliderRow(
            label = stringResource(R.string.lock_tab_thickness),
            note = stringResource(R.string.lock_tab_thickness_note),
            value = settings.tabThicknessDp,
            range = LockSettingsStore.MIN_TAB_THICKNESS..LockSettingsStore.MAX_TAB_THICKNESS,
            valueText = "${settings.tabThicknessDp} dp",
            onChange = settings::updateTabThicknessDp,
        )
        SliderRow(
            label = stringResource(R.string.lock_tab_length),
            note = stringResource(R.string.lock_tab_length_note),
            value = settings.tabLengthDp,
            range = LockSettingsStore.MIN_TAB_LENGTH..LockSettingsStore.MAX_TAB_LENGTH,
            valueText = "${settings.tabLengthDp} dp",
            onChange = settings::updateTabLengthDp,
        )

        Label("Tab shape", "A bar, a rounded bar, or a pill at the end of it.")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            LockTabShape.entries.forEach { shape ->
                ControlChip(
                    label = shape.label,
                    selected = settings.tabShape == shape,
                    onClick = { settings.updateTabShape(shape) },
                )
            }
        }

        Label(stringResource(R.string.lock_accent), stringResource(R.string.lock_accent_note))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            AccentSource.entries.forEach { source ->
                ControlChip(
                    label = source.label,
                    selected = settings.accentSource == source,
                    onClick = {
                        when (source) {
                            // The picked colour is the one already on screen; choosing it again
                            // must not throw it away.
                            AccentSource.FIXED -> settings.updateAccentSource(source)
                            AccentSource.WALLPAPER -> settings.updateAccentSource(
                                source,
                                WallpaperAccent.colour(context),
                            )
                            AccentSource.PHOTO -> photoPick.launch(arrayOf("image/*"))
                        }
                    },
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Swatch(
                color = Color.Unspecified,
                selected = settings.accentArgb == 0,
                label = stringResource(R.string.lock_accent_theme),
                onClick = { settings.updateAccentArgb(0) },
            )
            ACCENTS.forEach { accent ->
                Swatch(
                    color = Color(accent),
                    selected = settings.accentArgb == accent,
                    label = null,
                    onClick = { settings.updateAccentArgb(accent) },
                )
            }
        }

        ControlRow(
            supporting = {
                Text(
                    text = "On the calendar page, show the event's title with its time, or the " +
                        "time alone.",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailing = {
                ControlSwitch(
                    checked = settings.calendarTimeOnly,
                    onCheckedChange = settings::updateCalendarTimeOnly,
                )
            },
        ) {
            Text("Calendar shows time only", style = MaterialTheme.typography.bodyLarge)
        }

        ControlRow(
            supporting = {
                Text(
                    text = stringResource(R.string.lock_group_by_person_note),
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            trailing = {
                ControlSwitch(
                    checked = settings.groupByPerson,
                    onCheckedChange = settings::updateGroupByPerson,
                )
            },
        ) {
            Text(
                text = stringResource(R.string.lock_group_by_person),
                style = MaterialTheme.typography.bodyLarge,
            )
        }

        SliderRow(
            label = stringResource(R.string.lock_retention),
            note = stringResource(R.string.lock_retention_note),
            value = settings.retentionDays,
            range = LockSettingsStore.MIN_RETENTION..LockSettingsStore.MAX_RETENTION,
            valueText = "${settings.retentionDays} days",
            onChange = settings::updateRetentionDays,
        )

        // What is visible before the phone is unlocked, app by app. Only apps that have posted a
        // notification since the listener was bound appear here, because those are the only ones
        // there is anything to decide about.
        val packages = remember(LockNotifications.live) {
            LockNotifications.live.map { it.packageName to it.appLabel }.distinct()
                .sortedBy { it.second.lowercase() }
        }
        if (packages.isNotEmpty()) {
            Label(stringResource(R.string.lock_privacy), stringResource(R.string.lock_privacy_note))
            packages.forEach { (packageName, label) ->
                PrivacyRow(
                    packageName = packageName,
                    label = label,
                    settings = settings,
                )
            }
        }
    }
}

@Composable
private fun PrivacyRow(
    packageName: String,
    label: String,
    settings: LockSettingsStore,
) {
    var expanded by remember { mutableStateOf(false) }
    Column {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded }
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(label, modifier = Modifier.weight(1f))
            Text(
                text = if (settings.excludedApps.contains(packageName)) {
                    stringResource(R.string.lock_hidden_app)
                } else {
                    stringResource(R.string.lock_visible_app)
                },
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                ControlChip(
                label = stringResource(R.string.lock_hide_app),
                selected = settings.excludedApps.contains(packageName),
                onClick = { settings.toggleExcluded(packageName) },
            )
                HiddenPart.entries.forEach { part ->
                    ControlChip(
                        label = part.name.lowercase(),
                        selected = settings.isHidden(packageName, part),
                        onClick = { settings.toggleHiddenPart(packageName, part) },
                    )
                }
            }
        }
    }
}

/**
 * A control's name with the one line that says what it changes. Every label on this page carries
 * one, so a control is never a bare word the user has to guess at.
 */
@Composable
private fun Label(text: String, note: String) {
    // A section of the lock page opens the way every other band in the app opens: a bracketed
    // strip with the label in the panel's voice, and the note under it in the second ink.
    Column(modifier = Modifier.padding(horizontal = 4.dp, vertical = 6.dp)) {
        PanelSectionStrip(label = text, strong = true)
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 8.dp, end = 8.dp, top = 4.dp),
        )
    }
}

@Composable
private fun SliderRow(
    label: String,
    note: String,
    value: Int,
    range: IntRange,
    valueText: String,
    onChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Text(
            text = note,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        ControlSlider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = range.first.toFloat()..range.last.toFloat(),
        )
    }
}

@Composable
private fun Swatch(
    color: Color,
    selected: Boolean,
    label: String?,
    onClick: () -> Unit,
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        // The selection is a ring around the swatch itself, so the answer to "which accent" is
        // on the colour rather than on a dot underneath it.
        Box(
            modifier = Modifier
                .size(44.dp)
                .then(
                    if (selected) {
                        Modifier.border(
                            width = 2.dp,
                            color = MaterialTheme.colorScheme.onSurface,
                            shape = CircleShape,
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(6.dp)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(32.dp)
                    .background(
                        color = if (color == Color.Unspecified) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            color
                        },
                        shape = CircleShape,
                    ),
            )
        }
        if (label != null) {
            Text(label, style = MaterialTheme.typography.labelSmall)
        }
    }
}

private fun pageName(page: LockPage): String = when (page) {
    LockPage.WIDGETS -> "Widgets"
    LockPage.NOTIFICATIONS -> "Notifications"
    LockPage.CONTROLS -> "Controls"
    LockPage.NOTES -> "Notes"
    LockPage.CALENDAR -> "Calendar"
    LockPage.STATUS -> "Status"
}

/** The accents offered without a colour picker; the first entry is the theme's own accent. */
private val ACCENTS = listOf(
    0xFFB9A7FF.toInt(),
    0xFFFFB4AB.toInt(),
    0xFF9BD9A0.toInt(),
    0xFFFFD08A.toInt(),
    0xFF8FC9FF.toInt(),
)

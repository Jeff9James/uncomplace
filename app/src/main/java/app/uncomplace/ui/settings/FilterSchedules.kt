package app.uncomplace.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlDialogButton
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.R
import app.uncomplace.ui.components.ControlSwitch
import app.uncomplace.filter.FilterConfig
import app.uncomplace.filter.FilterSchedule
import app.uncomplace.filter.FilterService
import app.uncomplace.filter.FilterStore
import app.uncomplace.filter.ScheduleEngine
import app.uncomplace.filter.ScheduleKind
import java.time.DayOfWeek
import java.util.UUID

/**
 * Schedules: clock windows and sun windows, each with its own days.
 *
 * The sun times shown are the ones the engine will use, computed from the phone's last known
 * position. With no position there are no sun times, and the row says so instead of guessing.
 */
@Composable
internal fun FilterSchedulesSection(
    store: FilterStore,
    sunriseMinute: Int?,
    sunsetMinute: Int?,
) {
    val schedules = store.config.schedules
    var editing by remember { mutableStateOf<FilterSchedule?>(null) }

    Column {
        FilterSectionHeader(stringResource(R.string.filter_schedules))
        Text(
            text = stringResource(R.string.filter_schedules_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        if (sunriseMinute != null && sunsetMinute != null) {
            Text(
                text = stringResource(
                    R.string.filter_schedule_sun_note,
                    FilterService.clockLabel(sunriseMinute).orEmpty(),
                    FilterService.clockLabel(sunsetMinute).orEmpty(),
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
        }

        schedules.forEach { schedule ->
            ControlRow(
                modifier = Modifier.clickable { editing = schedule },
                headline = {
                    Text(
                        text = windowLabel(schedule, sunriseMinute, sunsetMinute),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                },
                supporting = {
                    Text(
                        text = daysLabel(schedule.days),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailing = {
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        ControlSwitch(
                            checked = schedule.enabled,
                            onCheckedChange = { on ->
                                store.update { config ->
                                    config.copy(
                                        schedules = config.schedules.map {
                                            if (it.id == schedule.id) it.copy(enabled = on) else it
                                        },
                                    )
                                }
                            },
                        )
                        IconButton(
                            onClick = {
                                store.update { config ->
                                    config.copy(schedules = config.schedules.filterNot {
                                        it.id == schedule.id
                                    })
                                }
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.filter_delete),
                            )
                        }
                    }
                },
            )
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    editing = FilterSchedule(id = UUID.randomUUID().toString())
                }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.filter_add_schedule),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }

    val draft = editing
    if (draft != null) {
        ScheduleEditorDialog(
            initial = draft,
            sunriseMinute = sunriseMinute,
            sunsetMinute = sunsetMinute,
            onSave = { saved ->
                store.update { config ->
                    val exists = config.schedules.any { it.id == saved.id }
                    config.copy(
                        schedules = if (exists) {
                            config.schedules.map { if (it.id == saved.id) saved else it }
                        } else {
                            config.schedules + saved
                        },
                    )
                }
                editing = null
            },
            onDelete = {
                store.update { config ->
                    config.copy(schedules = config.schedules.filterNot { it.id == draft.id })
                }
                editing = null
            },
            onDismiss = { editing = null },
        )
    }
}

@Composable
private fun ScheduleEditorDialog(
    initial: FilterSchedule,
    sunriseMinute: Int?,
    sunsetMinute: Int?,
    onSave: (FilterSchedule) -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
) {
    var draft by remember(initial.id) { mutableStateOf(initial) }

    ControlDialogFrame(
        onDismiss = onDismiss,
        title = stringResource(R.string.filter_schedules),
        confirmSlot = {
            ControlDialogButton(onClick = { onSave(draft) }) {
                Text(stringResource(R.string.filter_done))
            }
        },
        dismissSlot = {
            ControlDialogButton(onClick = onDismiss) {
                Text(stringResource(R.string.filter_cancel))
            }
        },
        content = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ControlChip(
                label = stringResource(R.string.filter_schedule_clock),
                selected = draft.kind == ScheduleKind.CLOCK,
                onClick = { draft = draft.copy(kind = ScheduleKind.CLOCK) },
            )
                    ControlChip(
                label = stringResource(R.string.filter_schedule_sun),
                selected = draft.kind == ScheduleKind.SUN,
                onClick = { draft = draft.copy(kind = ScheduleKind.SUN) },
            )
                }

                if (draft.kind == ScheduleKind.CLOCK) {
                    ValueSlider(
                        label = stringResource(R.string.filter_schedule_start),
                        value = (draft.startMinute / 60).toFloat(),
                        valueRange = 0f..23f,
                        steps = 22,
                        valueLabel = FilterService.clockLabel(draft.startMinute).orEmpty(),
                        onChange = { hour ->
                            draft = draft.copy(
                                startMinute = hour.toInt() * 60 + draft.startMinute % 60,
                            )
                        },
                    )
                    ValueSlider(
                        label = stringResource(R.string.filter_hour),
                        value = (draft.startMinute % 60).toFloat(),
                        valueRange = 0f..55f,
                        steps = 10,
                        valueLabel = FilterService.clockLabel(draft.startMinute).orEmpty(),
                        onChange = { minute ->
                            draft = draft.copy(
                                startMinute = draft.startMinute / 60 * 60 + minute.toInt() / 5 * 5,
                            )
                        },
                    )
                    ValueSlider(
                        label = stringResource(R.string.filter_schedule_end),
                        value = (draft.endMinute / 60).toFloat(),
                        valueRange = 0f..23f,
                        steps = 22,
                        valueLabel = FilterService.clockLabel(draft.endMinute).orEmpty(),
                        onChange = { hour ->
                            draft = draft.copy(
                                endMinute = hour.toInt() * 60 + draft.endMinute % 60,
                            )
                        },
                    )
                    ValueSlider(
                        label = stringResource(R.string.filter_minute),
                        value = (draft.endMinute % 60).toFloat(),
                        valueRange = 0f..55f,
                        steps = 10,
                        valueLabel = FilterService.clockLabel(draft.endMinute).orEmpty(),
                        onChange = { minute ->
                            draft = draft.copy(
                                endMinute = draft.endMinute / 60 * 60 + minute.toInt() / 5 * 5,
                            )
                        },
                    )
                } else {
                    if (sunriseMinute == null || sunsetMinute == null) {
                        Text(
                            text = stringResource(R.string.filter_schedule_sun_unknown),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    ValueSlider(
                        label = stringResource(R.string.filter_schedule_start),
                        value = draft.startMinute.toFloat(),
                        valueRange = -120f..120f,
                        steps = 15,
                        valueLabel = offsetLabel(draft.startMinute),
                        onChange = { offset ->
                            draft = draft.copy(startMinute = (offset / 15).toInt() * 15)
                        },
                    )
                    ValueSlider(
                        label = stringResource(R.string.filter_schedule_end),
                        value = draft.endMinute.toFloat(),
                        valueRange = -120f..120f,
                        steps = 15,
                        valueLabel = offsetLabel(draft.endMinute),
                        onChange = { offset ->
                            draft = draft.copy(endMinute = (offset / 15).toInt() * 15)
                        },
                    )
                }

                Text(
                    text = windowLabel(draft, sunriseMinute, sunsetMinute),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(top = 8.dp),
                )

                Text(
                    text = stringResource(R.string.filter_schedule_days),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(top = 12.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    DayOfWeek.entries.forEach { day ->
                        val bit = 1 shl (day.value - 1)
                        ControlChip(
                label = day.name.take(1),
                selected = (draft.days and bit) != 0,
                onClick = {
                                val days = if ((draft.days and bit) != 0) {
                                    draft.days and bit.inv()
                                } else {
                                    draft.days or bit
                                }
                                draft = draft.copy(days = days and FilterConfig.EVERY_DAY)
                            },
            )
                    }
                }

                ControlDialogButton(onClick = onDelete) {
                    Text(stringResource(R.string.filter_delete))
                }
            }
        },
    )
}

private fun windowLabel(
    schedule: FilterSchedule,
    sunriseMinute: Int?,
    sunsetMinute: Int?,
): String {
    val start = ScheduleEngine.startMinute(schedule, sunOf(sunriseMinute, sunsetMinute))
    val end = ScheduleEngine.endMinute(schedule, sunOf(sunriseMinute, sunsetMinute))
    val kindLabel = if (schedule.kind == ScheduleKind.SUN) {
        "sun"
    } else {
        "clock"
    }
    if (start == null || end == null) return kindLabel
    return "$kindLabel ${FilterService.clockLabel(start)} to ${FilterService.clockLabel(end)}"
}

private fun offsetLabel(minutes: Int): String = when {
    minutes == 0 -> "at the sun"
    minutes < 0 -> "${-minutes} min before"
    else -> "$minutes min after"
}

private fun daysLabel(days: Int): String {
    if (days == FilterConfig.EVERY_DAY) return "Every day"
    if (days == FilterConfig.WEEKDAYS) return "Weekdays"
    if (days == 0) return "No days"
    return DayOfWeek.entries
        .filter { ScheduleEngine.dayEnabled(days, it) }
        .joinToString(" ") { it.name.take(3) }
}

private fun sunOf(sunriseMinute: Int?, sunsetMinute: Int?) =
    if (sunriseMinute == null || sunsetMinute == null) {
        null
    } else {
        app.uncomplace.filter.SunTimes(sunriseMinute, sunsetMinute)
    }

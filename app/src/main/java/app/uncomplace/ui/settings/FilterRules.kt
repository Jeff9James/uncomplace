package app.uncomplace.ui.settings

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlDialogButton
import app.uncomplace.ui.components.ControlDialogFrame
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.LauncherRepository
import app.uncomplace.filter.AppRule
import app.uncomplace.filter.FilterStore
import app.uncomplace.filter.RuleMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Per-app rules: an app that lifts the filter while it is in front, or one that forces it on.
 *
 * The rules are only acted on when usage access is granted, because that is the only way an app
 * can learn which package is in front. Without it the list still saves, and does nothing.
 */
@Composable
internal fun FilterRulesSection(store: FilterStore) {
    val context = LocalContext.current
    var picking by remember { mutableStateOf(false) }
    val rules = store.config.rules

    Column {
        FilterSectionHeader(stringResource(R.string.filter_rules))
        Text(
            text = stringResource(R.string.filter_rules_note),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 16.dp),
        )

        rules.forEach { rule ->
            ControlRow(
                headline = { Text(labelFor(context, rule.packageName)) },
                supporting = {
                    Text(
                        text = stringResource(
                            R.string.filter_rule_values,
                            rule.dimPercent,
                            rule.temperatureK,
                        ),
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
                trailing = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        ControlDialogButton(
                            onClick = {
                                store.update { config ->
                                    config.copy(
                                        rules = config.rules.map {
                                            if (it.packageName == rule.packageName) {
                                                it.copy(
                                                    mode = if (it.mode == RuleMode.IGNORE) {
                                                        RuleMode.FORCE
                                                    } else {
                                                        RuleMode.IGNORE
                                                    },
                                                )
                                            } else {
                                                it
                                            }
                                        },
                                    )
                                }
                            },
                        ) {
                            Text(
                                text = if (rule.mode == RuleMode.IGNORE) {
                                    stringResource(R.string.filter_rule_ignore)
                                } else {
                                    stringResource(R.string.filter_rule_force)
                                },
                            )
                        }
                        IconButton(
                            onClick = {
                                store.update { config ->
                                    config.copy(
                                        rules = config.rules.filterNot {
                                            it.packageName == rule.packageName
                                        },
                                    )
                                }
                            },
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_delete),
                                contentDescription = stringResource(R.string.filter_remove),
                            )
                        }
                    }
                },
            )
        }

        Row(
            modifier = Modifier
                .clickable { picking = true }
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(
                text = stringResource(R.string.filter_add_rule),
                style = MaterialTheme.typography.bodyLarge,
            )
        }
    }

    if (picking) {
        AppPickerDialog(
            already = rules.map { it.packageName }.toSet(),
            onPick = { packageName ->
                store.update { config ->
                    config.copy(
                        rules = config.rules + AppRule(
                            packageName = packageName,
                            mode = RuleMode.IGNORE,
                            dimPercent = config.dimPercent,
                            temperatureK = config.temperatureK,
                        ),
                    )
                }
                picking = false
            },
            onDismiss = { picking = false },
        )
    }
}

@Composable
private fun AppPickerDialog(
    already: Set<String>,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    var apps by remember { mutableStateOf<List<InstalledApp>>(emptyList()) }

    LaunchedEffect(Unit) {
        apps = withContext(Dispatchers.IO) {
            runCatching { LauncherRepository(context).loadApps() }.getOrDefault(emptyList())
        }
    }

    ControlDialogFrame(
        onDismiss = onDismiss,
        title = stringResource(R.string.filter_pick_app),
        confirmSlot = {
            ControlDialogButton(onClick = onDismiss) {
                Text(stringResource(R.string.filter_cancel))
            }
        },
        content = {
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(apps.filterNot { it.packageName in already }.distinctBy { it.packageName }) { app ->
                    ControlRow(
                        modifier = Modifier.clickable { onPick(app.packageName) },
                        headline = { Text(app.label) },
                        leading = {
                            Image(
                                bitmap = app.icon,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp),
                            )
                        },
                    )
                }
            }
        },
    )
}

private fun labelFor(context: android.content.Context, packageName: String): String =
    runCatching {
        val info = context.packageManager.getApplicationInfo(packageName, 0)
        context.packageManager.getApplicationLabel(info).toString()
    }.getOrDefault(packageName)

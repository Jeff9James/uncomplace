package app.uncomplace.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R

/**
 * One permission, as a row the user can actually hit.
 *
 * The whole row is the target, with a ripple and a real touch height: before this, only the
 * trailing button could be tapped, so a row that looked like a row did nothing. The row always
 * states its own state in the same place, because an empty space is not a state. Tapping it opens
 * whatever mechanism grants that permission, whether or not it is already granted.
 *
 * This is the second of the two shared permission components. The first is [PermissionBanner],
 * which says a feature cannot work yet; this one says which permission, and what its state is.
 */
@Composable
fun PermissionRow(
    title: String,
    note: String,
    granted: Boolean,
    onGrant: () -> Unit,
) {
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

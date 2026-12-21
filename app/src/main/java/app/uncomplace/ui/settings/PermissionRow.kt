package app.uncomplace.ui.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.res.painterResource
import app.uncomplace.R
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp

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
            if (granted) {
                // Granted is a state, not an action: the accent, and a check, and nothing to tap.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = stringResource(R.string.filter_granted),
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            } else {
                // A row that can be tapped has to look like it can be tapped. The whole row stays
                // the target; this button is the visible half of the same action.
                TextButton(onClick = onGrant) {
                    Text(stringResource(R.string.permission_banner_action))
                }
            }
        },
    )
}

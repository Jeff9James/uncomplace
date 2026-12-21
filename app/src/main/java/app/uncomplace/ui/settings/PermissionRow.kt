package app.uncomplace.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.uncomplace.R
import app.uncomplace.ui.components.ControlPermissionRow

/**
 * One permission, as a row the user can actually hit.
 *
 * The whole row is the target: before this, only the trailing button could be tapped, so a row
 * that looked like a row did nothing. The row always states its own state in the same place,
 * because an empty space is not a state. Tapping it opens whatever mechanism grants that
 * permission, whether or not it is already granted.
 *
 * The drawing belongs to the theme, through [ControlPermissionRow]: this row is on three pages,
 * and a Material row in the middle of a themed page is the seam a person notices first.
 */
@Composable
fun PermissionRow(
    title: String,
    note: String,
    granted: Boolean,
    onGrant: () -> Unit,
    modifier: Modifier = Modifier,
) {
    ControlPermissionRow(
        title = title,
        note = note,
        granted = granted,
        grantedLabel = stringResource(R.string.filter_granted),
        notGrantedLabel = stringResource(R.string.filter_not_granted),
        onGrant = onGrant,
        modifier = modifier,
    )
}

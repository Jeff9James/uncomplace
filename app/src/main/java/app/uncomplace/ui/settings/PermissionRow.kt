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
 * that looked like a row did nothing. While the permission is not granted the row carries the
 * Allow; once it is granted the Allow goes and the state carries the accent and a tick, because a
 * state is not an action.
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
        actionLabel = stringResource(R.string.permission_banner_action),
        onGrant = onGrant,
        modifier = modifier,
    )
}

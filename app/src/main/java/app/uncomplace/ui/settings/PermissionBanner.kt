package app.uncomplace.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.permissions.Access

/**
 * The banner a feature's settings page carries while the permission that feature needs is missing.
 *
 * He asked for this on the pie page in his own words: name the permission the feature cannot work
 * without, and carry the grant action, every time the page opens, until it is granted. One
 * component for every page, driven by the feature's own [Access] and its own sentence, so a page
 * cannot show a feature as working while the system has refused it the thing it needs.
 *
 * It renders nothing at all when the permission is granted.
 */
@Composable
fun PermissionBanner(
    access: Access,
    feature: String,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    if (access.isGranted(context)) return

    Surface(
        modifier = modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
        color = MaterialTheme.colorScheme.errorContainer,
        shape = MaterialTheme.shapes.medium,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = stringResource(access.titleRes()),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    text = stringResource(R.string.permission_banner_body, feature),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
            Button(onClick = { runCatching { context.startActivity(access.grantIntent(context)) } }) {
                Text(stringResource(R.string.permission_banner_action))
            }
        }
    }
}

private fun Access.titleRes(): Int = when (this) {
    Access.OVERLAY -> R.string.permission_overlay_title
    Access.NOTIFICATIONS -> R.string.permission_notifications_title
    Access.ACCESSIBILITY -> R.string.permission_accessibility_title
}

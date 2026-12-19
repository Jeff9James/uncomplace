package app.uncomplace.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.data.InstalledApp

/**
 * What a long press on an app opens: the app itself, and the two system actions a launcher
 * is allowed to offer without owning the app.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppActionsSheet(
    app: InstalledApp,
    onDismiss: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onUninstall: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            ListItem(
                leadingContent = {
                    Image(
                        bitmap = app.icon,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                    )
                },
                supportingContent = {
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                },
            ) {
                Text(app.label, style = MaterialTheme.typography.titleMedium)
            }
            HorizontalDivider()
            ListItem(
                onClick = onOpenAppInfo,
                leadingContent = {
                    Icon(painter = painterResource(R.drawable.ic_info), contentDescription = null)
                },
            ) {
                Text(stringResource(R.string.app_info))
            }
            if (!app.isSystemApp) {
                ListItem(
                    onClick = onUninstall,
                    leadingContent = {
                        Icon(painter = painterResource(R.drawable.ic_delete), contentDescription = null)
                    },
                ) {
                    Text(stringResource(R.string.uninstall))
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

package app.uncomplace.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.data.InstalledApp

/**
 * What "Change icon" opens: three ways to put a different picture on one app.
 *
 * Nova, Lawnchair and Niagara all have this, and the three answers they give are the three here:
 * a picture of your own, the theme's own version of the app's icon, and the way back. Nothing is
 * downloaded and nothing is bought; the picture is the person's own file, and the theme's version
 * is drawn by the launcher from the icon the app already ships.
 */
@Composable
fun IconPickerSheet(
    app: InstalledApp,
    hasOverride: Boolean,
    onDismiss: () -> Unit,
    onChooseImage: () -> Unit,
    onUseTheme: () -> Unit,
    onReset: () -> Unit,
) {
    ControlSheet(onDismiss = onDismiss) {
        Column(modifier = Modifier.fillMaxWidth().navigationBarsPadding()) {
            ControlRow(
                supporting = {
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                },
            ) {
                Text(
                    text = "Icon for " + app.label,
                    style = MaterialTheme.typography.titleLarge,
                )
            }
            HorizontalDivider()
            ControlRow(
                onClick = onChooseImage,
                leading = {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                    )
                },
                supporting = {
                    Text(
                        "A picture of your own, from your photos or files.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
            ) {
                Text("Choose an image")
            }
            ControlRow(
                onClick = onUseTheme,
                leading = {
                    Icon(
                        painter = painterResource(R.drawable.ic_check),
                        contentDescription = null,
                    )
                },
                supporting = {
                    Text(
                        "The app's own icon, drawn in this theme and kept if you change themes.",
                        style = MaterialTheme.typography.bodySmall,
                    )
                },
            ) {
                Text("Use this theme's version")
            }
            if (hasOverride) {
                ControlRow(
                    onClick = onReset,
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                        )
                    },
                    supporting = {
                        Text(
                            "Back to the icon the app ships with.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    },
                ) {
                    Text("Reset to the app's icon")
                }
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

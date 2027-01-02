package app.uncomplace.ui.components

import app.uncomplace.ui.panel.PanelSectionStrip

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlSheet
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.R
import app.uncomplace.data.InstalledApp
import app.uncomplace.ui.widgets.WidgetOffer

/**
 * What a long press on an app opens: the app, the actions a launcher can take on it, and the
 * widgets it offers.
 *
 * The tab row is the one his Samsung launcher shows above these actions; there is a single tab
 * for now, and it names the surface the actions apply to rather than pretending there are more.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppActionsSheet(
    app: InstalledApp,
    hasWidgets: Boolean,
    onDismiss: () -> Unit,
    onSelect: () -> Unit,
    onOpenAppInfo: () -> Unit,
    onUninstall: () -> Unit,
    onWidgets: () -> Unit,
    onChangeIcon: () -> Unit,
) {
    // The launcher's own icon is not an app like the others. Uninstalling it from its own sheet
    // would remove the launcher the sheet is drawn on, and its widget list is our own widgets,
    // which the launcher already offers where widgets belong. Every other app keeps both rows.
    val ownPackage = LocalContext.current.packageName
    val own = app.packageName == ownPackage
    ControlSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            ControlRow(
                leading = {
                    Image(
                        bitmap = app.icon,
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                    )
                },
                supporting = {
                    Text(app.packageName, style = MaterialTheme.typography.bodySmall)
                },
            ) {
                Text(app.label, style = MaterialTheme.typography.titleLarge)
            }
            HorizontalDivider()

            ControlRow(
                onClick = onSelect,
                leading = {
                    Icon(painter = painterResource(R.drawable.ic_check), contentDescription = null)
                },
            ) {
                Text(stringResource(R.string.app_select))
            }
            if (!app.isSystemApp && !own) {
                ControlRow(
                    onClick = onUninstall,
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.ic_delete),
                            contentDescription = null,
                        )
                    },
                ) {
                    Text(stringResource(R.string.uninstall))
                }
            }
            if (hasWidgets && !own) {
                ControlRow(
                    onClick = onWidgets,
                    leading = {
                        Icon(
                            painter = painterResource(R.drawable.ic_widgets),
                            contentDescription = null,
                        )
                    },
                ) {
                    Text(stringResource(R.string.app_widgets))
                }
            }
            // Every other launcher on the phone lets a person put their own picture on an app;
            // this is that row. It sits above app info because it is about the app as it is seen.
            ControlRow(
                onClick = onChangeIcon,
                leading = {
                    Icon(
                        painter = painterResource(R.drawable.ic_add),
                        contentDescription = null,
                    )
                },
            ) {
                Text(stringResource(R.string.icon_change))
            }
            ControlRow(
                onClick = onOpenAppInfo,
                leading = {
                    Icon(painter = painterResource(R.drawable.ic_info), contentDescription = null)
                },
            ) {
                Text(stringResource(R.string.app_info))
            }
            Spacer(Modifier.height(12.dp))
        }
    }
}

/** The single tab above the actions, the way the Samsung sheet opens on its New tab. */

/**
 * The widgets one app offers: its name and icon at the top, the count on the right, and a card
 * per widget with the provider's own preview, the widget's name, the cells it wants and a line
 * about what it does.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppWidgetsSheet(
    appLabel: String,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    offers: List<WidgetOffer>,
    onPick: (WidgetOffer) -> Unit,
    onDismiss: () -> Unit,
) {
    ControlSheet(onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding(),
        ) {
            WidgetOfferHeader(appLabel = appLabel, appIcon = appIcon, count = offers.size)
            WidgetOfferList(offers = offers, onPick = onPick)
            Spacer(Modifier.height(16.dp))
        }
    }
}

/** The sheet's header: the app's icon and name, and how many widgets it offers. */
@Composable
fun WidgetOfferHeader(
    appLabel: String,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    count: Int,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
        // The picker's band opens the way every band in the app opens: a bracketed strip with the
        // app's name, then what the app offers under it.
        PanelSectionStrip(label = appLabel, strong = true)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 10.dp, end = 10.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (appIcon != null) {
                Image(
                    bitmap = appIcon,
                    contentDescription = null,
                    modifier = Modifier.size(28.dp),
                )
                Spacer(Modifier.width(10.dp))
            }
            Text(
                text = if (count == 1) "1 widget" else "$count widgets",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
        }
    }
    HorizontalDivider()
}

/** One card per widget. Separated from the sheet so a render can show it without a dialog. */
@Composable
fun WidgetOfferList(
    offers: List<WidgetOffer>,
    onPick: (WidgetOffer) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth()) {
        offers.forEach { offer ->
            WidgetOfferCard(offer = offer, onPick = { onPick(offer) })
        }
    }
}

@Composable
private fun WidgetOfferCard(offer: WidgetOffer, onPick: () -> Unit) {
    // The preview box keeps the widget's own shape: a 3x1 strip is short, a 3x3 is square, so the
    // card shows the same thing the size label says before it is read.
    val previewWidth = 96.dp
    val previewHeight = (96f * offer.rows / offer.columns.coerceAtLeast(1))
        .dp
        .coerceIn(40.dp, 128.dp)

    ControlRow(
        onClick = onPick,
        leading = {
            Box(
                modifier = Modifier
                    .size(width = previewWidth, height = previewHeight)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                if (offer.preview != null) {
                    Image(
                        bitmap = offer.preview,
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.size(width = previewWidth, height = previewHeight),
                    )
                } else {
                    Text(
                        text = offer.sizeLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        },
        supporting = {
            Text(
                text = "${offer.sizeLabel} · ${offer.description}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
    ) {
        Text(text = offer.label, style = MaterialTheme.typography.bodyLarge)
    }
}

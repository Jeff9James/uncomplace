package app.uncomplace.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Every widget on the device, grouped by the app that offers it.
 *
 * The header of each group is the app: its icon, its name, and how many widgets it offers. Under
 * it, one card per widget with the app's own preview at the shape it asks for, and its size in
 * cells under that. Tapping a card places it; the same sheet serves adding a widget and adding one
 * to a stack, so there is one picker in the launcher and not two.
 *
 * The preview is the picture the provider ships (`AppWidgetProviderInfo.previewImage`), drawn at
 * the widget's own aspect ratio. It is not a live rendering of the widget: that needs the widget
 * bound to a temporary id, which is the next step and is not pretended here.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPickerSheet(
    groups: List<Pair<String, List<WidgetOffer>>>,
    onPick: (WidgetOffer) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        if (groups.isEmpty()) {
            Text(
                text = "No app on this phone offers a widget.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(20.dp),
            )
            return@ModalBottomSheet
        }
        LazyColumn(modifier = Modifier.fillMaxWidth().heightIn(max = 560.dp)) {
            items(groups, key = { it.first }) { (packageName, offers) ->
                val icon = remember(packageName) { appIcon(context, packageName) }
                Column(modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                    ListItem(
                        leadingContent = {
                            icon?.let {
                                Image(
                                    bitmap = it,
                                    contentDescription = null,
                                    modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)),
                                )
                            }
                        },
                        trailingContent = {
                            Text(
                                text = offers.size.toString(),
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        },
                    ) {
                        Text(
                            text = offers.first().appLabel,
                            style = MaterialTheme.typography.titleSmall,
                        )
                    }
                    offers.chunked(2).forEach { row ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            row.forEach { offer ->
                                WidgetOfferCard(
                                    offer = offer,
                                    onClick = { onPick(offer) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            if (row.size == 1) Box(Modifier.weight(1f))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetOfferCard(
    offer: WidgetOffer,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val preview = offer.preview
        if (preview != null) {
            Image(
                bitmap = preview,
                contentDescription = offer.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(
                        (offer.columns.toFloat() / offer.rows.toFloat()).coerceIn(0.4f, 3f),
                    )
                    .clip(RoundedCornerShape(12.dp)),
            )
        } else {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio((offer.columns.toFloat() / offer.rows.toFloat()).coerceIn(0.4f, 3f))
                    .clip(RoundedCornerShape(12.dp)),
            )
        }
        Text(
            text = offer.sizeLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

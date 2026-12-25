package app.uncomplace.ui.widgets

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import android.appwidget.AppWidgetHost
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.ControlSheet
import app.uncomplace.R

/**
 * The widget picker, the way One UI does it.
 *
 * One sheet, both jobs: adding a widget and adding one to a stack. Each app gets a header with its
 * own icon, its name and how many widgets it offers; under it each widget is a group with its name
 * centred above the sizes it comes in, and every size is the provider's own preview drawn at the
 * shape it asks for, with the size in cells underneath. The previews flow in a masonry grid so a
 * 4x1 bar and a 2x2 square sit beside each other without the gaps a fixed grid would leave.
 *
 * The preview is the picture the provider ships (`AppWidgetProviderInfo.previewImage`). A live
 * rendering of the widget would need it bound to a temporary id first, which is not what this
 * build does, so a provider that ships no preview gets a neutral frame at the true size rather
 * than a text row.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun WidgetPickerSheet(
    groups: List<Pair<String, List<WidgetOffer>>>,
    host: AppWidgetHost,
    onPick: (WidgetOffer) -> Unit,
    onRefresh: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val gridState = rememberLazyStaggeredGridState()

    ControlSheet(onDismiss = onDismiss) {
        if (groups.isEmpty()) {
            // The list is empty because no installed app offers a widget yet, so the one useful
            // action is to look again after one is installed.
            Column(modifier = Modifier.padding(20.dp)) {
                Text(
                    text = stringResourceNoWidgets(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                TextButton(shape = MaterialTheme.shapes.small, onClick = onRefresh) {
                    Text(stringResource(R.string.widget_picker_empty_action))
                }
            }
            return@ControlSheet
        }
        LazyVerticalStaggeredGrid(
            columns = StaggeredGridCells.Fixed(2),
            state = gridState,
            modifier = Modifier
                .fillMaxWidth()
                .height(520.dp)
                .navigationBarsPadding(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalItemSpacing = 8.dp,
        ) {
            groups.forEach { (packageName, offers) ->
                item(span = StaggeredGridItemSpan.FullLine, key = "app-$packageName") {
                    val icon = remember(packageName) { appIcon(context, packageName) }
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        icon?.let {
                            Image(
                                bitmap = it,
                                contentDescription = null,
                                modifier = Modifier.size(28.dp).clip(RoundedCornerShape(8.dp)),
                            )
                        }
                        Text(
                            text = offers.first().appLabel,
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            text = offers.size.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                // Grouped by widget name: each name is its own heading, its sizes below it.
                offers.groupBy { it.label }.forEach { (widgetName, variants) ->
                    item(span = StaggeredGridItemSpan.FullLine, key = "name-$packageName-$widgetName") {
                        Text(
                            text = widgetName,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                        )
                    }
                    items(variants, key = { offer -> "$packageName-${offer.label}-${offer.columns}x${offer.rows}" }) { offer ->
                        WidgetPreviewCard(
                            offer = offer,
                            host = host,
                            onClick = { onPick(offer) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WidgetPreviewCard(offer: WidgetOffer, host: AppWidgetHost, onClick: () -> Unit) {
    val context = LocalContext.current
    val density = LocalDensity.current
    // The widget's own drawing, at the size this offer is for. It is null wherever the launcher
    // is not allowed to bind the provider, which is the usual answer on a phone that has never
    // granted it, and then the picture the app shipped is what is shown.
    var live by remember(offer) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(offer) {
        val widthPx = with(density) { offer.widthDp.dp.roundToPx() }
        val heightPx = with(density) { offer.heightDp.dp.roundToPx() }
        live = liveWidgetPreview(context, host, offer, widthPx, heightPx)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        val aspect = if (offer.widthDp > 0 && offer.heightDp > 0) {
            offer.widthDp.toFloat() / offer.heightDp.toFloat()
        } else {
            offer.columns.toFloat() / offer.rows.toFloat()
        }.coerceIn(0.35f, 3.2f)
        val preview = live ?: offer.preview
        if (preview != null) {
            Image(
                bitmap = preview,
                contentDescription = offer.label,
                contentScale = ContentScale.Fit,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(12.dp)),
            )
        } else {
            // A provider that ships no preview still gets a frame at the widget's true shape,
            // never a text row: the size is the information, the frame is the shape.
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspect)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest),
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

@Composable
private fun stringResourceNoWidgets(): String =
    androidx.compose.ui.res.stringResource(R.string.widget_picker_empty)

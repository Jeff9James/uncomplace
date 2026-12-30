package app.uncomplace.ui.components

import android.graphics.Rect as AndroidRect
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.data.InstalledApp
import app.uncomplace.ui.theme.LocalThemeset

/**
 * An app as one of LiquidDroid's cards.
 *
 * Their browse screen is not a wall of squares and it is not a list: each item is a card 158dp
 * wide and 195dp tall at a 22dp corner, a media block on top with a solid text block under it
 * carrying the title. This is that card with an app in the media block.
 *
 * The text block is solid rather than glass on purpose: their card is solid there too, and it is
 * what keeps a name readable when the ground behind the card is bright. The pane, its rim and its
 * halo cover the whole card, so the material still runs the full height.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppCard(
    app: InstalledApp,
    onClick: (AndroidRect) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val themeset = LocalThemeset.current
    val glass = themeset.glass
    // Their card: 22dp corner, a 95dp media block, a 100dp text block.
    val shape = RoundedCornerShape(22.dp)
    val backdrop = LocalLiquidBackdrop.current
    var bounds by remember { mutableStateOf(AndroidRect()) }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .height(195.dp)
            .onGloballyPositioned { coordinates ->
                val position = coordinates.positionInWindow()
                val size = coordinates.size
                bounds = AndroidRect(
                    position.x.toInt(),
                    position.y.toInt(),
                    (position.x + size.width).toInt(),
                    (position.y + size.height).toInt(),
                )
            }
            .clip(shape)
            .liquidGlass(glass = glass, shape = shape, backdrop = backdrop, cornerRadius = 22.dp)
            .combinedClickable(onClick = { onClick(bounds) }, onLongClick = onLongClick),
    ) {
        Box(
            modifier = Modifier.fillMaxWidth().height(95.dp),
            contentAlignment = Alignment.Center,
        ) {
            AppGlyph(app = app, side = 56.dp, cornerRadius = 14.dp)
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.surfaceContainer),
        ) {
            Text(
                text = app.label,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 12.dp, end = 12.dp, top = 14.dp),
            )
        }
    }
}

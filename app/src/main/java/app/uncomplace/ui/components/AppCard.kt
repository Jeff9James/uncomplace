package app.uncomplace.ui.components

import android.graphics.Rect as AndroidRect
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.data.InstalledApp
import app.uncomplace.ui.theme.LocalThemeset

/**
 * An app as one of a glass theme's cards.
 *
 * Their pages are not a wall of small squares: they are wide panels with a thing on the left and a
 * name on the right, standing on a photograph with the material running through them. The grid is
 * the launcher's own structure, so the card is the unit here - the icon inside the panel, the name
 * beside it - rather than a square tile with a label under it.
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
    // Their regularCornerRadius and a grouped list row's height and inset.
    val shape = RoundedCornerShape(26.dp)
    val backdrop = LocalLiquidBackdrop.current
    var bounds by remember { mutableStateOf(AndroidRect()) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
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
            .liquidGlass(glass = glass, shape = shape, backdrop = backdrop)
            .combinedClickable(onClick = { onClick(bounds) }, onLongClick = onLongClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppGlyph(app = app, side = 30.dp, cornerRadius = 8.dp)
        Text(
            text = app.label,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

package app.uncomplace.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.ui.theme.Motion

/**
 * The uncomplace mark as the way into settings: a ring, not a gear. The mark that names the
 * app is the door into its own settings.
 *
 * Visual is 22dp; the tap target is 48dp and the ripple lives inside the target, not the visual.
 * The mark is koboyo's blockprint settings cog, used under their licence (free for commercial
 * use, no attribution). See docs/ICON-LICENCE.md.
 */
@Composable
fun SettingsRing(
    contentDescriptionText: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val alpha by animateFloatAsState(
        targetValue = if (pressed) 1f else 0.92f,
        animationSpec = tween(Motion.PRESS_MS, easing = Motion.EaseOut),
        label = "ringAlpha",
    )
    val foreground = MaterialTheme.colorScheme.onSurface

    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .semantics { contentDescription = contentDescriptionText }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, radius = 24.dp),
                onClickLabel = contentDescriptionText,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        // Drawn, not an icon font: a three by three field of small squares with the middle one
        // filled, which is the mark a panel would print rather than a Material glyph.
        Canvas(modifier = Modifier.size(20.dp)) {
            val cell = size.minDimension / 3f
            val gap = cell * 0.28f
            val side = cell - gap
            for (row in 0 until 3) {
                for (col in 0 until 3) {
                    val left = col * cell + gap / 2f
                    val top = row * cell + gap / 2f
                    if (row == 1 && col == 1) {
                        drawRect(
                            color = foreground.copy(alpha = alpha),
                            topLeft = Offset(left, top),
                            size = Size(side, side),
                        )
                    } else {
                        drawRect(
                            color = foreground.copy(alpha = alpha),
                            topLeft = Offset(left, top),
                            size = Size(side, side),
                            style = Stroke(width = 1.5f),
                        )
                    }
                }
            }
        }
    }
}

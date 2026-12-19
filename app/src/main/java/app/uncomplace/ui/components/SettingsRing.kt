package app.uncomplace.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.theme.Motion

/**
 * The uncomplace mark as the way into settings: a ring, not a gear. The mark that names the
 * app is the door into its own settings.
 *
 * Visual is 20dp; the tap target is 48dp and the ripple lives inside the target, not the
 * visual. The ring is drawn with a soft dark under-stroke so it keeps its edge on a light
 * wallpaper as well as a dark one, where the bar's foreground colour alone would disappear.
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
        targetValue = if (pressed) 1f else 0.7f,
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
        Canvas(modifier = Modifier.size(20.dp)) {
            val stroke = 1.5.dp.toPx()
            val radius = (size.minDimension - stroke) / 2f
            drawCircle(
                color = Color.Black.copy(alpha = 0.22f),
                radius = radius + stroke * 0.35f,
                style = Stroke(width = stroke),
                center = Offset(size.width / 2f, size.height / 2f),
            )
            drawCircle(
                color = foreground.copy(alpha = alpha),
                radius = radius,
                style = Stroke(width = stroke),
                center = Offset(size.width / 2f, size.height / 2f),
            )
        }
    }
}

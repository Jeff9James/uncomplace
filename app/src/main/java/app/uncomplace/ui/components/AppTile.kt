package app.uncomplace.ui.components

import android.graphics.Rect as AndroidRect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.uncomplace.R
import app.uncomplace.data.IconArtwork
import app.uncomplace.data.InstalledApp
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.LocalIconShape
import app.uncomplace.ui.theme.LocalThemeDefinition
import app.uncomplace.ui.theme.LocalThemeset
import app.uncomplace.ui.theme.Motion

/**
 * One app on the home screen: its real icon, its label, and the two things a finger can do
 * to it. Press feedback lands on touch-down rather than on release, and it is drawn on the
 * layer so a press never recomposes the grid.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: InstalledApp,
    onClick: (AndroidRect) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSizeDp: Int = 52,
    labelLines: Int = 2,
    selected: Boolean = false,
) {
    val haptics = LocalHapticFeedback.current
    val themeDefinition = LocalThemeDefinition.current
    // The theme's label treatment: one of the few things a theme can change that is visible in
    // the grid itself rather than in a menu.
    val labelTreatment = LocalThemeset.current.type.labelStyle
    val labelText = if (labelTreatment == "upper") app.label.uppercase() else app.label
    val tileShape = RoundedCornerShape(themeDefinition.tileCornerRadiusDp.dp)
    val reducedMotion = LocalReducedMotion.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    var bounds by remember { mutableStateOf(AndroidRect()) }

    LaunchedEffect(pressed, reducedMotion) {
        when {
            reducedMotion -> scale.snapTo(1f)
            pressed -> scale.animateTo(PRESSED_SCALE, Motion.pressSpec())
            else -> scale.animateTo(1f, Motion.releaseSpec())
        }
    }

    // Allocated once per typography, not on every recomposition of every tile.
    val baseLabel = MaterialTheme.typography.labelLarge
    val labelStyle = remember(baseLabel, labelTreatment) {
        val treated = when (labelTreatment) {
            "mono" -> baseLabel.copy(fontFamily = FontFamily.Monospace)
            "wide" -> baseLabel.copy(letterSpacing = 0.12.em)
            else -> baseLabel
        }
        treated.copy(
            shadow = Shadow(
                color = Color.Black.copy(alpha = 0.45f),
                offset = Offset(0f, 1f),
                blurRadius = 6f,
            ),
        )
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .fillMaxWidth()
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
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clip(tileShape)
            .then(
                if (selected) {
                    Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
                } else {
                    Modifier
                },
            )
            .combinedClickable(
                interactionSource = interactionSource,
                indication = ripple(color = MaterialTheme.colorScheme.onSurface),
                onClickLabel = app.label,
                onLongClickLabel = app.label,
                onLongClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
                onClick = { onClick(bounds) },
            )
            .padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
        Box {
            // Every icon goes through the same mask, so the grid has one outline whatever the
            // apps ship. Artwork that reaches its own edges is scaled to cover the mask, so its
            // own corners are cut away by our shape instead of sitting inside it as a second
            // square. Only a glyph floating in padding keeps an inset, over a neutral fill.
            val fillsMask = app.artworkCoverage >= IconArtwork.FILLS_EDGES_THRESHOLD
            val iconShape = LocalIconShape.current
            val themeset = LocalThemeset.current
            Box(
                modifier = Modifier
                    .size(iconSizeDp.dp)
                    .clip(iconShape)
                    .background(
                        if (fillsMask) Color.Transparent else MaterialTheme.colorScheme.surfaceContainerHighest,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    bitmap = app.icon,
                    contentDescription = null,
                    contentScale = if (fillsMask) ContentScale.Crop else ContentScale.Fit,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(
                            if (fillsMask) 0.dp else themeset.icon.legacyInsetDp.dp,
                        ),
                    colorFilter = if (themeset.icon.tint) {
                        ColorFilter.tint(MaterialTheme.colorScheme.primary)
                    } else {
                        null
                    },
                )
            }
            if (selected) {
                Icon(
                    painter = painterResource(R.drawable.ic_check),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .size(20.dp)
                        .background(MaterialTheme.colorScheme.surface, CircleShape)
                        .padding(2.dp),
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        // minLines reserves the same height on every tile whether the name needs one line or
        // two, so the grid never goes uneven and a long name is never abbreviated to one line.
        Text(
            text = labelText,
            style = labelStyle,
            color = MaterialTheme.colorScheme.onSurface,
            minLines = labelLines,
            // A name is never abbreviated, whatever the theme asks for: a launcher that shortens
            // names looks unfinished. The theme's number reserves the space, it does not cap it.
            maxLines = labelLines.coerceAtLeast(2),
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

private const val PRESSED_SCALE = 0.94f

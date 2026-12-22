package app.uncomplace.capsule

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.theme.Motion

/**
 * The "Living Halo": a ring that fills with the battery while the phone charges.
 *
 * It is drawn on the island itself, not in a window of its own: a second window is a second thing
 * on the screen and it cannot take a tap. The ring hugs the camera cutout and the pill hangs off
 * the bottom of it, so the two are one shape with one touch target, and the camera stays visible
 * through the ring.
 */
object CapsuleHalo {

    const val STROKE_DP = 3f

    /** Space between the cutout's own edge and the inside of the stroke. */
    const val GAP_DP = 2.5f

    /**
     * How far the stroke sits inside the island's own edge, in pixels: half the stroke, so the
     * stroke's outer edge is the island's edge and nothing is drawn past it or clipped by the top
     * of the screen.
     */
    fun ringInsetPx(density: Float): Float = STROKE_DP * density / 2f

    /** How much of the ring is filled: the whole of it at 100%, none of it at 0%. */
    fun sweepDegrees(percent: Int): Float = percent.coerceIn(0, 100) / 100f * 360f
}

/**
 * The ring itself, drawn inside [modifier]'s bounds along the island's shape. [cornerPx] is the
 * island's own corner radius, so the ring is the same shape as the thing it sits on. It draws
 * nothing at 0% and pulses in opacity while it fills; nothing moves, so a still-motion setting
 * loses the pulse and keeps the reading.
 */
@Composable
fun ChargingHalo(percent: Int, cornerPx: Float, modifier: Modifier = Modifier) {
    val accent = MaterialTheme.colorScheme.primary
    // The ring is blue all the way round, always: the level is the brighter part of it, not the
    // only coloured part. A grey track read as an arc that stopped.
    val track = accent.copy(alpha = 0.30f)
    val pulse = rememberInfiniteTransition(label = "halo")
    val glow by pulse.animateFloat(
        initialValue = 0.10f,
        targetValue = 0.26f,
        animationSpec = infiniteRepeatable(
            animation = tween(Motion.MEDIUM_MS * 6, easing = Motion.EaseInOut),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "haloGlow",
    )
    val sweep by animateFloatAsState(
        targetValue = CapsuleHalo.sweepDegrees(percent),
        animationSpec = tween(Motion.MEDIUM_MS * 2, easing = Motion.EaseOut),
        label = "haloSweep",
    )
    val strokePx = with(LocalDensity.current) { CapsuleHalo.STROKE_DP.dp.toPx() }
    Canvas(modifier = modifier.fillMaxSize()) {
        val half = strokePx / 2f
        val radius = (cornerPx - half).coerceAtLeast(0f)
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = Rect(half, half, size.width - half, size.height - half),
                    cornerRadius = CornerRadius(radius, radius),
                ),
            )
        }
        // The track is the whole ring, always: a ring that is only ever part drawn is the arc he
        // photographed.
        drawPath(path, track, style = Stroke(width = strokePx))
        if (sweep <= 0f) return@Canvas
        val measure = PathMeasure().apply { setPath(path, false) }
        val filled = Path()
        measure.getSegment(0f, measure.length * (sweep / 360f), filled, true)
        for (layer in 1..3) {
            drawPath(
                filled,
                accent.copy(alpha = glow / layer),
                style = Stroke(width = strokePx * (1f + layer * 0.6f), cap = StrokeCap.Round),
            )
        }
        drawPath(filled, accent, style = Stroke(width = strokePx, cap = StrokeCap.Round))
    }
}

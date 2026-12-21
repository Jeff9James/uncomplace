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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import app.uncomplace.ui.theme.Motion
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Where the charging ring sits and how thick it is, in pixels. The window that holds it is square
 * and centred on the cutout, so the ring is drawn around the camera hole and never over it.
 */
data class HaloRing(
    val leftPx: Int,
    val topPx: Int,
    val sizePx: Int,
    val strokePx: Float,
    val radiusPx: Float,
)

/**
 * The "Living Halo": a ring around the front camera cutout that fills with the battery while the
 * phone charges. The maths is here, on its own, because a ring that is a few pixels off either
 * covers the camera or floats away from it, and that is worth testing without a phone.
 */
object CapsuleHalo {

    /** Space between the cutout's own edge and the inside of the stroke. */
    const val GAP_DP = 2.5f

    const val STROKE_DP = 3f

    /** Room left outside the stroke for the glow, in stroke widths. */
    const val GLOW_STROKES = 1.5f

    /** The arc starts at the top of the cutout and runs clockwise, like a clock. */
    const val START_ANGLE = -90f

    /**
     * The ring for a cutout reported as [leftPx], [topPx], [rightPx], [bottomPx], or null when the
     * device reports no cutout: a ring around nothing is not drawn.
     */
    fun ring(
        leftPx: Int,
        topPx: Int,
        rightPx: Int,
        bottomPx: Int,
        density: Float,
    ): HaloRing? {
        val width = rightPx - leftPx
        val height = bottomPx - topPx
        if (width <= 0 || height <= 0) return null
        val centreX = (leftPx + rightPx) / 2f
        val centreY = (topPx + bottomPx) / 2f
        val cutoutRadius = max(width, height) / 2f
        val stroke = STROKE_DP * density
        val radius = cutoutRadius + GAP_DP * density + stroke / 2f
        val half = radius + stroke / 2f + stroke * GLOW_STROKES
        val size = (half * 2f).roundToInt()
        return HaloRing(
            leftPx = (centreX - size / 2f).roundToInt(),
            topPx = (centreY - size / 2f).roundToInt(),
            sizePx = size,
            strokePx = stroke,
            radiusPx = radius,
        )
    }

    /** How much of the ring is filled: the whole of it at 100%, none of it at 0%. */
    fun sweepDegrees(percent: Int): Float = percent.coerceIn(0, 100) / 100f * 360f
}

/**
 * The ring itself. It draws nothing at 0% and pulses in opacity while it fills; nothing moves, so
 * a still-motion setting loses the pulse and keeps the reading.
 */
@Composable
fun ChargingHalo(percent: Int, ring: HaloRing) {
    val accent = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.55f)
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
    Canvas(modifier = Modifier.fillMaxSize()) {
        val centre = Offset(size.width / 2f, size.height / 2f)
        val topLeft = Offset(centre.x - ring.radiusPx, centre.y - ring.radiusPx)
        val arcSize = Size(ring.radiusPx * 2f, ring.radiusPx * 2f)
        drawArc(
            color = track,
            startAngle = CapsuleHalo.START_ANGLE,
            sweepAngle = 360f,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = ring.strokePx, cap = StrokeCap.Round),
        )
        if (sweep <= 0f) return@Canvas
        for (layer in 1..3) {
            drawArc(
                color = accent.copy(alpha = glow / layer),
                startAngle = CapsuleHalo.START_ANGLE,
                sweepAngle = sweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(
                    width = ring.strokePx * (1f + layer),
                    cap = StrokeCap.Round,
                ),
            )
        }
        drawArc(
            color = accent,
            startAngle = CapsuleHalo.START_ANGLE,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = ring.strokePx, cap = StrokeCap.Round),
        )
    }
}

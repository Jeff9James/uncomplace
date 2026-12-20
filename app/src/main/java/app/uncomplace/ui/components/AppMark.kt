package app.uncomplace.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.pow

/**
 * The app's own mark: a U, drawn as one thick stroke with round ends, inside the squircle the
 * launcher gives every icon.
 *
 * It is drawn rather than typeset, because the same shape has to work at 48dp on a home screen
 * beside real apps: one stroke, no thin lines, nothing outside the inner two thirds of the canvas.
 */
@Composable
fun AppMark(
    modifier: Modifier = Modifier,
    size: Dp = 48.dp,
    onSurface: Boolean = false,
) {
    val container = if (onSurface) {
        MaterialTheme.colorScheme.surfaceContainerHighest
    } else {
        MaterialTheme.colorScheme.primary
    }
    val glyph = if (onSurface) {
        MaterialTheme.colorScheme.onSurface
    } else {
        MaterialTheme.colorScheme.onPrimary
    }

    Canvas(modifier = modifier.size(size)) {
        val side = this.size.minDimension
        val left = (this.size.width - side) / 2f
        val top = (this.size.height - side) / 2f

        drawPath(
            path = squirclePath(left, top, side),
            color = container,
        )

        // The U: down, round the bottom, back up. Thick enough to read at 24dp.
        val strokeWidth = side * 0.15f
        val inset = side * 0.31f
        val bottom = top + side * 0.70f
        val path = Path().apply {
            moveTo(left + inset, top + side * 0.28f)
            lineTo(left + inset, bottom - side * 0.10f)
            cubicTo(
                left + inset, bottom,
                left + side - inset, bottom,
                left + side - inset, bottom - side * 0.10f,
            )
            lineTo(left + side - inset, top + side * 0.28f)
        }
        drawPath(
            path = path,
            color = glyph,
            style = Stroke(
                width = strokeWidth,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            ),
        )
    }
}

private fun squirclePath(left: Float, top: Float, side: Float): Path {
    val path = Path()
    val half = side / 2f
    val exponent = 0.5f
    val steps = 96
    for (step in 0..steps) {
        val angle = 2.0 * Math.PI * step / steps
        val cosine = kotlin.math.cos(angle).toFloat()
        val sine = kotlin.math.sin(angle).toFloat()
        val x = left + half + kotlin.math.sign(cosine) *
            kotlin.math.abs(cosine).toDouble().pow(exponent.toDouble()).toFloat() * half
        val y = top + half + kotlin.math.sign(sine) *
            kotlin.math.abs(sine).toDouble().pow(exponent.toDouble()).toFloat() * half
        if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    return path
}

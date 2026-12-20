package app.uncomplace.ui.components

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

/**
 * The one mask every app icon is drawn through: a squircle, the shape One UI gives every icon on
 * the phone whatever the app ships.
 *
 * A rounded rectangle is not the same shape. Its straight edges meet its corners at a visible
 * seam, and beside a squircle it reads as a different launcher. This is a superellipse
 * (|x|^n + |y|^n = 1) sampled into a path, which is what makes the corner flow into the edge
 * instead of meeting it.
 */
class SquircleShape(private val superellipsePower: Float = DEFAULT_POWER) : Shape {

    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val path = Path()
        val halfWidth = size.width / 2f
        val halfHeight = size.height / 2f
        // |x|^n + |y|^n = 1 sampled as a parametric curve: the exponent is 2/n, so n = 4 gives the
        // squircle that sits between a rounded square (n = 2) and a circle (n -> large).
        val exponent = 2f / superellipsePower.coerceIn(2.01f, 12f)
        for (step in 0..STEPS) {
            val angle = 2.0 * PI * step / STEPS
            val cosine = cos(angle).toFloat()
            val sine = sin(angle).toFloat()
            val x = halfWidth + sign(cosine) * abs(cosine).pow(exponent) * halfWidth
            val y = halfHeight + sign(sine) * abs(sine).pow(exponent) * halfHeight
            if (step == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        path.close()
        return Outline.Generic(path)
    }

    private companion object {
        const val STEPS = 128
        /** 4 is the squircle; higher is squarer, lower is rounder. */
        const val DEFAULT_POWER = 4f
    }
}

/** The launcher's icon mask, and the inset a legacy icon's artwork gets inside it. */
val IconMask: Shape = SquircleShape()

/** How much of a legacy icon is left as margin, the platform's own legacy safe zone. */
val LegacyIconInset: Dp = 4.dp

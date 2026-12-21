package app.uncomplace.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import app.uncomplace.data.IconStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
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

/**
 * An arch: square at the foot, fully round at the head. It is the shape a tile has when it stands
 * on a shelf rather than floating, and no rounded rectangle can be one.
 */
private class ArchShape : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val radius = min(size.width, size.height) / 2f
        val path = Path().apply {
            moveTo(0f, size.height)
            lineTo(0f, radius)
            // A half circle across the top, drawn as two quadratics through the apex.
            quadraticTo(0f, 0f, radius, 0f)
            lineTo(size.width - radius, 0f)
            quadraticTo(size.width, 0f, size.width, radius)
            lineTo(size.width, size.height)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * A cut corner: a rectangle with its four corners taken off at 45 degrees, by the theme's radius.
 * It is the bevel on a piece of hardware, and it reads as a different launcher from a squircle at
 * a glance.
 */
private class CutCornerShape(private val cutDp: Float) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density,
    ): Outline {
        val cut = with(density) { cutDp.dp.toPx() }.coerceAtMost(min(size.width, size.height) / 2f)
        val path = Path().apply {
            moveTo(cut, 0f)
            lineTo(size.width - cut, 0f)
            lineTo(size.width, cut)
            lineTo(size.width, size.height - cut)
            lineTo(size.width - cut, size.height)
            lineTo(cut, size.height)
            lineTo(0f, size.height - cut)
            lineTo(0f, cut)
            close()
        }
        return Outline.Generic(path)
    }
}

/**
 * The mask a themeset asks for.
 *
 * `shape` picks the family and the other fields only matter inside their own family: `roundness`
 * is the squircle's superellipse power, `cornerRadiusDp` the rounded rectangle's radius and the
 * bevel's depth. There is no path where the mask silently falls back to the squircle for a shape
 * it does not recognise: an unknown value is refused when the JSON is read, not here.
 */
fun iconMaskShape(icon: IconStyle): Shape = when (icon.shape) {
    "circle" -> RoundedCornerShape(percent = 50)
    "square" -> RoundedCornerShape(0.dp)
    "rounded" -> RoundedCornerShape(icon.cornerRadiusDp.dp)
    "arch" -> ArchShape()
    "cut" -> CutCornerShape(icon.cornerRadiusDp)
    else -> SquircleShape(icon.roundness)
}

/** The launcher's default icon mask, and the inset a legacy icon's artwork gets inside it. */
val IconMask: Shape = SquircleShape()

/** How much of a legacy icon is left as margin, the platform's own legacy safe zone. */
val LegacyIconInset: Dp = 4.dp

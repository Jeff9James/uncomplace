package app.uncomplace.onehanded

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke

/**
 * The marks the live slices wear, drawn rather than shipped as pictures: a note, a page, a clock
 * and a window. They are strokes, so they take the ring's own ink colour and stay legible at the
 * size a slice tile draws them.
 */
internal fun DrawScope.drawMusicGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.11f).coerceAtLeast(1.5f)
    drawLine(
        color = color,
        start = Offset(w * 0.66f, h * 0.18f),
        end = Offset(w * 0.66f, h * 0.70f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(w * 0.66f, h * 0.18f),
        end = Offset(w * 0.30f, h * 0.26f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawCircle(
        color = color,
        radius = w * 0.15f,
        center = Offset(w * 0.52f, h * 0.72f),
    )
}

internal fun DrawScope.drawCalendarGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.10f).coerceAtLeast(1.5f)
    drawRoundRect(
        color = color,
        topLeft = Offset(w * 0.16f, h * 0.24f),
        size = Size(w * 0.68f, h * 0.58f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.10f),
        style = Stroke(width = stroke),
    )
    drawLine(
        color = color,
        start = Offset(w * 0.16f, h * 0.40f),
        end = Offset(w * 0.84f, h * 0.40f),
        strokeWidth = stroke,
    )
    drawLine(
        color = color,
        start = Offset(w * 0.34f, h * 0.14f),
        end = Offset(w * 0.34f, h * 0.28f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(w * 0.66f, h * 0.14f),
        end = Offset(w * 0.66f, h * 0.28f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
}

internal fun DrawScope.drawClockGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.10f).coerceAtLeast(1.5f)
    drawCircle(
        color = color,
        radius = w * 0.34f,
        center = Offset(w * 0.5f, h * 0.5f),
        style = Stroke(width = stroke),
    )
    drawLine(
        color = color,
        start = Offset(w * 0.5f, h * 0.5f),
        end = Offset(w * 0.5f, h * 0.28f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(w * 0.5f, h * 0.5f),
        end = Offset(w * 0.68f, h * 0.58f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
}

/** A window with a title bar, for the app in front when its own icon could not be read. */
internal fun DrawScope.drawAppGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.10f).coerceAtLeast(1.5f)
    drawRoundRect(
        color = color,
        topLeft = Offset(w * 0.16f, h * 0.20f),
        size = Size(w * 0.68f, h * 0.60f),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(w * 0.12f),
        style = Stroke(width = stroke),
    )
    drawLine(
        color = color,
        start = Offset(w * 0.16f, h * 0.36f),
        end = Offset(w * 0.84f, h * 0.36f),
        strokeWidth = stroke,
    )
}

/** A shortcut's own mark when its icon cannot be read: a small arrow leaving a box. */
internal fun DrawScope.drawShortcutGlyph(color: Color) {
    val w = size.width
    val h = size.height
    val stroke = (w * 0.10f).coerceAtLeast(1.5f)
    val path = Path().apply {
        moveTo(w * 0.34f, h * 0.66f)
        lineTo(w * 0.68f, h * 0.32f)
    }
    drawPath(path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
    drawLine(
        color = color,
        start = Offset(w * 0.44f, h * 0.32f),
        end = Offset(w * 0.68f, h * 0.32f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
    drawLine(
        color = color,
        start = Offset(w * 0.68f, h * 0.32f),
        end = Offset(w * 0.68f, h * 0.56f),
        strokeWidth = stroke,
        cap = StrokeCap.Round,
    )
}

package app.uncomplace.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import app.uncomplace.data.TextureStyle

/**
 * The texture printed behind the grid.
 *
 * A flat fill is the look of a web page; a ground has a surface. Each of these is drawn rather
 * than shipped as an image, so the cell size and the strength are the theme's own numbers and
 * nothing has to be re-exported when they change.
 */
@Composable
fun TextureLayer(
    texture: TextureStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    if (texture.style == TextureStyle.STYLE_NONE || texture.alpha <= 0f) return
    val ink = color.copy(alpha = texture.alpha)
    Canvas(modifier = modifier.fillMaxSize()) {
        val step = texture.scaleDp.dp.toPx().coerceAtLeast(2f)
        when (texture.style) {
            TextureStyle.STYLE_DOTS -> dots(ink, step)
            TextureStyle.STYLE_GRID -> grid(ink, step)
            TextureStyle.STYLE_SCANLINES -> scanlines(ink, step)
            TextureStyle.STYLE_CHECKER -> checker(ink, step)
        }
    }
}

private fun DrawScope.dots(ink: Color, step: Float) {
    val radius = (step * 0.09f).coerceAtLeast(0.5f)
    var y = step
    while (y < size.height) {
        var x = step
        while (x < size.width) {
            drawCircle(color = ink, radius = radius, center = Offset(x, y))
            x += step
        }
        y += step
    }
}

private fun DrawScope.grid(ink: Color, step: Float) {
    var y = step
    while (y < size.height) {
        drawLine(ink, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
    var x = step
    while (x < size.width) {
        drawLine(ink, Offset(x, 0f), Offset(x, size.height), strokeWidth = 1f)
        x += step
    }
}

private fun DrawScope.scanlines(ink: Color, step: Float) {
    var y = 0f
    while (y < size.height) {
        drawLine(ink, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
        y += step
    }
}

private fun DrawScope.checker(ink: Color, step: Float) {
    var row = 0
    var y = 0f
    while (y < size.height) {
        var column = 0
        var x = 0f
        while (x < size.width) {
            if ((row + column) % 2 == 0) {
                drawRect(ink, topLeft = Offset(x, y), size = Size(step, step))
            }
            x += step
            column++
        }
        y += step
        row++
    }
}

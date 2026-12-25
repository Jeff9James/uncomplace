package app.uncomplace.ui.components

import android.graphics.Bitmap
import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.toArgb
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
            TextureStyle.STYLE_SPECKLE -> speckle(ink, step)
        }
    }
}

/**
 * Grain: one pixel per cell, inked on a fixed pseudo-random pattern, so the ground reads as paper
 * rather than as a flat fill. The pattern is a pure function of the cell's position, so it never
 * shimmers between frames and never costs an image.
 */
private fun DrawScope.speckle(ink: Color, step: Float) {
    val cell = (step / 3f).coerceAtLeast(1.5f)
    var y = 0f
    var row = 0
    while (y < size.height) {
        var x = 0f
        var column = 0
        while (x < size.width) {
            // A cheap deterministic hash: no allocation, no state, same picture every frame.
            val hash = (column * 73856093) xor (row * 19349663)
            if ((hash and 0x7) == 0) {
                drawRect(color = ink, topLeft = Offset(x, y), size = Size(cell, cell))
            }
            x += cell
            column++
        }
        y += cell
        row++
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

/**
 * The theme's ground as a backdrop, for glass that sits on a page rather than on the wallpaper.
 *
 * The home screen's glass is made of the wallpaper, which is right there and wrong on a settings
 * page: a page that sits on the theme's own ground should be refracted as that ground. This is the
 * theme's surface with its own texture printed on it, in screen pixels, so a pod samples the part
 * of the page that is actually behind it. Drawn at half resolution and scaled back up, because the
 * glass only ever averages and bends it.
 */
fun groundBackdrop(
    surface: Color,
    ink: Color,
    texture: TextureStyle,
    widthPx: Int,
    heightPx: Int,
    density: Float,
): GlassBackdrop {
    val downscale = 2f
    val width = (widthPx / downscale).toInt().coerceAtLeast(1)
    val height = (heightPx / downscale).toInt().coerceAtLeast(1)
    val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    canvas.drawColor(surface.toArgb())
    if (texture.style != TextureStyle.STYLE_NONE && texture.alpha > 0f) {
        val paint = Paint().apply {
            color = ink.copy(alpha = texture.alpha).toArgb()
            strokeWidth = 1f
        }
        val step = (texture.scaleDp * density / downscale).coerceAtLeast(1f)
        val w = width.toFloat()
        val h = height.toFloat()
        when (texture.style) {
            TextureStyle.STYLE_CHECKER -> {
                var row = 0
                var y = 0f
                while (y < h) {
                    var column = 0
                    var x = 0f
                    while (x < w) {
                        if ((row + column) % 2 == 0) {
                            canvas.drawRect(x, y, x + step, y + step, paint)
                        }
                        x += step
                        column++
                    }
                    y += step
                    row++
                }
            }
            TextureStyle.STYLE_SPECKLE -> {
                val cell = (step / 3f).coerceAtLeast(1.5f)
                var row = 0
                var y = 0f
                while (y < h) {
                    var column = 0
                    var x = 0f
                    while (x < w) {
                        val hash = (column * 73856093) xor (row * 19349663)
                        if ((hash and 0x7) == 0) {
                            canvas.drawRect(x, y, x + cell, y + cell, paint)
                        }
                        x += cell
                        column++
                    }
                    y += cell
                    row++
                }
            }
            TextureStyle.STYLE_DOTS -> {
                val radius = (step * 0.09f).coerceAtLeast(0.5f)
                var y = step
                while (y < h) {
                    var x = step
                    while (x < w) {
                        canvas.drawCircle(x, y, radius, paint)
                        x += step
                    }
                    y += step
                }
            }
            TextureStyle.STYLE_GRID -> {
                paint.style = Paint.Style.STROKE
                var y = step
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, paint)
                    y += step
                }
                var x = step
                while (x < w) {
                    canvas.drawLine(x, 0f, x, h, paint)
                    x += step
                }
            }
            TextureStyle.STYLE_SCANLINES -> {
                paint.style = Paint.Style.STROKE
                var y = 0f
                while (y < h) {
                    canvas.drawLine(0f, y, w, y, paint)
                    y += step
                }
            }
            TextureStyle.STYLE_NONE -> Unit
        }
    }
    return GlassBackdrop(
        bitmap = bitmap,
        blurred = bitmap,
        scale = downscale,
        offsetX = 0f,
        offsetY = 0f,
    )
}

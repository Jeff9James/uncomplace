package app.uncomplace.ui.panel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.floor

/**
 * Dithering, as the references do it: a tone is made of dots on a fixed grid rather than a flat
 * fill, so a panel's greys are printed, not blended.
 *
 * Four screens are here because the references use four: an ordered Bayer screen at two and four
 * cells, a halftone dot screen, and a crosshatch. Every one of them is a pure function of position
 * and level, so the same picture is drawn at any size and nothing is sampled from an image.
 */

/** The 4x4 Bayer matrix, normalised to 0..1. The 2x2 screen is its top-left corner. */
private val BAYER_4 = arrayOf(
    intArrayOf(0, 8, 2, 10),
    intArrayOf(12, 4, 14, 6),
    intArrayOf(3, 11, 1, 9),
    intArrayOf(15, 7, 13, 5),
).map { row -> row.map { (it + 0.5f) / 16f }.toFloatArray() }.toTypedArray()

private fun bayer(x: Int, y: Int, cells: Int): Float =
    if (cells <= 2) {
        val m = BAYER_4[(y % 2) * 2][(x % 2) * 2]
        m
    } else {
        BAYER_4[y % 4][x % 4]
    }

/**
 * A field of tone: the fraction of cells that are inked follows [level], arranged by an ordered
 * screen so the tone reads as a print rather than as noise.
 */
@Composable
fun DitherField(
    level: Float,
    modifier: Modifier = Modifier,
    cell: Dp = 2.dp,
    cells: Int = 4,
    color: Color,
) {
    Canvas(modifier = modifier) {
        val step = cell.toPx()
        val columns = floor(size.width / step).toInt()
        val rows = floor(size.height / step).toInt()
        for (y in 0 until rows) {
            for (x in 0 until columns) {
                if (level > bayer(x, y, cells)) {
                    drawRect(
                        color = color,
                        topLeft = Offset(x * step, y * step),
                        size = Size(step, step),
                    )
                }
            }
        }
    }
}

/** A crosshatch: two crossing rules of hairlines, the way the paper in the references is ruled. */
@Composable
fun CrosshatchField(
    modifier: Modifier = Modifier,
    spacing: Dp = 6.dp,
    color: Color,
) {
    Canvas(modifier = modifier) {
        val step = spacing.toPx()
        var x = -size.height
        while (x < size.width) {
            drawLine(color, Offset(x, 0f), Offset(x + size.height, size.height), 1f)
            x += step
        }
        x = 0f
        while (x < size.width + size.height) {
            drawLine(color, Offset(x, 0f), Offset(x - size.height, size.height), 1f)
            x += step
        }
    }
}

/** A halftone dot screen: dots grow with the level, on a square lattice. */
@Composable
fun HalftoneField(
    level: Float,
    modifier: Modifier = Modifier,
    spacing: Dp = 5.dp,
    color: Color,
) {
    Canvas(modifier = modifier) {
        val step = spacing.toPx()
        val radius = (step / 2f) * level.coerceIn(0f, 1f)
        if (radius <= 0.2f) return@Canvas
        var y = step / 2f
        while (y < size.height) {
            var x = step / 2f
            while (x < size.width) {
                drawCircle(color = color, radius = radius, center = Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

/**
 * A stepped pixel line chart: the value holds flat for a run, then steps, which is how the
 * references draw a signal. No curve anywhere.
 */
@Composable
fun SteppedChart(
    values: List<Float>,
    modifier: Modifier = Modifier,
    color: Color,
    height: Dp = 30.dp,
) {
    if (values.isEmpty()) return
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val count = values.size
        val run = size.width / count
        val rows = 9
        val rowH = size.height / rows
        values.forEachIndexed { index, value ->
            val level = (value.coerceIn(0f, 1f) * (rows - 1)).toInt()
            val y = size.height - (level + 1) * rowH
            drawRect(
                color = color,
                topLeft = Offset(index * run, y),
                size = Size(run, rowH),
            )
            // The vertical step down to the next run, so the line reads as one signal.
            if (index < count - 1) {
                val next = (values[index + 1].coerceIn(0f, 1f) * (rows - 1)).toInt()
                val top = minOf(level, next)
                val bottom = maxOf(level, next)
                for (row in top until bottom) {
                    val rowY = size.height - (row + 1) * rowH
                    drawRect(
                        color = color,
                        topLeft = Offset((index + 1) * run - 1f, rowY),
                        size = Size(2f, rowH),
                    )
                }
            }
        }
    }
}

/** A thick dithered bar chart: each bar is a dithered block, its height the value. */
@Composable
fun DitheredBars(
    values: List<Float>,
    modifier: Modifier = Modifier,
    color: Color,
    height: Dp = 30.dp,
) {
    if (values.isEmpty()) return
    Canvas(modifier = modifier.fillMaxWidth().height(height)) {
        val count = values.size
        val slot = size.width / count
        val bar = slot * 0.62f
        values.forEachIndexed { index, value ->
            val h = (value.coerceIn(0f, 1f) * size.height)
            val left = index * slot + (slot - bar) / 2f
            val top = size.height - h
            val step = 2f
            var y = top
            var row = 0
            while (y < size.height) {
                var x = left
                var column = 0
                while (x < left + bar) {
                    val level = 0.55f + 0.45f * (row % 4) / 3f
                    if (level > bayer(column, row, 4)) {
                        drawRect(color = color, topLeft = Offset(x, y), size = Size(step, step))
                    }
                    x += step
                    column++
                }
                y += step
                row++
            }
        }
    }
}

/** A segment meter: a row of cells, a fraction filled, and the value at the right. */
@Composable
fun SegmentMeter(
    fraction: Float,
    modifier: Modifier = Modifier,
    cells: Int = 14,
    color: Color,
    faint: Color,
) {
    Canvas(modifier = modifier.height(8.dp)) {
        val cell = size.width / cells
        val filled = (fraction.coerceIn(0f, 1f) * cells).toInt()
        for (index in 0 until cells) {
            drawRect(
                color = if (index < filled) color else faint,
                topLeft = Offset(index * cell, 0f),
                size = Size(cell - 1f, size.height),
            )
        }
    }
}

/**
 * A dithered object: a ring and a core printed as a dither, the way the references draw every
 * object on the panel. The density of the core is a real level, so the object is a reading.
 */
@Composable
fun DitherObject(
    level: Float,
    modifier: Modifier = Modifier,
    color: Color,
    cell: Dp = 2.dp,
) {
    Canvas(modifier = modifier) {
        val step = cell.toPx()
        val centre = Offset(size.width / 2f, size.height / 2f)
        val radius = minOf(size.width, size.height) / 2f - step
        val inner = radius * 0.45f
        val columns = (size.width / step).toInt()
        val rows = (size.height / step).toInt()
        for (y in 0 until rows) {
            for (x in 0 until columns) {
                val px = x * step + step / 2f
                val py = y * step + step / 2f
                val distance = kotlin.math.hypot(px - centre.x, py - centre.y)
                if (distance > radius) continue
                // The ring is solid, the core is dithered at the level: a filled object reads as a
                // printed shape rather than as a flat disc.
                val inRing = distance > inner
                val threshold = if (inRing) 0.15f else level
                if (threshold > bayer(x, y, 4)) {
                    drawRect(color = color, topLeft = Offset(x * step, y * step), size = Size(step, step))
                }
            }
        }
    }
}

/**
 * A halftone whose density follows a profile across the band: dots grow and shrink with the value
 * at that column, so the block carries a shape instead of being a flat field. Every value is a
 * reading, so the shape means something.
 */
@Composable
fun HalftoneProfile(
    values: List<Float>,
    modifier: Modifier = Modifier,
    spacing: Dp = 5.dp,
    color: Color,
) {
    if (values.isEmpty()) return
    Canvas(modifier = modifier) {
        val step = spacing.toPx()
        val columns = values.size
        val columnWidth = size.width / columns
        val rows = (size.height / step).toInt().coerceAtLeast(1)
        values.forEachIndexed { index, value ->
            val level = value.coerceIn(0.08f, 1f)
            // The dot's radius grows with the reading, so a tall value prints as a fat column of
            // dots and a low one as a thin line.
            val radius = (columnWidth / 2f) * level
            var row = 0
            var y = step / 2f
            while (row < rows) {
                drawCircle(
                    color = color,
                    radius = radius.coerceAtMost(step / 2f),
                    center = Offset(index * columnWidth + columnWidth / 2f, y),
                )
                y += step
                row++
            }
        }
    }
}

package app.uncomplace.capsule.eq

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

/**
 * The equalizer in the music card: the sound that is actually playing, drawn in one of three
 * shapes.
 *
 * It is honest about what it cannot do. With no capture permission, or on a phone that will not
 * open its output mix, the bars stay flat and a line says which grant is missing. Nothing here
 * animates on its own, because an equalizer that moves without sound is a lie about the music.
 */
@Composable
fun EqualizerDisplay(
    style: EqualizerStyle,
    playing: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val granted = remember(context) { VisualizerFeed.canCapture(context) }
    var levels by remember { mutableStateOf(FloatArray(EqualizerLevels.BANDS)) }
    var reason by remember { mutableStateOf<String?>(null) }

    DisposableEffect(playing, granted) {
        if (!playing) {
            levels = FloatArray(EqualizerLevels.BANDS)
            reason = null
            return@DisposableEffect onDispose { }
        }
        if (!granted) {
            levels = FloatArray(EqualizerLevels.BANDS)
            reason = "Allow audio access on the capsule's settings page for a live equalizer"
            return@DisposableEffect onDispose { }
        }
        val feed = VisualizerFeed { next -> levels = EqualizerLevels.smooth(levels, next) }
        reason = feed.start()
        onDispose { feed.stop() }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        val bar = MaterialTheme.colorScheme.primary
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(24.dp),
        ) {
            val count = levels.size
            when (style) {
                EqualizerStyle.Bars -> {
                    val gap = 2.dp.toPx()
                    val width = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
                    levels.forEachIndexed { index, level ->
                        val height = (level * size.height).coerceAtLeast(1.5f)
                        drawRoundRect(
                            color = bar,
                            topLeft = Offset(index * (width + gap), size.height - height),
                            size = Size(width, height),
                            cornerRadius = CornerRadius(width / 2f, width / 2f),
                        )
                    }
                }
                EqualizerStyle.Wave -> {
                    val path = Path()
                    levels.forEachIndexed { index, level ->
                        val x = if (count <= 1) 0f else index * size.width / (count - 1)
                        val y = size.height - level * size.height
                        if (index == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = bar,
                        style = Stroke(
                            width = 2.dp.toPx(),
                            cap = StrokeCap.Round,
                            join = StrokeJoin.Round,
                        ),
                    )
                }
                EqualizerStyle.Blocks -> {
                    val rows = 4
                    val gap = 2.dp.toPx()
                    val cellWidth = ((size.width - gap * (count - 1)) / count).coerceAtLeast(1f)
                    val cellHeight = ((size.height - gap * (rows - 1)) / rows).coerceAtLeast(1f)
                    levels.forEachIndexed { index, level ->
                        val lit = (level * rows).toInt()
                        for (row in 0 until lit.coerceIn(0, rows)) {
                            drawRect(
                                color = bar,
                                topLeft = Offset(
                                    index * (cellWidth + gap),
                                    size.height - (row + 1) * cellHeight - row * gap,
                                ),
                                size = Size(cellWidth, cellHeight),
                            )
                        }
                    }
                }
            }
        }
        val note = reason
        if (note != null) {
            Text(
                text = note,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

package app.uncomplace.ui.home

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.components.LocalLiquidBackdrop
import app.uncomplace.ui.components.liquidGlass
import app.uncomplace.ui.theme.LocalThemeset
import java.util.Calendar
import java.util.Locale

/**
 * The two glass tiles that open the Liquid Glass home, drawn to their launcher's own home screen:
 * an analogue clock and a month calendar, side by side in the first row, each with its name under
 * it. Their page is the reference for this: the clock is a dial with a hand for the hour and one
 * for the minute, and the calendar is the month's grid with today picked out.
 *
 * Both are drawn here rather than placed as Android widgets because the theme has to look like
 * their home on a phone with no widgets on it at all. A person's own widgets still sit above these
 * when they have any: this row is the theme's, not a replacement for the widget area.
 */
@Composable
fun GlassHomeTiles(
    now: Long,
    modifier: Modifier = Modifier,
) {
    val glass = LocalThemeset.current.glass
    val backdrop = LocalLiquidBackdrop.current
    val shape = RoundedCornerShape(26.dp)
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        GlassTile(
            label = "Clock",
            glass = glass,
            backdrop = backdrop,
            shape = shape,
            modifier = Modifier.weight(1f),
        ) {
            ClockDial(now = now, tint = MaterialTheme.colorScheme.onSurface)
        }
        GlassTile(
            label = "Calendar",
            glass = glass,
            backdrop = backdrop,
            shape = shape,
            modifier = Modifier.weight(1f),
        ) {
            MonthGrid(now = now, tint = MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun GlassTile(
    label: String,
    glass: app.uncomplace.data.GlassStyle,
    backdrop: dev.liquiddroid.portable.RuneBackdrop?,
    shape: androidx.compose.ui.graphics.Shape,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier = modifier) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f)
                .liquidGlass(glass = glass, shape = shape, backdrop = backdrop, cornerRadius = 26.dp)
                .padding(14.dp),
            contentAlignment = Alignment.Center,
        ) {
            content()
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
        )
    }
}

/** Their dial: a rim, twelve ticks, an hour hand and a minute hand, and nothing else. */
@Composable
private fun ClockDial(now: Long, tint: Color) {
    val calendar = remember(now) { Calendar.getInstance().apply { timeInMillis = now } }
    val hour = calendar.get(Calendar.HOUR)
    val minute = calendar.get(Calendar.MINUTE)
    val minuteAngle = minute * 6f
    val hourAngle = (hour + minute / 60f) * 30f
    Canvas(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
        val radius = size.minDimension / 2f
        val centre = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = tint.copy(alpha = 0.22f), radius = radius * 0.94f, style = Stroke(width = 1.5.dp.toPx()))
        for (tick in 0 until 12) {
            val angle = Math.toRadians(tick * 30.0 - 90.0)
            val outer = radius * 0.88f
            val inner = if (tick % 3 == 0) radius * 0.72f else radius * 0.80f
            drawLine(
                color = tint.copy(alpha = if (tick % 3 == 0) 0.85f else 0.45f),
                start = Offset(
                    centre.x + (kotlin.math.cos(angle) * inner).toFloat(),
                    centre.y + (kotlin.math.sin(angle) * inner).toFloat(),
                ),
                end = Offset(
                    centre.x + (kotlin.math.cos(angle) * outer).toFloat(),
                    centre.y + (kotlin.math.sin(angle) * outer).toFloat(),
                ),
                strokeWidth = if (tick % 3 == 0) 2.2.dp.toPx() else 1.2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        drawHand(centre, radius * 0.48f, hourAngle, 3.4.dp.toPx(), tint)
        drawHand(centre, radius * 0.70f, minuteAngle, 2.2.dp.toPx(), tint)
        drawCircle(color = tint, radius = 2.4.dp.toPx(), center = centre)
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawHand(
    centre: Offset,
    length: Float,
    degrees: Float,
    width: Float,
    tint: Color,
) {
    val angle = Math.toRadians(degrees.toDouble() - 90.0)
    drawLine(
        color = tint,
        start = centre,
        end = Offset(
            centre.x + (kotlin.math.cos(angle) * length).toFloat(),
            centre.y + (kotlin.math.sin(angle) * length).toFloat(),
        ),
        strokeWidth = width,
        cap = StrokeCap.Round,
    )
}

/** Their calendar tile: the month, the weekday letters, then the days with today picked out. */
@Composable
private fun MonthGrid(now: Long, tint: Color) {
    val calendar = remember(now) {
        Calendar.getInstance().apply {
            timeInMillis = now
            set(Calendar.DAY_OF_MONTH, 1)
        }
    }
    val monthName = remember(calendar) {
        calendar.getDisplayName(Calendar.MONTH, Calendar.LONG, Locale.getDefault()) ?: ""
    }
    val firstWeekday = (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7 // Monday first
    val daysInMonth = calendar.getActualMaximum(Calendar.DAY_OF_MONTH)
    val today = remember(now) { Calendar.getInstance().apply { timeInMillis = now }.get(Calendar.DAY_OF_MONTH) }
    val letters = listOf("M", "T", "W", "T", "F", "S", "S")

    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = monthName,
            style = MaterialTheme.typography.labelLarge,
            color = tint,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Row(modifier = Modifier.fillMaxWidth()) {
            letters.forEach { letter ->
                Text(
                    text = letter,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint.copy(alpha = 0.5f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val cells = firstWeekday + daysInMonth
        val rows = (cells + 6) / 7
        for (row in 0 until rows) {
            Row(modifier = Modifier.fillMaxWidth()) {
                for (column in 0 until 7) {
                    val index = row * 7 + column
                    val day = index - firstWeekday + 1
                    Box(
                        modifier = Modifier.weight(1f).aspectRatio(1f),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (day in 1..daysInMonth) {
                            if (day == today) {
                                Canvas(modifier = Modifier.fillMaxWidth().aspectRatio(1f)) {
                                    drawCircle(color = tint.copy(alpha = 0.9f), radius = size.minDimension / 2.2f)
                                }
                            }
                            Text(
                                text = day.toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (day == today) {
                                    MaterialTheme.colorScheme.background
                                } else {
                                    tint.copy(alpha = 0.8f)
                                },
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }
}

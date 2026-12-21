package app.uncomplace.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.uncomplace.data.ClockStyle
import app.uncomplace.data.Themeset
import app.uncomplace.ui.panel.PanelHeader
import app.uncomplace.ui.theme.LocalResolvedPalette
import androidx.compose.ui.platform.testTag

/**
 * The clearance between a drawn clock and the date under it, in dp.
 *
 * Stated as a number and held: the terminal clock's date used to sit inside the digits' last row,
 * and a date inside a clock is two things occupying the same pixels. A test measures this gap on a
 * rendered clock rather than trusting it.
 */
internal const val CLOCK_DATE_GAP_DP = 10

/**
 * The theme's clock, whichever of the seven things the theme says it is.
 *
 * This is the one place a clock is drawn, and both surfaces use it: the launcher's own home
 * screen and the preview inside the theme picker. That is the point. The preview used to carry
 * its own copy of the clock, so a change to the real one could leave the picture in the picker
 * showing a header the phone would never draw.
 *
 * `large`, `compact`, `mono` and `panel` set the time in the theme's face. `bitmap`, `ascii` and
 * `hairline` draw it: block cells, characters and thin segments. A theme that draws its own
 * digits is not a theme with a different font; it is a different clock, which is what the
 * theme is supposed to be able to say.
 */
@Composable
fun ThemeClock(
    themeset: Themeset,
    timeText: String,
    dateText: String,
    shortDateText: String,
    modifier: Modifier = Modifier,
    batteryPercent: Int? = null,
    charging: Boolean = false,
    /** The prefix of this clock's test tags, so two clocks on one screen can both be measured. */
    tag: String = "clock",
) {
    val clock = themeset.clock
    if (clock.placement == ClockStyle.PLACEMENT_NONE) return
    val palette = LocalResolvedPalette.current
    val onPlate = clock.plate == ClockStyle.PLATE_INK
    val ink = if (onPlate) palette.background else MaterialTheme.colorScheme.onSurface
    val scale = clock.scale.coerceIn(0.6f, 1.6f)
    val horizontal = when (clock.align) {
        "center" -> Alignment.CenterHorizontally
        "end" -> Alignment.End
        else -> Alignment.Start
    }
    val shape = RoundedCornerShape(themeset.surfaces.cornerRadiusDp.dp)
    val plate = when (clock.plate) {
        ClockStyle.PLATE_SURFACE -> Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 16.dp, vertical = 12.dp)

        ClockStyle.PLATE_INK -> Modifier
            .clip(shape)
            .background(MaterialTheme.colorScheme.onSurface)
            .padding(horizontal = 16.dp, vertical = 12.dp)

        else -> Modifier
    }

    Column(modifier = modifier.fillMaxWidth(), horizontalAlignment = horizontal) {
        Column(modifier = Modifier.fillMaxWidth().then(plate), horizontalAlignment = horizontal) {
            when (clock.style) {
                "bitmap" -> BlockClock(timeText, scale, ink, horizontal, Modifier.testTag("$tag-face"))
                "ascii" -> AsciiClock(timeText, scale, ink, horizontal, Modifier.testTag("$tag-face"))
                "hairline" -> HairlineClock(timeText, scale, ink, horizontal, Modifier.testTag("$tag-face"))
                "panel" -> PanelClock(
                    timeText = timeText,
                    dateText = shortDateText.uppercase(),
                    showDate = clock.showDate,
                    ink = ink,
                    batteryPercent = batteryPercent,
                    charging = charging,
                )

                "compact" -> Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = timeText,
                        style = scaled(MaterialTheme.typography.titleLarge, scale),
                        color = ink,
                        maxLines = 1,
                    )
                    if (clock.showDate) {
                        Text(
                            text = shortDateText.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.08.em),
                            color = ink,
                            maxLines = 1,
                            modifier = Modifier.padding(start = 10.dp, bottom = 4.dp),
                        )
                    }
                }

                else -> Column {
                    Text(
                        text = timeText,
                        style = scaled(MaterialTheme.typography.displayMedium, scale),
                        color = ink,
                        maxLines = 1,
                    )
                    if (clock.showDate) {
                        Text(
                            text = dateText.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.08.em),
                            color = ink,
                            maxLines = 1,
                        )
                    }
                }
            }
            if (clock.style != "panel" && clock.style != "compact" && clock.showDate &&
                (clock.style == "bitmap" || clock.style == "ascii" || clock.style == "hairline")
            ) {
                Spacer(Modifier.height(CLOCK_DATE_GAP_DP.dp))
                Text(
                    text = dateText.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 0.1.em),
                    color = ink,
                    maxLines = 1,
                    modifier = Modifier.testTag("$tag-date"),
                )
            }
        }
        if (clock.rule) {
            HorizontalDivider(
                thickness = 1.dp,
                color = ink.copy(alpha = 0.4f),
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

/** A typed role at the theme's clock scale. */
private fun scaled(style: TextStyle, scale: Float): TextStyle = if (scale == 1f) {
    style
} else {
    style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale)
}

/**
 * The instrument header: the time, a bar of the theme's accent, the date, over a rule.
 *
 * It carries the readings when the launcher has them and nothing when it does not, which is what
 * lets the preview draw the same header the phone draws.
 */
@Composable
private fun PanelClock(
    timeText: String,
    dateText: String,
    showDate: Boolean,
    ink: Color,
    batteryPercent: Int?,
    charging: Boolean,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        PanelHeader(
            time = timeText,
            date = if (showDate) dateText else "",
            batteryPercent = batteryPercent,
            charging = charging,
            network = null,
        )
        HorizontalDivider(thickness = 1.dp, color = ink.copy(alpha = 0.4f))
    }
}

/**
 * The time as blocks: each digit is five cells by seven, drawn as flat squares with a hairline
 * between them, so it reads as a bitmap display rather than as a font.
 */
@Composable
private fun BlockClock(
    timeText: String,
    scale: Float,
    ink: Color,
    align: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    val cell = 5.dp * scale
    Canvas(modifier = modifier.fillMaxWidth().height(cell * BlockDigits.ROWS)) {
        val c = cell.toPx()
        val advance = c * (BlockDigits.COLUMNS + 1)
        val colonWidth = c * 2f
        var total = 0f
        timeText.forEach { char -> total += if (char == ':') colonWidth else advance }
        var x = when (align) {
            Alignment.CenterHorizontally -> (size.width - total) / 2f
            Alignment.End -> size.width - total
            else -> 0f
        }
        timeText.forEach { char ->
            if (char == ':') {
                drawRect(ink, topLeft = Offset(x + c * 0.4f, y = c * 2f), size = Size(c, c))
                drawRect(ink, topLeft = Offset(x + c * 0.4f, y = c * 4.6f), size = Size(c, c))
                x += colonWidth
            } else {
                for (row in 0 until BlockDigits.ROWS) {
                    for (column in 0 until BlockDigits.COLUMNS) {
                        if (BlockDigits.isLit(char, column, row)) {
                            drawRect(
                                color = ink,
                                topLeft = Offset(x + column * c, row * c),
                                size = Size(c * 0.9f, c * 0.9f),
                            )
                        }
                    }
                }
                x += advance
            }
        }
    }
}

/**
 * The time in characters, three rows tall, in a monospaced face: what a terminal draws.
 *
 * The face is the platform's monospace and not the theme's own, because ASCII art only lines up
 * if every character is the same width, and a theme's display face is not.
 */
@Composable
private fun AsciiClock(
    timeText: String,
    scale: Float,
    ink: Color,
    align: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    // A terminal banner is five lines of characters, so the line box is the character cell and
    // nothing else: 1.0em leading is what makes the underscores of one line meet the pipes of the
    // next. Tighter leading overlapped them and the digits read as one smear.
    val size = 13f * scale
    val style = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = size.sp,
        lineHeight = size.sp,
        letterSpacing = 0.sp,
    )
    Text(
        text = AsciiDigits.lines(timeText).joinToString("\n"),
        style = style,
        color = ink,
        maxLines = AsciiDigits.ROWS,
        softWrap = false,
        overflow = TextOverflow.Clip,
        textAlign = when (align) {
            Alignment.CenterHorizontally -> TextAlign.Center
            Alignment.End -> TextAlign.End
            else -> TextAlign.Start
        },
        modifier = modifier.fillMaxWidth(),
    )
}

/**
 * The time as seven thin strokes a digit, with the unlit segments ghosted in.
 *
 * The ghost is what makes it a drawn display rather than a thin font: you can see the whole
 * figure the digit is made of, and only the lit part is ink.
 */
@Composable
private fun HairlineClock(
    timeText: String,
    scale: Float,
    ink: Color,
    align: Alignment.Horizontal,
    modifier: Modifier = Modifier,
) {
    val digitWidth = 22.dp * scale
    val digitHeight = 38.dp * scale
    val stroke = (1.5f * scale).dp
    Canvas(modifier = modifier.fillMaxWidth().height(digitHeight)) {
        val w = digitWidth.toPx()
        val h = digitHeight.toPx()
        val inset = w * 0.14f
        val gap = w * 0.4f
        val colonWidth = w * 0.3f
        var total = 0f
        timeText.forEach { char -> total += if (char == ':') colonWidth + gap else w + gap }
        var x = when (align) {
            Alignment.CenterHorizontally -> (size.width - total) / 2f
            Alignment.End -> size.width - total
            else -> 0f
        }
        val strokePx = stroke.toPx()
        val ghost = ink.copy(alpha = 0.12f)

        fun segment(from: Offset, to: Offset, lit: Boolean) {
            drawLine(
                color = if (lit) ink else ghost,
                start = from,
                end = to,
                strokeWidth = strokePx,
            )
        }
        timeText.forEach { char ->
            if (char == ':') {
                drawRect(ink, topLeft = Offset(x, h * 0.32f), size = Size(colonWidth, strokePx))
                drawRect(ink, topLeft = Offset(x, h * 0.62f), size = Size(colonWidth, strokePx))
                x += colonWidth + gap
            } else {
                // a: top, b: top right, c: bottom right, d: bottom, e: bottom left, f: top left,
                // g: middle. Clockwise from the top, which is the order SegmentDigits uses.
                segment(Offset(x + inset, 0f), Offset(x + w - inset, 0f), SegmentDigits.isLit(char, 0))
                segment(Offset(x + w, inset), Offset(x + w, h / 2f - inset), SegmentDigits.isLit(char, 1))
                segment(Offset(x + w, h / 2f + inset), Offset(x + w, h - inset), SegmentDigits.isLit(char, 2))
                segment(Offset(x + inset, h), Offset(x + w - inset, h), SegmentDigits.isLit(char, 3))
                segment(Offset(x, h / 2f + inset), Offset(x, h - inset), SegmentDigits.isLit(char, 4))
                segment(Offset(x, inset), Offset(x, h / 2f - inset), SegmentDigits.isLit(char, 5))
                segment(Offset(x + inset, h / 2f), Offset(x + w - inset, h / 2f), SegmentDigits.isLit(char, 6))
                x += w + gap
            }
        }
    }
}

package app.uncomplace.ui.panel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * The Windows XP set's bottom band: a taskbar, not a readout.
 *
 * Everything drawn here is original artwork in the idiom of a 2001 desktop taskbar: the bevels, the
 * green Start button, the quick launch strip and the recessed tray. None of it is Microsoft's
 * artwork and none of it is copied from a Windows installation; the shapes are drawn from
 * rectangles and the colours are this app's own. It is a likeness of a period, not a screenshot of
 * one.
 *
 * It is a band like the shared readout, not a skin on it: the home lays it out in the same pinned
 * column, so the grid's viewport ends above it exactly as it ends above the readout in every other
 * set, and the readout table and status line are not drawn in this set at all.
 */
@Composable
fun XpTaskbar(
    appCount: Int,
    clock: String,
    modifier: Modifier = Modifier,
) {
    val face = Color(0xFFD4D0C8)
    val light = Color(0xFFFFFFFF)
    val shade = Color(0xFF808080)
    val dark = Color(0xFF404040)
    val ink = Color(0xFF101010)
    Column(modifier = modifier.fillMaxWidth()) {
        // The bevel: one lit line along the top and one shadow along the bottom, which is what
        // makes a flat grey rectangle read as a raised bar rather than as a strip of colour.
        Box(Modifier.fillMaxWidth().height(1.dp).background(light))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(34.dp)
            .background(face),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StartButton(light = light, shade = shade, dark = dark, ink = ink)
        QuickLaunch(light = light, shade = shade, dark = dark, ink = ink)
        Box(modifier = Modifier.weight(1f)) {
            // The middle of a taskbar is where the open windows sit. This launcher has no window
            // list to put there, and an empty taskbar button would be a dead control, so the space
            // stays empty rather than pretending.
            Text(
                text = "",
                fontSize = 1.sp,
                color = Color.Transparent,
            )
        }
        Tray(clock = clock, light = light, shade = shade, dark = dark, ink = ink)
    }
        Box(Modifier.fillMaxWidth().height(1.dp).background(dark))
    }
}

@Composable
private fun StartButton(light: Color, shade: Color, dark: Color, ink: Color) {
    Row(
        modifier = Modifier
            .padding(start = 2.dp, top = 2.dp, bottom = 2.dp)
            .width(84.dp)
            .fillMaxHeight()
            .clip(RoundedCornerShape(topEnd = 9.dp, bottomEnd = 9.dp))
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF5DBB5D), Color(0xFF3F9B3F), Color(0xFF2C7A2C)),
                ),
            ),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Canvas(modifier = Modifier.size(14.dp)) { drawXpFlag() }
        Box(Modifier.width(6.dp))
        Text(
            text = "Start",
            color = Color.White,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/** Four tiles, tilted as a flag. Drawn, not imported: no Microsoft asset is in this app. */
private fun DrawScope.drawXpFlag() {
    val cell = size.minDimension / 3.2f
    val tiles = listOf(
        Color(0xFFE8453C) to Offset(0f, 0f),
        Color(0xFF7CB342) to Offset(cell * 1.05f, 0f),
        Color(0xFF2E86DE) to Offset(0f, cell * 1.05f),
        Color(0xFFF2C230) to Offset(cell * 1.05f, cell * 1.05f),
    )
    tiles.forEach { (colour, at) ->
        drawRect(colour, topLeft = at, size = Size(cell, cell))
    }
}

@Composable
private fun QuickLaunch(light: Color, shade: Color, dark: Color, ink: Color) {
    Row(
        modifier = Modifier
            .padding(start = 6.dp)
            .height(24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        // Three period glyphs: a window, an envelope, a monitor. Each is a handful of rectangles,
        // which is what a 16 pixel icon of that era was.
        Canvas(modifier = Modifier.size(16.dp)) {
            val u = size.minDimension / 16f
            drawRect(Color(0xFF3C81F3), topLeft = Offset(1 * u, 3 * u), size = Size(14 * u, 11 * u))
            drawRect(Color.White, topLeft = Offset(1 * u, 3 * u), size = Size(14 * u, 2 * u))
            drawRect(Color.White, topLeft = Offset(12 * u, 6 * u), size = Size(2 * u, 2 * u))
        }
        Canvas(modifier = Modifier.size(16.dp)) {
            val u = size.minDimension / 16f
            drawRect(Color(0xFFF2C230), topLeft = Offset(1 * u, 4 * u), size = Size(14 * u, 9 * u))
            drawLine(Color(0xFF8A6D1A), Offset(1 * u, 4 * u), Offset(8 * u, 9 * u), 1.5f * u)
            drawLine(Color(0xFF8A6D1A), Offset(15 * u, 4 * u), Offset(8 * u, 9 * u), 1.5f * u)
        }
        Canvas(modifier = Modifier.size(16.dp)) {
            val u = size.minDimension / 16f
            drawRect(Color(0xFF9AA0A6), topLeft = Offset(1 * u, 3 * u), size = Size(14 * u, 9 * u))
            drawRect(Color(0xFF2E86DE), topLeft = Offset(2 * u, 4 * u), size = Size(12 * u, 7 * u))
            drawRect(Color(0xFF9AA0A6), topLeft = Offset(5 * u, 12 * u), size = Size(6 * u, 2 * u))
        }
    }
}

@Composable
private fun Tray(clock: String, light: Color, shade: Color, dark: Color, ink: Color) {
    Row(
        modifier = Modifier
            .padding(end = 3.dp, top = 3.dp, bottom = 3.dp)
            .background(Color(0xFFC8C4BC))
            .padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        // Volume: a speaker with two arcs, the tray's own glyph at that size.
        Canvas(modifier = Modifier.size(13.dp)) {
            val u = size.minDimension / 13f
            drawRect(Color(0xFFE8E8E8), topLeft = Offset(1 * u, 4 * u), size = Size(4 * u, 5 * u))
            val path = androidx.compose.ui.graphics.Path().apply {
                moveTo(5 * u, 4 * u); lineTo(9 * u, 1 * u); lineTo(9 * u, 12 * u); lineTo(5 * u, 9 * u)
                close()
            }
            drawPath(path, Color(0xFFE8E8E8))
        }
        // Network: three bars of increasing height, which is what the tray showed then.
        Canvas(modifier = Modifier.size(13.dp)) {
            val u = size.minDimension / 13f
            drawRect(Color(0xFFE8E8E8), topLeft = Offset(1 * u, 8 * u), size = Size(3 * u, 4 * u))
            drawRect(Color(0xFFE8E8E8), topLeft = Offset(5 * u, 5 * u), size = Size(3 * u, 7 * u))
            drawRect(Color(0xFF808080), topLeft = Offset(9 * u, 2 * u), size = Size(3 * u, 10 * u))
        }
        Text(
            text = clock,
            color = ink,
            fontSize = 12.sp,
        )
    }
}

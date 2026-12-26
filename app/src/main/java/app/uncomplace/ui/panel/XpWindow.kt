package app.uncomplace.ui.panel

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * An XP-shaped window, drawn.
 *
 * Everything here is original artwork in the idiom of a 2001 window manager: the grey frame, the
 * blue gradient title bar, the three beveled buttons, the menu strip. None of it is Microsoft's
 * artwork and none of it is a screenshot of Windows. It is a likeness of a period.
 *
 * It is a picture, not a control. The folder window and the dialogs stacked inside it do nothing
 * when tapped, on purpose: a desktop on a phone is a joke about a desktop, and a fake window that
 * pretends to be a widget would be the dead control this app has spent the day removing.
 */
@Composable
fun XpWindow(
    title: String,
    modifier: Modifier = Modifier,
    menu: List<String> = listOf("File", "Edit", "View", "Help"),
    content: @Composable () -> Unit,
) {
    val frame = Color(0xFFD4D0C8)
    val light = Color(0xFFFFFFFF)
    val shade = Color(0xFF808080)
    val dark = Color(0xFF404040)
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(frame)
            .padding(2.dp),
    ) {
        // Title bar: the gradient is the whole of what makes this read as XP rather than as a grey
        // box, so it runs from the deep blue at the left to the pale blue at the right.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF0A246A), Color(0xFF3A6EA5), Color(0xFFA6CAF0)),
                    ),
                )
                .padding(start = 4.dp, end = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = title,
                color = Color.White,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
            )
            Box(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                WindowButton(kind = WindowButtonKind.MINIMISE, light = light, shade = shade, dark = dark)
                WindowButton(kind = WindowButtonKind.MAXIMISE, light = light, shade = shade, dark = dark)
                WindowButton(kind = WindowButtonKind.CLOSE, light = light, shade = shade, dark = dark)
            }
        }
        // Menu strip: the words a window of that era carried under its title.
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            menu.forEach { item ->
                Text(text = item, color = Color(0xFF101010), fontSize = 10.sp)
            }
        }
        // The client area, inset the way a beveled frame insets it.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color(0xFFF5F4EF))
                .padding(4.dp),
        ) {
            content()
        }
        // The bottom edge of the frame.
        Box(Modifier.fillMaxWidth().height(1.dp).background(dark))
    }
}

private enum class WindowButtonKind { MINIMISE, MAXIMISE, CLOSE }

@Composable
private fun WindowButton(kind: WindowButtonKind, light: Color, shade: Color, dark: Color) {
    Box(
        modifier = Modifier
            .size(14.dp)
            .background(Color(0xFFD4D0C8)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(14.dp)) {
            val u = size.minDimension / 14f
            // Bevel: lit on the top and left, shadowed on the bottom and right.
            drawRect(light, topLeft = Offset(0f, 0f), size = Size(14 * u, 1 * u))
            drawRect(light, topLeft = Offset(0f, 0f), size = Size(1 * u, 14 * u))
            drawRect(shade, topLeft = Offset(0f, 13 * u), size = Size(14 * u, 1 * u))
            drawRect(shade, topLeft = Offset(13 * u, 0f), size = Size(1 * u, 14 * u))
            drawGlyph(kind, u)
        }
    }
}

private fun DrawScope.drawGlyph(kind: WindowButtonKind, u: Float) {
    val ink = Color(0xFF101010)
    when (kind) {
        WindowButtonKind.MINIMISE -> drawRect(
            ink,
            topLeft = Offset(4 * u, 9 * u),
            size = Size(6 * u, 1.5f * u),
        )
        WindowButtonKind.MAXIMISE -> {
            drawRect(ink, topLeft = Offset(4 * u, 4 * u), size = Size(6 * u, 1.2f * u))
            drawRect(ink, topLeft = Offset(4 * u, 4 * u), size = Size(1.2f * u, 6 * u))
            drawRect(ink, topLeft = Offset(4 * u, 9 * u), size = Size(6 * u, 1.2f * u))
            drawRect(ink, topLeft = Offset(9 * u, 4 * u), size = Size(1.2f * u, 6 * u))
        }
        WindowButtonKind.CLOSE -> {
            for (i in 0 until 6) {
                drawRect(ink, topLeft = Offset((4 + i) * u, (4 + i) * u), size = Size(1.4f * u, 1.4f * u))
                drawRect(ink, topLeft = Offset((9 - i) * u, (4 + i) * u), size = Size(1.4f * u, 1.4f * u))
            }
        }
    }
}

/**
 * The gag: a folder window with three error dialogs stacked inside it, all drawn.
 *
 * The titles are the joke and they are ours. Nothing here is clickable and nothing here claims to
 * be: it is a picture of a desktop with a desktop's problems on it.
 */
@Composable
fun XpFolderWindow(modifier: Modifier = Modifier) {
    XpWindow(title = "My Documents", modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            XpErrorDialog("Task Failed Successfully", "The operation completed without success.")
            XpErrorDialog("Nothing Was Saved", "All changes were kept.")
            XpErrorDialog("No Errors Found", "Three errors were found.")
        }
    }
}

@Composable
private fun XpErrorDialog(title: String, body: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFFD4D0C8))
            .padding(2.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(18.dp)
                .background(
                    Brush.horizontalGradient(
                        listOf(Color(0xFF0A246A), Color(0xFF3A6EA5), Color(0xFFA6CAF0)),
                    ),
                )
                .padding(start = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(title, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        }
        Row(
            modifier = Modifier.padding(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // The dialog's own mark: a small drawn exclamation in a rounded box, not an icon font.
            Canvas(Modifier.size(16.dp)) {
                val u = size.minDimension / 16f
                drawRect(Color(0xFFE8E8E8), topLeft = Offset(0f, 0f), size = Size(16 * u, 16 * u))
                drawRect(Color(0xFF101010), topLeft = Offset(0f, 0f), size = Size(16 * u, 1 * u))
                drawRect(Color(0xFF101010), topLeft = Offset(0f, 15 * u), size = Size(16 * u, 1 * u))
                drawRect(Color(0xFF101010), topLeft = Offset(0f, 0f), size = Size(1 * u, 16 * u))
                drawRect(Color(0xFF101010), topLeft = Offset(15 * u, 0f), size = Size(1 * u, 16 * u))
                drawRect(Color(0xFF0A246A), topLeft = Offset(7 * u, 3 * u), size = Size(2 * u, 6 * u))
                drawRect(Color(0xFF0A246A), topLeft = Offset(7 * u, 11 * u), size = Size(2 * u, 2 * u))
            }
            Box(Modifier.width(6.dp))
            Text(body, color = Color(0xFF101010), fontSize = 9.sp)
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.End,
        ) {
            Box(
                modifier = Modifier
                    .width(52.dp)
                    .height(16.dp)
                    .background(Color(0xFFD4D0C8)),
                contentAlignment = Alignment.Center,
            ) {
                Text("OK", color = Color(0xFF101010), fontSize = 9.sp)
            }
        }
    }
}

/** A rounded grey pill that reads as a button of the period, used for the window's own footer. */
@Composable
fun XpButton(label: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .height(18.dp)
            .background(Color(0xFFD4D0C8), RoundedCornerShape(2.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, color = Color(0xFF101010), fontSize = 9.sp)
    }
}

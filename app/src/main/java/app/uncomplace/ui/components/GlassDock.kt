package app.uncomplace.ui.components

import android.graphics.Rect as AndroidRect
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.uncomplace.data.GlassStyle
import app.uncomplace.data.InstalledApp

/**
 * The dock: one sheet of the theme's glass across the foot of the screen.
 *
 * It is one piece of material, not a row of separate pills, so the whole strip refracts the
 * wallpaper behind it once and its rim runs round the outside. The apps inside it are set at the
 * concentric radius, which is the sheet's radius minus the sheet's own padding: one thickness of
 * glass, not a rounded box inside a rounded box.
 */
@Composable
fun GlassDock(
    apps: List<InstalledApp>,
    glass: GlassStyle,
    sheetRadiusDp: Float,
    iconSizeDp: Int,
    bottomInset: Dp,
    onLaunch: (InstalledApp, AndroidRect) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (apps.isEmpty()) return
    val pad = 12.dp
    // The radius the apps inside the sheet are set at: the sheet's, less its padding.
    val innerRadiusDp = (sheetRadiusDp - pad.value).coerceAtLeast(0f)
    LiquidGlassSurface(
        material = glass,
        // The dock is the sheet that has content under it: it bends the grid, not a bitmap.
        lens = true,
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .padding(bottom = bottomInset + 10.dp),
        cornerRadius = sheetRadiusDp.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(vertical = pad.value.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            apps.forEach { app ->
                var bounds by remember(app) { mutableStateOf(AndroidRect()) }
                Box(
                    modifier = Modifier
                        .onGloballyPositioned { coordinates ->
                            val position = coordinates.positionInWindow()
                            val size = coordinates.size
                            bounds = AndroidRect(
                                position.x.toInt(),
                                position.y.toInt(),
                                (position.x + size.width).toInt(),
                                (position.y + size.height).toInt(),
                            )
                        }
                        .clickable(onClickLabel = app.label) { onLaunch(app, bounds) },
                ) {
                    AppGlyph(app = app, side = iconSizeDp.dp, cornerRadius = innerRadiusDp.dp)
                }
            }
        }
    }
}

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
        material = sheetGlass(glass),
        // The dock is the sheet that has content under it: it bends the grid, not a bitmap.
        lens = true,
        modifier = modifier
            .fillMaxWidth()
            // Thirty-two a side. Sixteen made the sheet a pane, but it did not reach the content:
            // the blocks' own left border sits 75 px inside the rim there, and the band is 52 px,
            // so a straight border was still outside the only place the bend acts. At 32 the rim is
            // 84 px in, the band covers 84 to 136, and the border at 120 is inside it.
            .padding(horizontal = 32.dp)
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

/**
 * The sheet's own material numbers.
 *
 * A tile's band is measured against a 72dp icon; a sheet is four hundred pixels wide, and the same
 * nine dp of thickness on it is a hairline that bends nothing anyone can see. The band, the pull
 * at the rim and the colour fringe all go up together, and the rim and the edge highlight with
 * them: a wider band with a hairline highlight round it reads as a smear with a line on it.
 */
private fun sheetGlass(glass: GlassStyle): GlassStyle = glass.copy(
    thicknessDp = glass.thicknessDp * 2.2f,
    bendDp = glass.bendDp * 2.2f,
    splitDp = glass.splitDp * 1.8f,
    specular = (glass.specular * 1.15f).coerceAtMost(1f),
    counter = (glass.counter * 1.15f).coerceAtMost(1f),
    haze = (glass.haze * 1.6f).coerceAtMost(1f),
    shade = (glass.shade * 1.3f).coerceAtMost(1f),
)

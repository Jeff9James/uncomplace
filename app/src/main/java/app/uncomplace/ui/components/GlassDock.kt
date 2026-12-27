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
            // Sixteen a side: the sheet is a pane rather than a bar. The proof of the bend is not
            // bought by moving the product's inset; the content is moved for the frame instead.
            .padding(horizontal = 16.dp)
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
    // How far into the sheet the bend reaches, and the other half of the number: the shader
    // displaces by bend * (1 - depth/thickness)^2, so at 1.6 dp the push is 4.2 px at the rim and
    // only 1.0 px twenty-three pixels in at the old reach of 17.6 dp. That reach is shorter than
    // the distance at which content actually crosses the rim, so the band read as a rim with a
    // painted body even once the lens ran. Doubled, the same rim value holds 2.6 px twenty pixels
    // in, which is the two to three the frame is supposed to show.
    thicknessDp = glass.thicknessDp * 4.4f,
    // The sheet's bend is set in dp, not scaled from the tile's, because the sheet is the only
    // surface that runs the lens and the only one whose displacement is ever seen. The shader
    // displaces by bend * (1 - depth/thickness)^2, so 1.6 dp is 4.2 px at the rim and about
    // 2.6 px ten pixels in at a 420 dpi panel: the two to three pixels that read as glass
    // without turning a label into soup. Scaled from the theme's 22 dp it was 127 px at the rim,
    // which is a funhouse mirror, and it had never run to show it.
    bendDp = 1.6f,
    splitDp = glass.splitDp * 1.8f,
    specular = (glass.specular * 1.15f).coerceAtMost(1f),
    counter = (glass.counter * 1.15f).coerceAtMost(1f),
    haze = (glass.haze * 1.6f).coerceAtMost(1f),
    shade = (glass.shade * 1.3f).coerceAtMost(1f),
)

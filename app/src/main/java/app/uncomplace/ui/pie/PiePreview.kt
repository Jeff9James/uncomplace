package app.uncomplace.ui.pie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.PieRing
import app.uncomplace.data.PieSetup
import kotlin.math.min

/**
 * The pie, drawn in the app's own window so it can be seen without a permission and without a
 * gesture.
 *
 * The ring on the home screen only appears when the handle is dragged, so the settings page that
 * configures it showed nothing at all of what it was configuring - and when the ring did not
 * appear on the home screen there was nothing to compare it with. This draws the same ring, from
 * the same composable, open, at the size the setup asks for, beside the handle that opens it.
 */
@Composable
fun PiePreview(
    setup: PieSetup,
    ring: PieRing,
    apps: List<InstalledApp>,
    recent: List<String>,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val items = resolve(context, setup, ring, apps, recent)
    val colors = pieColors(setup)

    BoxWithConstraints(modifier = modifier, contentAlignment = Alignment.Center) {
        val sidePx = with(density) { min(maxWidth.value, maxHeight.value) }
        // The ring's own diameter, in the preview's pixels, capped so the drawing fits the box.
        val ringPx = with(density) { setup.sizeDp.dp.toPx() }
        val scale = if (ringPx > sidePx) sidePx / ringPx else 1f
        val radiusPx = ringPx * scale / 2f
        val holePx = with(density) { setup.holeDp.dp.toPx() } * scale
        val center = Offset(
            with(density) { maxWidth.toPx() } / 2f,
            with(density) { maxHeight.toPx() } / 2f,
        )

        PieRing(
            center = center,
            radiusPx = radiusPx,
            holePx = holePx,
            gapDeg = setup.gapDeg.toFloat(),
            items = items,
            selected = -1,
            progress = 1f,
            colors = colors,
            ringName = ring.name,
            modifier = Modifier.fillMaxSize(),
        )
        // The handle, at the edge it would be on the home screen.
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val thickness = 6.dp.toPx()
                val x = if (setup.side == app.uncomplace.data.PieSide.LEFT) {
                    thickness
                } else {
                    size.width - thickness
                }
                drawRoundRect(
                    color = colors.handle.copy(alpha = setup.handleOpacity),
                    topLeft = Offset(x - thickness / 2f, size.height * setup.handlePosition - 60.dp.toPx()),
                    size = androidx.compose.ui.geometry.Size(thickness, 120.dp.toPx()),
                    cornerRadius = androidx.compose.ui.geometry.CornerRadius(thickness / 2f),
                )
            }
        }
    }
}

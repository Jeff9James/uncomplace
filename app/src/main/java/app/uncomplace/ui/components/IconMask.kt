package app.uncomplace.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * The one mask, and the one scale, that every app icon in the launcher is drawn through.
 *
 * There is a single radius in this file on purpose. Icons were being masked twice - once by the
 * tile and again by a second rounded shape around the artwork, with a plate colour in the gap -
 * so every icon on the phone came out as a plate with a ring around it and its own artwork shrunk
 * inside. A launcher does not draw a border around an app's icon. The platform masks the icon
 * once, and so does this.
 *
 * The numbers are the platform's, not taste:
 *
 * - [CORNER_FRACTION]: Android's adaptive icon mask is a rounded square whose corner is 22.5% of
 *   the icon's side. One value, used for every icon including legacy artwork, the fallback tile
 *   and the placeholder.
 * - [ADAPTIVE_ZOOM]: an adaptive icon is drawn on a 108dp canvas whose outer 18dp on every side is
 *   parallax margin. The mask covers the central 72dp, so the artwork is drawn at 108/72 of the
 *   cell. Without it the whole canvas is squeezed into the mask, which leaves the app's own
 *   background layer showing as a margin around its foreground and makes every icon look small.
 * - [LEGACY_SCALE]: legacy artwork has no parallax margin, so it is drawn at the cell's own size.
 */
object IconGeometry {

    /** The platform's corner: 22.5% of the icon's side. */
    const val CORNER_FRACTION = 0.225f

    /** 108dp canvas masked to its central 72dp. */
    const val ADAPTIVE_ZOOM = 108f / 72f

    /** Legacy artwork fills the cell: it has no parallax margin to allow for. */
    const val LEGACY_SCALE = 1f

    fun radiusPx(sidePx: Int): Float = sidePx * CORNER_FRACTION

    /** The mask as a Compose shape, for clipping the tile that draws the composed icon. */
    fun shape(sideDp: Float): Shape = RoundedCornerShape((sideDp * CORNER_FRACTION).dp)

    /** The same radius in whole pixels, which is what the bitmap composition clips with. */
    fun radiusPxRounded(sidePx: Int): Int = radiusPx(sidePx).roundToInt()
}

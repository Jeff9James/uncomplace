package app.uncomplace.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.RectangleShape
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

    /**
     * An adaptive icon's 108dp canvas IS the icon box: the mask is applied to the whole canvas and
     * the inner 72dp is the design safe zone, not a smaller box to be blown up. Drawing it at
     * 108/72 pushed every mark that reaches its own edge past the mask, which is what cut Gmail's
     * M, Discord's face and Google's G on his screen.
     */
    const val ADAPTIVE_ZOOM = 1f

    /** The design safe zone inside an adaptive icon's canvas: 72 of 108. */
    const val SAFE_ZONE_FRACTION = 72f / 108f

    /** The margin the safe zone leaves at each edge of the icon box: 18 of 108, 16.7%. */
    const val SAFE_ZONE_MARGIN_FRACTION = (1f - SAFE_ZONE_FRACTION) / 2f

    /** Legacy artwork fills the cell: it has no parallax margin to allow for. */
    const val LEGACY_SCALE = 1f

    fun radiusPx(sidePx: Int): Float = sidePx * CORNER_FRACTION

    /**
     * The radius a set actually draws with. The platform's 22.5% is right for a modern icon and
     * wrong for a set whose icons are bitmaps: a square tile whose artwork is a rounded square
     * cannot be made square by filling behind it, because the clip that rounds the artwork rounds
     * the fill as well. A set that asks for no corner radius gets no corner at all.
     */
    fun radiusPx(sidePx: Int, cornerRadiusDp: Float): Float =
        if (cornerRadiusDp <= 0f) 0f else sidePx * CORNER_FRACTION

    /** The same, as a Compose shape for clipping the tile. */
    fun shape(sideDp: Float, cornerRadiusDp: Float): Shape =
        if (cornerRadiusDp <= 0f) RectangleShape else RoundedCornerShape((sideDp * CORNER_FRACTION).dp)

    /** The mask as a Compose shape, for clipping the tile that draws the composed icon. */
    fun shape(sideDp: Float): Shape = RoundedCornerShape((sideDp * CORNER_FRACTION).dp)

    /** The same radius in whole pixels, which is what the bitmap composition clips with. */
    fun radiusPxRounded(sidePx: Int): Int = radiusPx(sidePx).roundToInt()
}

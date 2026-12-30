package app.uncomplace.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.uncomplace.data.GlassStyle
import kotlinx.coroutines.delay
import dev.liquiddroid.portable.RuneBackdrop
import dev.liquiddroid.portable.rememberRuneBackdrop
import dev.liquiddroid.portable.runeGlass
import dev.liquiddroid.portable.runeSource

/**
 * The LiquidDroid glass, as this app draws it.
 *
 * The optics are theirs: `RuneBackdrop.kt`, vendored unchanged from
 * https://github.com/NiladriHazra/LiquidDroid under Apache 2.0 (see NOTICE). What this file adds is
 * the join between their Compose path and a themeset:
 *
 *  - one recorded source layer per screen, provided down the tree, because their glass samples the
 *    screen behind it rather than the window's own content;
 *  - a shape, a tint and a fallback read from the theme's `glass` block;
 *  - nothing else. There is no lens of ours here, no per-surface reach, no floor, and no numbers of
 *    ours inside their effect.
 */
val LocalLiquidBackdrop = compositionLocalOf<RuneBackdrop?> { null }

/** The one source layer a glass theme records: the wallpaper and the page behind its panes. */
@Composable
fun rememberLiquidBackdrop(): RuneBackdrop = rememberRuneBackdrop()

/**
 * Records this composable into the glass source. Put it on the thing that should be seen through
 * the panes - the wallpaper and the page - and nowhere else.
 */
fun Modifier.liquidSource(backdrop: RuneBackdrop?): Modifier =
    if (backdrop == null) this else runeSource(backdrop)

/**
 * One pane of glass over the recorded source.
 *
 * Below API 33 their own fallback draws: the theme's fallback colour, their shine and their border,
 * which is what their library does on those devices and is not a degradation invented here.
 */
@Composable
fun Modifier.liquidGlass(
    glass: GlassStyle,
    shape: Shape,
    backdrop: RuneBackdrop?,
    /** The shape's own corner, so the lift is drawn to the same outline. Null means a capsule. */
    cornerRadius: Dp? = null,
): Modifier {
    if (!glass.draws()) return this
    // What the pane can see, once it has had a frame to settle: their effect needs a recorded layer
    // with a known origin, and a pane that draws its fallback colour looks exactly like a pane
    // whose material did not load. One line per pane, so a frame with flat tiles can be read
    // against the state the panes were in when it was taken.
    LaunchedEffect(backdrop) {
        if (backdrop != null) {
            delay(1500)
            android.util.Log.i(
                "uncomplace",
                "glass pane: origin=" + backdrop.origin + " recording=" + backdrop.recording,
            )
        }
    }
    val tint = remember(glass.tint) { parseColorOr(glass.tint, Color.Transparent) }
    val fallback = remember(glass.fallback) { parseColorOr(glass.fallback, Color(0xCC101014)) }
    // Their panes sit above the ground rather than on it, and the lift is the shadow. Their own
    // library draws it for the recipes; the pane they vendored does not, so it is added here,
    // outside the clip so it can fall past the pane's edge.
    // Their panes carry a box-shadow stack; the vendored pane draws none, and both a Compose
    // elevation shadow and a blurred mask measured as no darkening at all under a card on the
    // emulator. So the lift is drawn as a few concentric rounded rects with falling alpha, which
    // renders the same on any GPU: an edge that fades instead of a line that is or is not there.
    return this
        .drawBehind {
            val radius = cornerRadius?.toPx() ?: (size.height / 2f)
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG)
            drawIntoCanvas { canvas ->
                val native = canvas.nativeCanvas
                native.save()
                native.translate(0f, 3.dp.toPx())
                for (step in 6 downTo 1) {
                    val grow = step * 1.6.dp.toPx()
                    paint.color = android.graphics.Color.argb(9, 0, 0, 0)
                    native.drawRoundRect(
                        -grow,
                        -grow,
                        size.width + grow,
                        size.height + grow,
                        radius + grow,
                        radius + grow,
                        paint,
                    )
                }
                native.restore()
            }
        }
        .runeGlass(
            backdrop = backdrop,
            shape = shape,
            tint = tint,
            fallback = fallback,
            blur = glass.blurDp.dp,
        )
        // The pane's own border is stroked on the outline and half of it falls outside the clip,
        // which is why it measured one luminance step over the ground. Their shine is drawn again
        // here, inside the clip, at their own stops: white .38 at the start, .08 at 36 per cent,
        // black .055 at 70 and white .22 at the end.
        .drawWithContent {
            drawContent()
            val stroke = 1.dp.toPx()
            val inset = stroke / 2f
            val shine = androidx.compose.ui.graphics.Brush.linearGradient(
                0f to Color.White.copy(alpha = .38f),
                .36f to Color.White.copy(alpha = .08f),
                .7f to Color.Black.copy(alpha = .055f),
                1f to Color.White.copy(alpha = .22f),
                end = androidx.compose.ui.geometry.Offset(size.width, size.height),
            )
            // The theme's own shape, inset by half the stroke so the whole 1dp lands inside the
            // clip. A capsule radius here would draw a circle inside a card that is not a capsule.
            val outline = shape.createOutline(size, layoutDirection, this)
            translate(inset, inset) {
                scale(
                    scaleX = (size.width - stroke) / size.width,
                    scaleY = (size.height - stroke) / size.height,
                    pivot = androidx.compose.ui.geometry.Offset.Zero,
                ) {
                    drawOutline(
                        outline = outline,
                        brush = shine,
                        style = Stroke(stroke),
                    )
                }
            }
        }
}

/** A theme's corner radius, as the shape their modifier clips and refracts to. */
fun liquidShape(radiusDp: Dp): Shape = RoundedCornerShape(radiusDp)

/** #RRGGBB or #AARRGGBB, and a stated fallback rather than a crash when a theme writes nonsense. */
internal fun parseColorOr(value: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(value))
}.getOrDefault(fallback)

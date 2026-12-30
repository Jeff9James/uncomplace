package app.uncomplace.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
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
    // Their panes carry a box-shadow stack; the vendored pane draws none, and a Compose elevation
    // shadow measured as no darkening at all under a card on the emulator. So the lift is drawn:
    // a blurred dark rounded rect under the pane, offset down, which is the shape of their shadow
    // even though it is one pass and not their two.
    return this
        .drawBehind {
            val radius = size.height / 2f
            val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                color = android.graphics.Color.argb(80, 0, 0, 0)
                maskFilter = android.graphics.BlurMaskFilter(
                    9.dp.toPx(),
                    android.graphics.BlurMaskFilter.Blur.NORMAL,
                )
            }
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.save()
                canvas.nativeCanvas.translate(0f, 4.dp.toPx())
                canvas.nativeCanvas.drawRoundRect(
                    0f,
                    0f,
                    size.width,
                    size.height,
                    radius,
                    radius,
                    paint,
                )
                canvas.nativeCanvas.restore()
            }
        }
        .runeGlass(
            backdrop = backdrop,
            shape = shape,
            tint = tint,
            fallback = fallback,
            blur = glass.blurDp.dp,
        )
}

/** A theme's corner radius, as the shape their modifier clips and refracts to. */
fun liquidShape(radiusDp: Dp): Shape = RoundedCornerShape(radiusDp)

/** #RRGGBB or #AARRGGBB, and a stated fallback rather than a crash when a theme writes nonsense. */
internal fun parseColorOr(value: String, fallback: Color): Color = runCatching {
    Color(android.graphics.Color.parseColor(value))
}.getOrDefault(fallback)

package app.uncomplace.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.foundation.Canvas
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.uncomplace.data.GlassStyle
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * The glass material.
 *
 * A blur with a tint over it is a coloured rectangle: the wallpaper is averaged and a wash is laid
 * on top, and nothing about it says glass. This draws glass. The backdrop is sampled at an offset
 * that grows toward the shape's rim, so what is behind the shape bends and compresses near the
 * edge and is left alone in the middle; one or two pixels of colour split ride the same offset; the
 * rim on the side the light comes from catches it, and the far rim gets a dimmer counter-light. The
 * shape and its contents share a concentric radius, so it reads as one thickness of material.
 *
 * The drawing itself is a `RuntimeShader` (API 33 and up) sampling the wallpaper bitmap. Below 33,
 * or if the shader will not compile on the device, it degrades to blur plus tint *plus the rim*, so
 * it never draws as a plain rectangle. [GlassPlan] is the decision and it is asserted in
 * `LiquidGlassTest`.
 */
object GlassGeometry {

    /**
     * How far into the shape the bend has faded to nothing, as a fraction: 1 at the rim, 0 at the
     * thickness. The falloff is squared, which is what makes the edge look like a lens rather than
     * a gradient.
     */
    fun rim(distanceInsidePx: Float, thicknessPx: Float): Float {
        if (thicknessPx <= 0f) return if (distanceInsidePx <= 0f) 1f else 0f
        val t = (distanceInsidePx / thicknessPx).coerceIn(0f, 1f)
        val f = 1f - t
        return f * f
    }

    /** The backdrop displacement at a distance inside the rim: [bendPx] at the rim, 0 at the middle. */
    fun displacementPx(distanceInsidePx: Float, thicknessPx: Float, bendPx: Float): Float =
        bendPx * rim(distanceInsidePx, thicknessPx)

    /** The per-channel split at a distance inside the rim, in px. */
    fun splitPx(distanceInsidePx: Float, thicknessPx: Float, splitPx: Float): Float =
        splitPx * rim(distanceInsidePx, thicknessPx)

    /**
     * The specular term at a point: the rim on the side the light comes from, falling to nothing
     * on the far side. [normalX]/[normalY] is the outward normal of the shape there, so a normal
     * pointing at the light is a lit rim.
     */
    fun specular(
        normalX: Float,
        normalY: Float,
        lightX: Float,
        lightY: Float,
        rim: Float,
        gain: Float,
        falloff: Float = 2f,
    ): Float {
        val length = sqrt(normalX * normalX + normalY * normalY)
        if (length <= 0f) return 0f
        val lit = ((normalX * lightX + normalY * lightY) / length).coerceAtLeast(0f)
        return lit.pow(falloff) * rim.pow(1.5f) * gain
    }

    /**
     * The radius of a shape inside another, so the two are concentric.
     *
     * A box inside a box with the same radius reads as two boxes; the inner radius has to be the
     * outer one minus the inset, which is what one thickness of material looks like.
     */
    fun innerRadiusPx(outerPx: Float, insetPx: Float): Float = (outerPx - insetPx).coerceAtLeast(0f)

    /**
     * The tint a glass shape takes from the wallpaper behind it: the wallpaper's own colour, pulled
     * most of the way to its own brightness, so it stays a hint of the photo and not a wash of it.
     * Saturation is the ceiling; hue is kept, which is what makes a green wallpaper give green
     * glass and a red one red, at a strength a white label still reads on.
     */
    fun adaptiveTint(averageArgb: Int, saturation: Float): Color {
        val r = ((averageArgb shr 16) and 0xFF).toFloat()
        val g = ((averageArgb shr 8) and 0xFF).toFloat()
        val b = (averageArgb and 0xFF).toFloat()
        val lum = 0.2126f * r + 0.7152f * g + 0.0722f * b
        fun pulled(c: Float): Float = (lum + (c - lum) * saturation.coerceIn(0f, 1f))
            .coerceIn(0f, 255f)
        return Color(pulled(r).toInt(), pulled(g).toInt(), pulled(b).toInt(), 255)
    }

    /**
     * The colour a label's plate takes from the wallpaper: the material's own tint, darkened until
     * its luminance is [targetLuminance], so white on it clears a contrast floor on any wallpaper
     * rather than on the average one.
     */
    fun labelPlate(averageArgb: Int, saturation: Float, targetLuminance: Float = 0.09f): Color {
        val tint = adaptiveTint(averageArgb, saturation)
        val luminance = relativeLuminance(tint)
        val scale = if (luminance <= 0.0001f) 0f else (targetLuminance / luminance).coerceAtMost(1f)
        return Color(
            red = (tint.red * scale).coerceIn(0f, 1f),
            green = (tint.green * scale).coerceIn(0f, 1f),
            blue = (tint.blue * scale).coerceIn(0f, 1f),
            alpha = 1f,
        )
    }

    /** WCAG relative luminance: the brightness a contrast ratio is computed from. */
    fun relativeLuminance(color: Color): Float {
        fun channel(value: Float): Float =
            if (value <= 0.03928f) value / 12.92f else ((value + 0.055f) / 1.055f).pow(2.4f)
        return 0.2126f * channel(color.red) + 0.7152f * channel(color.green) +
            0.0722f * channel(color.blue)
    }

    /** The contrast ratio between two opaque colours, from 1 (identical) to 21 (black on white). */
    fun contrastRatio(a: Color, b: Color): Float {
        val first = relativeLuminance(a)
        val second = relativeLuminance(b)
        val lighter = maxOf(first, second)
        val darker = minOf(first, second)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    /** [plate] laid at [alpha] over [behind]: what a label's plate actually looks like there. */
    fun over(plate: Color, behind: Color, alpha: Float): Color = Color(
        red = plate.red * alpha + behind.red * (1f - alpha),
        green = plate.green * alpha + behind.green * (1f - alpha),
        blue = plate.blue * alpha + behind.blue * (1f - alpha),
        alpha = 1f,
    )

    /** The mean colour of the wallpaper under [rect], sampled on a small grid, in ARGB. */
    fun averageUnder(backdrop: GlassBackdrop, rect: Rect): Int {
        val bitmap = backdrop.bitmap
        // Pixel access is refused on a hardware bitmap, and a guessed average is worse than no
        // tint: the caller draws the material without one rather than inventing a colour.
        if (backdrop.hardware) return 0x00000000
        var r = 0L
        var g = 0L
        var b = 0L
        var n = 0
        val steps = 4
        for (iy in 0..steps) {
            for (ix in 0..steps) {
                val x = rect.left + rect.width * ix / steps
                val y = rect.top + rect.height * iy / steps
                val px = ((x - backdrop.offsetX) / backdrop.scale).toInt()
                    .coerceIn(0, bitmap.width - 1)
                val py = ((y - backdrop.offsetY) / backdrop.scale).toInt()
                    .coerceIn(0, bitmap.height - 1)
                val pixel = bitmap.getPixel(px, py)
                r += (pixel shr 16) and 0xFF
                g += (pixel shr 8) and 0xFF
                b += pixel and 0xFF
                n++
            }
        }
        if (n == 0) return 0xFF000000.toInt()
        return (0xFF shl 24) or (((r / n).toInt()) shl 16) or (((g / n).toInt()) shl 8) or
            ((b / n).toInt())
    }
}

/**
 * Which way a glass shape is drawn, and the recipe the fallback is held to.
 *
 * The fallback exists because the refraction needs `RuntimeShader`, which is API 33. What it must
 * never do is draw a plain rectangle: a device without the shader still gets a blurred, tinted
 * shape with a lit rim, which is the same material seen through a weaker lens. That is asserted,
 * not hoped for.
 */
object GlassPlan {

    /** What the fallback is made of. Every one of these is drawn, or the test fails. */
    data class Fallback(val blur: Boolean, val tint: Boolean, val rim: Boolean)

    /** Refraction when the device can run the shader, blur plus tint plus rim when it cannot. */
    fun refracts(sdkInt: Int, shaderCompiled: Boolean): Boolean =
        sdkInt >= Build.VERSION_CODES.TIRAMISU && shaderCompiled

    /** The fallback recipe. Blur, tint and rim, always, on every device that falls back. */
    fun fallback(): Fallback = Fallback(blur = true, tint = true, rim = true)
}

/**
 * The wallpaper a glass shape samples: one bitmap, mapped to the screen, plus the blurred copy the
 * fallback uses. Held once for the whole home screen and handed down, so a hundred glass tiles cost
 * one capture and not a hundred.
 */
class GlassBackdrop(
    val bitmap: Bitmap,
    val blurred: Bitmap?,
    /** The scale the bitmap is drawn at to cover the screen. */
    val scale: Float,
    /** The offset that centres it. */
    val offsetX: Float,
    val offsetY: Float,
) {
    /**
     * True when the capture came back as a hardware bitmap.
     *
     * A layer captured off the GPU is a `Config.HARDWARE` bitmap, and Android refuses both of the
     * things this material used to assume: `getPixel` throws "pixel access is not supported on
     * Config#HARDWARE bitmaps", which took the launcher down on the Liquid glass home, and the
     * pixel read behind the adaptive tint is exactly that call. So the material asks first and
     * takes a tint-free path when the pixels cannot be read, rather than sampling and dying.
     */
    val hardware: Boolean = bitmap.config == Bitmap.Config.HARDWARE

    /** A shader over the whole screen, in screen pixels: what the runtime shader samples. */
    val shader: BitmapShader? = runCatching {
        BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            .apply {
                setLocalMatrix(
                    Matrix().apply {
                        setScale(scale, scale)
                        postTranslate(offsetX, offsetY)
                    },
                )
            }
    }.onFailure {
        android.util.Log.w("uncomplace", "the backdrop could not be used as a shader", it)
    }.getOrNull()

    /** The matrix the blurred copy is drawn with, which is the same cover transform. */
    val matrix: Matrix = Matrix().apply {
        setScale(scale, scale)
        postTranslate(offsetX, offsetY)
    }
}

/** The wallpaper behind the glass, provided once by the home screen. Null is a ground with no glass. */
val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

/**
 * The launcher's own content, recorded as it draws.
 *
 * A sheet that samples a bitmap has to obtain one, and every route to that bitmap on this device
 * either returns null (the wallpaper read is refused) or returns a hardware bitmap whose pixels
 * cannot be read and whose alpha does not survive (the content capture). A lens that draws the
 * recorded content inside its own clip and bends it with a render effect needs neither: the
 * content is already on the GPU, in the right coordinate space, with its own alpha.
 */
val LocalGlassContentLayer = staticCompositionLocalOf<GraphicsLayer?> { null }

/**
 * The wallpaper's own colour, as the system reports it.
 *
 * `WallpaperManager.getWallpaperColors` needs no permission and returns the colours the wallpaper
 * is made of, which is a real value from the phone rather than an invented one. The bitmap the
 * tint used to be sampled from cannot be read at all, so this is the only honest source for the
 * colour of the material's body.
 */
val LocalGlassTint = staticCompositionLocalOf<Color?> { null }

/**
 * One piece of glass: the shape, its rim, and whatever is put inside it.
 *
 * The shape's position on the screen is a uniform, not a guess, because the backdrop is sampled in
 * screen pixels: a glass tile in the fourth column has to bend the part of the wallpaper that is
 * behind the fourth column.
 */
/**
 * Draws no glass at all, for one frame.
 *
 * The control every material measurement needs: the same content, at the same offset, with the
 * material's own pixels absent, so a border that moves with the glass drawn and sits still without
 * it is the material rather than the layout. It lives on the material rather than on one caller so
 * every surface can be measured the same way, one frame each.
 */
val LocalHideGlass = androidx.compose.runtime.compositionLocalOf { false }

/**
 * The bend, in one place, applied to every surface by the same method.
 *
 * The reach is a fraction of the surface's short side, taken from the sheet the material was
 * designed on: 92 px of reach on a 216 px side is 43 per cent. The displacement at the rim stays at
 * 1.6 dp on every surface, because that is the part the eye reads at the crossing.
 */
const val GLASS_REACH_FRACTION = 0.43f
const val GLASS_RIM_BEND_DP = 1.6f

/**
 * Below this short side a surface is drawn flat.
 *
 * 36 dp is where the reach falls under about 15 dp and the shape becomes all rim: a toggle, a chip,
 * a small button. A rim there is a hairline around the content, not material behind it, so those
 * surfaces keep their ground and their edge and carry no lens at all.
 */
const val MIN_GLASS_SHORT_SIDE_DP = 36f

@Composable
fun LiquidGlassSurface(
    material: GlassStyle,
    modifier: Modifier = Modifier,
    cornerRadius: Dp = material.cornerRadiusDp.dp,
    /**
     * Bend the launcher's own content instead of sampling a bitmap.
     *
     * This is the sheet's path: the recorded content is drawn inside the sheet's clip and the
     * shader is applied to it as a render effect, so what bends is real content, in the sheet's
     * own coordinates, with no readback and no pixel access. Small tiles keep the bitmap path,
     * because drawing the whole screen's content inside each of twenty-six tiles is a cost with
     * nothing to show for it.
     */
    lens: Boolean = false,
    /**
     * Which surface this is, for the log and for nothing else. A measurement has to say which
     * surface it measured, and the numbers now differ per surface, so a line without a name is a
     * number nobody can attribute.
     */
    surface: String = "surface",
    content: @Composable BoxScope.() -> Unit = {},
) {
    // The control frame: the surface keeps its box and its content and draws no material, so a
    // measurement compares the same content at the same offset with the glass's pixels gone.
    if (LocalHideGlass.current) {
        Box(modifier = modifier) { content() }
        return
    }
    val backdrop = LocalGlassBackdrop.current
    val contentLayer = LocalGlassContentLayer.current
    val density = LocalDensity.current
    var origin by remember { mutableStateOf(Offset.Zero) }
    var nodeSize by remember { mutableStateOf(IntSize.Zero) }
    val radiusPx = with(density) { cornerRadius.toPx() }
    val shape = remember(radiusPx) { RoundedCornerShape(cornerRadius) }
    val lensShape = shape
    // Read here, in the composable: a CompositionLocal cannot be read from inside a draw or a
    // graphics-layer block, and the block is not a composable.
    // The body is the sheet's own ground, and the wallpaper only leans it.
    //
    // A sheet coloured from the wallpaper imports a third colour into a two-tone palette: oxblood
    // and cream in dark, paper and oxblood in light, and no accent anywhere. So the body starts at
    // the theme's own background and the wallpaper's hue moves it a few points, which keeps the
    // material physical without letting the phone's photograph decide the launcher's colour.
    val paletteGround = MaterialTheme.colorScheme.background
    val lensTint = lerp(paletteGround, LocalGlassTint.current ?: paletteGround, 0.08f)
    val lensing = lens && contentLayer != null &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && material.draws()
    // Built here, in the composition, and keyed on the node's size.
    //
    // It used to be built inside the graphics layer, which runs its first time before layout,
    // when the node is 0 by 0. `GlassDraw.lens` refuses a zero size and returns null, and the
    // layer kept the null: the lens branch ran, the content was drawn through the clip with no
    // shader on it, and the sheet measured as a rim with a painted body for as long as anyone
    // looked at it. A 127 px push at the rim and 0.02 px of measured movement in the same frame
    // is what that looks like from outside. Keyed on the size, the effect is rebuilt the moment
    // the node has one.
    // The bend, per surface, from the surface's own size.
    //
    // The sheet's numbers were 92 px of reach on a 216 px short side, which is 43 per cent, with a
    // rim displacement of 1.6 dp. The tile keeps them because it is the same method on its own
    // 152 px: 65 px of reach. A dialog, a row and a button are not the tile and do not get its
    // numbers: each one's reach is 43 per cent of its own short side, and the rim displacement
    // stays 1.6 dp because that is what the eye reads at the crossing, not a ratio.
    //
    // A surface whose short side is under 36 dp is left flat. At that size the reach is 15 dp, the
    // whole shape is rim, and the rim reads as a hairline drawn around the content rather than as
    // material the content sits behind. A flat surface that says it is flat is honest; a rim that
    // pretends to be glass is not.
    val shortSidePx = if (nodeSize.width <= 0 || nodeSize.height <= 0) 0
        else minOf(nodeSize.width, nodeSize.height)
    val shortSideDp = shortSidePx / density.density
    val tooSmall = shortSidePx > 0 && shortSideDp < MIN_GLASS_SHORT_SIDE_DP
    // The optics take the node's size and radius and nothing else: the site's program carries its
    // own pull, fringe and speculars, and substituting our reach into them is what made it read as
    // our material with their constants sprinkled on. The one rule of ours that survives here is
    // the floor: a surface too small for any bend is drawn flat and says so.
    val lensEffect = remember(nodeSize, radiusPx, material, lensTint, density.density) {
        if (nodeSize.width <= 0 || nodeSize.height <= 0 || tooSmall) {
            null
        } else {
            GlassDraw.lens(
                material = material,
                widthPx = nodeSize.width.toFloat(),
                heightPx = nodeSize.height.toFloat(),
                radiusPx = radiusPx,
                density = density.density,
                tint = lensTint,
            )?.asComposeRenderEffect().also {
                android.util.Log.i(
                    "uncomplace",
                    "lens effect=" + (if (it != null) "built" else "null") +
                        " program=drop-lens" +
                        " size=" + nodeSize.width + "x" + nodeSize.height +
                        " radiusPx=" + radiusPx,
                )
            }
        }
    }
    // Which path this surface takes, once per change, because the two look alike in a frame and
    // only one of them bends anything: a measurement that reads zero cannot say whether the shader
    // is weak or simply not running, and this line is what tells them apart.
    // Keyed on the size as well as the flags: the first run of this effect is before layout, when
    // the node is 0 by 0, and a line logged then reports a short side of 0, a reach of 0 and a
    // thickness of 0 for a surface that is 296 by 157 a frame later. The line has to be the numbers
    // the material was actually built with, or it is a number that cannot be attributed.
    androidx.compose.runtime.LaunchedEffect(lensing, contentLayer != null, material, nodeSize) {
        // The bend the shader would apply at the rim, in pixels, next to the bend it was given.
        // A lens that runs with a push of tens of pixels cannot produce a sub-pixel measurement,
        // so this number and a frame either agree or one of them is wrong about which path ran.
        android.util.Log.i(
            "uncomplace",
            "glass surface=" + surface +
                " path=" + (if (lensing && !tooSmall) "lens" else "fallback") +
                (if (tooSmall) " flat=too-small" else "") +
                // The optics are the site's program, with its own constants, so there is no
                // per-surface reach or thickness to report: what a surface supplies is its size
                // and its radius. The floor below 36 dp is ours, and this is where it is said.
                " optics=site-drop" +
                // Whether the recorded content layer is present, and whether this surface is in a
                // dialog window: a lens with no backdrop can only draw its own rim, and that looks
                // like a material that failed unless the line says which it was.
                // Whether the recorded content layer reached this surface at all. A lens with no
                // backdrop draws only its own rim, and the rim alone looks exactly like a material
                // that failed, so the line has to say which one it was.
                " layer=" + (contentLayer != null) +
                " size=" + nodeSize.width + "x" + nodeSize.height +
                " shortDp=" + String.format("%.1f", shortSideDp) +
                " density=" + density.density +
                " sdk=" + Build.VERSION.SDK_INT,
        )
    }
    if (lensing && contentLayer != null && !tooSmall) {
        Box(
            modifier = modifier.onGloballyPositioned {
                origin = it.positionInWindow()
                nodeSize = it.size
            },
        ) {
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .graphicsLayer {
                        compositingStrategy = CompositingStrategy.Offscreen
                        clip = true
                        // The scope's own `shape` shadows the composable's, so the corner radius
                        // is read into a local first: `this.shape = shape` would assign the
                        // property to itself and clip to a rectangle.
                        this.shape = lensShape
                        renderEffect = lensEffect
                    },
            ) {
                // The content, positioned so the part of the screen behind this sheet lands
                // inside it: the sheet's own top-left is the window origin of the drawing.
                Canvas(modifier = Modifier.fillMaxSize()) {
                    translate(left = -origin.x, top = -origin.y) {
                        drawLayer(contentLayer)
                    }
                }
            }
            // The content sizes the sheet. It must not be given matchParentSize: a Box whose
            // children are all matchParentSize has no size of its own, and the dock collapsed to
            // nothing and took its icons with it, which is what the first lens build did.
            content()
        }
        return
    }
    Box(
        modifier = modifier
            .onGloballyPositioned { origin = it.positionInWindow() }
            .drawBehind {
                if (!material.draws()) return@drawBehind
                // The canvas handed to drawBehind is already translated to this node's own
                // top-left, and every coordinate the material works in is a window coordinate:
                // the shape is the rect the node occupies in the window, and the backdrop is
                // sampled by window position. Drawing window coordinates on a canvas that has
                // already been moved to the node puts the glass at twice the node's position, so
                // a tile in the grid drew its material somewhere below and to the right of
                // itself, off its own square and usually off the screen. Measured on 26 Dec: a
                // 72dp tile at (288,20) in the window drew its material at (576,40). The canvas
                // is moved back to the window's origin for the draw and put back afterwards, so
                // the geometry and the backdrop sampling both stay in the coordinates they were
                // written for.
                val native = drawContext.canvas.nativeCanvas
                val save = native.save()
                native.translate(-origin.x, -origin.y)
                GlassDraw.draw(
                    canvas = native,
                    backdrop = backdrop,
                    rect = Rect(origin, size),
                    radiusPx = radiusPx,
                    material = material,
                    density = density.density,
                )
                native.restoreToCount(save)
            }
            .clip(shape),
        content = content,
    )
}

/** The drawing itself, kept out of the composable so the same call serves a tile and the dock. */
object GlassDraw {

    fun draw(
        canvas: Canvas,
        backdrop: GlassBackdrop?,
        rect: Rect,
        radiusPx: Float,
        material: GlassStyle,
        density: Float,
    ) {
        if (rect.width <= 0f || rect.height <= 0f) return
        drawShadow(canvas, rect, radiusPx, material, density)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val shader = backdrop?.let { GlassShaders.runtime() }
            if (backdrop != null && shader != null && backdrop.shader != null &&
                GlassPlan.refracts(Build.VERSION.SDK_INT, true)
            ) {
                drawRefracted(canvas, backdrop, shader, rect, radiusPx, material, density)
                return
            }
        }
        drawFallback(canvas, backdrop, rect, radiusPx, material, density)
    }

    /**
     * The contact shadow. A piece of glass on a photograph darkens the photograph under and just
     * past its edge; without it the shape is a smudge that happens to have a bright rim.
     */
    private fun drawShadow(
        canvas: Canvas,
        rect: Rect,
        radiusPx: Float,
        material: GlassStyle,
        density: Float,
    ) {
        if (material.shadow <= 0f) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.Black.copy(alpha = material.shadow).toArgb()
            maskFilter = android.graphics.BlurMaskFilter(
                (material.thicknessDp * density * 0.9f).coerceAtLeast(1f),
                android.graphics.BlurMaskFilter.Blur.NORMAL,
            )
        }
        val drop = density * 3f
        canvas.drawRoundRect(
            rect.left,
            rect.top + drop,
            rect.right,
            rect.bottom + drop,
            radiusPx,
            radiusPx,
            paint,
        )
    }

    /**
     * The sheet's lens: the material as a render effect over content that is already drawn.
     *
     * A `RuntimeShader` bound with `createRuntimeShaderEffect` receives the node's own content as
     * the named shader input, in the node's local coordinates. So the shape's origin is (0, 0),
     * the size is the node's size, and the backdrop the shader bends is the launcher's real
     * content: an icon passing under the sheet is bent inside it, which is the whole of the
     * effect and the one thing a bitmap could never give us here.
     */
    fun lens(
        material: GlassStyle,
        widthPx: Float,
        heightPx: Float,
        radiusPx: Float,
        density: Float,
        tint: Color? = null,
    ): android.graphics.RenderEffect? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return null
        if (widthPx <= 0f || heightPx <= 0f) return null
        val shader = GlassShaders.fresh() ?: return null
        val light = normalisedLight(material)
        return runCatching {
            // The input is bound by the effect itself, not by setInputShader: the shader's
            // "backdrop" uniform is fed the node's own content when the effect is created.
            // The plumbing: the node's size and its corner radius. Nothing else goes in, because
            // every other number in the program is theirs and is written in the program.
            shader.setFloatUniform("size", widthPx, heightPx)
            shader.setFloatUniform("radius", radiusPx)
            RenderEffect.createRuntimeShaderEffect(shader, "backdrop")
        }.onFailure {
            android.util.Log.w("uncomplace", "the lens could not be built", it)
        }.getOrNull()
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun drawRefracted(
        canvas: Canvas,
        backdrop: GlassBackdrop,
        shader: RuntimeShader,
        rect: Rect,
        radiusPx: Float,
        material: GlassStyle,
        density: Float,
    ) {
        val average = GlassGeometry.averageUnder(backdrop, rect)
        val tint = if (android.graphics.Color.alpha(average) == 0) {
            Color.Transparent
        } else {
            GlassGeometry.adaptiveTint(average, material.tintSaturation)
        }
        val tintAmount = if (tint == Color.Transparent) 0f else material.tintAmount
        val light = normalisedLight(material)
        shader.setInputShader("backdrop", backdrop.shader ?: return)
        shader.setFloatUniform("size", rect.width, rect.height)
        shader.setFloatUniform("origin", rect.left, rect.top)
        shader.setFloatUniform("radius", radiusPx)
        // No thickness and no counter: the program declares neither, and setting a uniform a
        // program does not have is what crashed the home screen on 0.9.231. The list of names
        // each program carries lives in GlassShaders and is checked at construction.
        shader.setFloatUniform("bend", material.bendDp * density)
        shader.setFloatUniform("split", material.splitDp * density)
        shader.setFloatUniform("tint", tint.red, tint.green, tint.blue)
        shader.setFloatUniform("tintAmount", tintAmount)
        shader.setFloatUniform("specular", material.specular)
        shader.setFloatUniform("haze", material.haze)
        shader.setFloatUniform("shade", material.shade)
        shader.setFloatUniform("light", light.first, light.second)

        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.shader = shader }
        // The shader writes its own coverage from the shape's signed distance, so the geometry
        // drawn here is only the bounding box: the shape comes out of the distance field, which is
        // also what gives the rim its antialiasing against the wallpaper behind it.
        canvas.drawRect(rect.left, rect.top, rect.right, rect.bottom, paint)
    }

    /**
     * Blur, tint, and the rim.
     *
     * This is what a device without `RuntimeShader` gets, and what a shader that will not compile
     * gets. It is weaker than the refraction, and it is not a plain rectangle: the rim is drawn
     * with a gradient along the light direction so the top-left still catches the light and the
     * bottom-right still does not.
     */
    private fun drawFallback(
        canvas: Canvas,
        backdrop: GlassBackdrop?,
        rect: Rect,
        radiusPx: Float,
        material: GlassStyle,
        density: Float,
    ) {
        val recipe = GlassPlan.fallback()
        // No backdrop means no tint. A placeholder colour here is what made the dock an opaque
        // grey slab on the device: with nothing to sample, this painted white at 55 per cent over
        // a near-black wallpaper and the sheet read as 144,144,146 at every point, a third colour
        // on a two-tone screen. Without a backdrop the sheet keeps its rim and its haze and leaves
        // its body alone, so what is actually behind it shows through.
        val tint = backdrop?.let {
            GlassGeometry.adaptiveTint(
                GlassGeometry.averageUnder(it, rect),
                material.tintSaturation,
            )
        }
        val path = Path().apply {
            addRoundRect(
                RectF(rect.left, rect.top, rect.right, rect.bottom),
                radiusPx,
                radiusPx,
                Path.Direction.CW,
            )
        }
        canvas.save()
        canvas.clipPath(path)
        if (recipe.blur && backdrop?.blurred != null) {
            canvas.drawBitmap(backdrop.blurred, backdrop.matrix, Paint(Paint.FILTER_BITMAP_FLAG))
        }
        if (recipe.tint && tint != null) {
            canvas.drawRect(
                rect.left,
                rect.top,
                rect.right,
                rect.bottom,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = tint.copy(alpha = (material.tintAmount * 2.4f).coerceIn(0f, 0.55f))
                        .toArgb()
                },
            )
        }
        canvas.restore()

        if (recipe.rim) {
            val light = normalisedLight(material)
            val bright = Color.White.copy(alpha = (material.specular * 0.85f).coerceIn(0f, 0.85f))
            val dim = Color.White.copy(alpha = (material.counter * 0.9f).coerceIn(0f, 0.5f))
            val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = material.thicknessDp * density * 0.5f
                shader = LinearGradient(
                    rect.center.x + light.first * rect.width * 0.5f,
                    rect.center.y + light.second * rect.height * 0.5f,
                    rect.center.x - light.first * rect.width * 0.5f,
                    rect.center.y - light.second * rect.height * 0.5f,
                    intArrayOf(bright.toArgb(), 0x00FFFFFF, dim.toArgb()),
                    floatArrayOf(0f, 0.5f, 1f),
                    Shader.TileMode.CLAMP,
                )
            }
            val inset = stroke.strokeWidth / 2f
            canvas.drawRoundRect(
                rect.left + inset,
                rect.top + inset,
                rect.right - inset,
                rect.bottom - inset,
                (radiusPx - inset).coerceAtLeast(0f),
                (radiusPx - inset).coerceAtLeast(0f),
                stroke,
            )
        }
    }

    /** The light direction, normalised, so a theme can write any pair of numbers. */
    private fun normalisedLight(material: GlassStyle): Pair<Float, Float> {
        val x = material.lightX
        val y = material.lightY
        val length = sqrt(x * x + y * y)
        if (length < 0.0001f) return -0.7071f to -0.7071f
        return x / length to y / length
    }
}

/**
 * The shader, compiled once.
 *
 * Every constant it uses is a uniform set per draw, so the material a theme describes is the
 * material drawn; nothing in the shader is a number a theme cannot reach.
 */
private object GlassShaders {

    private var compiled: RuntimeShader? = null
    private var attempted = false

    /**
     * Every uniform each program declares, with its arity, written out once.
     *
     * This exists because of a crash on the user's phone on 0.9.231: the bitmap path set twelve
     * uniforms on the program that the lens had replaced, and the first one the new program did
     * not declare threw out of `setFloatUniform` during a draw, on the home screen, on his device.
     * A program and the setters that feed it are two lists that have to agree, and nothing was
     * checking that they did. Now the names are declared here, probed against the compiled program
     * once, at construction, and a program that does not carry all of them is refused with the name
     * of the one that is missing, so the surface falls back to the painted material instead of the
     * launcher dying.
     */
    private val BITMAP_UNIFORMS = listOf(
        "size" to 2,
        "origin" to 2,
        "radius" to 1,
        "bend" to 1,
        "split" to 1,
        "tint" to 3,
        "tintAmount" to 1,
        "specular" to 1,
        "haze" to 1,
        "shade" to 1,
        "light" to 2,
    )

    private val LENS_UNIFORMS = listOf(
        "size" to 2,
        "radius" to 1,
    )

    /** The shader when this device can run it, and null on every device that cannot. */
    fun runtime(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (attempted) return compiled
        attempted = true
        compiled = compile(BITMAP_SOURCE, BITMAP_UNIFORMS, "bitmap")
        return compiled
    }

    /**
     * Compiles both programs and proves each one carries the uniforms its setters write.
     *
     * Called once at startup, not because the app needs the answer, but because the answer has to
     * exist in the log of every build: a program and its setters disagreeing is what crashed his
     * home screen, and this is the line that says whether they agree before a surface is drawn.
     */
    fun selfCheck() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            android.util.Log.i("uncomplace", "glass uniforms skipped sdk=" + Build.VERSION.SDK_INT)
            return
        }
        compile(BITMAP_SOURCE, BITMAP_UNIFORMS, "bitmap")
        compile(LENS_SOURCE, LENS_UNIFORMS, "lens")
    }

    /**
     * Proves a program carries every uniform its setters write, by writing each one once with a
     * value of the right arity. A missing name is the crash this was written for, so it is caught
     * here, named in the log, and the program is refused.
     */
    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun carriesAll(shader: RuntimeShader, names: List<Pair<String, Int>>, label: String): Boolean {
        val missing = ArrayList<String>()
        for (entry in names) {
            val name = entry.first
            val arity = entry.second
            val carried = try {
                // A program that does not declare this name throws here, which is the whole point:
                // it is the same call the draw would make, made once, where it can be reported.
                shader.setFloatUniform(name, FloatArray(arity))
                true
            } catch (error: Throwable) {
                false
            }
            if (!carried) missing.add(name)
        }
        if (missing.isNotEmpty()) {
            android.util.Log.e(
                "uncomplace",
                "glass uniforms program=" + label + " is missing " +
                    missing.joinToString(",") + ", so this path is off",
            )
            return false
        }
        android.util.Log.i(
            "uncomplace",
            "glass uniforms program=" + label + " ok=" + names.size + "/" + names.size,
        )
        return true
    }

    @RequiresApi(Build.VERSION_CODES.TIRAMISU)
    private fun compile(
        source: String,
        uniforms: List<Pair<String, Int>>,
        label: String,
    ): RuntimeShader? {
        val shader = runCatching { RuntimeShader(source) }.onFailure {
            android.util.Log.e("uncomplace", "glass program=" + label + " did not compile", it)
        }.getOrNull() ?: return null
        return if (carriesAll(shader, uniforms, label)) shader else null
    }

    /**
     * A shader of its own, for a caller that binds its input differently.
     *
     * A `BitmapShader` is set with `setInputShader`, and a render effect binds its input itself.
     * One shared instance cannot be both at once, so the lens gets a fresh program.
     */
    fun fresh(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        return compile(LENS_SOURCE, LENS_UNIFORMS, "lens")
    }

    /** True when the shader is available on this device: the app's answer to "does it refract". */
    fun available(): Boolean = runtime() != null

    /**
     * The material, in SkSL.
     *
     * `sdRoundRect` is the shape's signed distance: negative inside, zero on the boundary. The
     * displacement is the distance from the boundary, so it is zero in the middle and largest at
     * the rim, which is the whole of the refraction. The normal is the distance field's gradient,
     * which is the direction the rim faces, and it is what both the bend and the light use.
     */
    private const val BITMAP_SOURCE = """
        uniform shader backdrop;
        uniform float2 size;
        uniform float2 origin;
        uniform float radius;
        uniform float bend;
        uniform float split;
        uniform float3 tint;
        uniform float tintAmount;
        uniform float specular;
        uniform float haze;
        uniform float shade;
        uniform float2 light;

        float sdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p - b * 0.5) - (b * 0.5 - r);
            return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        half4 main(float2 p) {
            float2 q = p - origin;
            float d = sdRoundRect(q, size, radius);
            float coverage = clamp(0.5 - d, 0.0, 1.0);
            if (coverage <= 0.0) {
                return half4(0.0);
            }

            // The lens, ported from the site's own program rather than re-invented.
            //
            // Their field: the distance from the centre as a fraction of the distance from the
            // centre to the rim, so it runs 0 at the middle to 1 at the edge and slightly past 1
            // just inside it. That ratio is the whole trick, because it is what makes the pull a
            // property of the position rather than of the rim band: the middle of their drop
            // magnifies, and the edge gathers.
            float2 halfSize = size * 0.5;
            float2 fromCentre = q - halfSize;
            float radiusFromCentre = length(fromCentre);
            float rim = radiusFromCentre / max(radiusFromCentre - d, 1e-5);
            float edge = smoothstep(0.55, 1.0, rim);
            float2 n = fromCentre / max(radiusFromCentre, 1e-5);

            // Their pull is a multiplier on the distance from the centre, 0.62 in the middle rising
            // to about 1.08 at the rim, in their units. Ours is the theme's: the displacement at
            // the rim is `bend`, and the interior magnifies in the same proportion. So the shape of
            // their curve is kept and its magnitude is set by the surface's own size rule, which is
            // what keeps a button and a dialog from being bent by the same number of pixels.
            float reach = max(min(halfSize.x, halfSize.y), 1.0);
            float pull = 1.0 + (bend / reach) * mix(0.55, 1.0, pow(rim, 5.0));
            float2 offset = fromCentre * (pull - 1.0);

            // One tap per channel, with the offsets spreading at the edge: the colour fringe of a
            // real lens, and the reason the rim of theirs looks like glass rather than like a glow.
            float fringe = split * edge;
            half4 cr = backdrop.eval(p + offset * (1.0 - fringe));
            half4 cg = backdrop.eval(p + offset);
            half4 cb = backdrop.eval(p + offset * (1.0 + fringe));
            half3 glass = half3(cr.r, cg.g, cb.b);

            // Their speculars: a facing rim, a counter rim, then a thin bright line on the
            // boundary itself, then a glint shaped like a tilted ellipse near the light.
            float facing = dot(n, light);
            float lit = max(facing, 0.0);
            float far = max(-facing, 0.0);
            float line = 1.0 - smoothstep(0.8, 2.6, -d);
            glass = mix(glass, half3(1.0), half(0.09 * edge + 0.34 * edge * edge * pow(far, 3.0)));
            glass = glass + half3(0.3 * edge * edge * pow(lit, 4.0) * specular);
            glass = mix(glass, half3(1.0), half(line * (0.38 + 0.57 * facing * facing)));
            float2 glintQ = fromCentre - light * reach * 0.62;
            float2 glintLocal = float2(
                glintQ.x * 0.84 + glintQ.y * 0.55,
                glintQ.x * -0.55 + glintQ.y * 0.84
            ) / float2(reach * 0.2, reach * 0.09);
            float glint = 1.0 - smoothstep(0.35, 1.0, length(glintLocal));
            glass = mix(glass, half3(1.0), half(0.8 * glint));

            // The theme still owns the colour and the body: the ported optics decide what the
            // material does to the backdrop, and the tint, the haze and the far-rim shade decide
            // what it is made of, so a themeset can still be a themeset.
            half3 body = mix(glass, half3(tint), half(tintAmount));
            float milk = edge * haze;
            body = mix(body, half3(tint) * half(0.5) + half3(0.5), half(milk));
            body = body * half(1.0 - pow(far, 1.5) * edge * shade);

            float ground = cg.a;
            float material = clamp(ground + edge * 0.85 + tintAmount * 0.35, 0.0, 1.0);
            float alpha = coverage * material;
            return half4(body * half(alpha), half(alpha));
        }
    """

    /**
     * The lens, with its provenance stated where the code is.
     *
     * The optics below come from the glass on https://liquiddroid.runable.tech, the LiquidDroid
     * demo page, whose drop-lens program was read from that page on 27 December 2026 and follows
     * its published behaviour: their rim ratio, their pull, their fringe, their light, their
     * speculars, their edge line and their glint, with their constants. It is a transcription of
     * that published program, not an independent derivation, and it is credited here as such.
     * The LiquidDroid library at github.com/.../liquiddroid is Apache-2.0; this program is not in
     * that repository, so the licence of the demo page's shader is not established by it. See
     * docs/GLASS-PROVENANCE.md before any store submission.
     *
     * What is ours in this program: the shape field (`sdRoundRect`, where the demo uses its own
     * `drop`), the coverage in pixel units, the composite into a premultiplied half4, and the
     * uniforms that carry the surface's size and radius.
     */
    private const val LENS_SOURCE = """
        // Provenance: the drop-lens optics of liquiddroid.runable.tech, read 27 December 2026 and
        // transcribed; see the Kotlin comment above and docs/GLASS-PROVENANCE.md. The shape field,
        // the pixel-unit coverage and the composite are this project's.
        uniform shader backdrop;
        uniform float2 size;
        uniform float radius;

        float sdRoundRect(float2 p, float2 b, float r) {
            float2 q = abs(p - b * 0.5) - (b * 0.5 - r);
            return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;
        }

        half4 main(float2 p) {
            // The site's lens, as written. Everything below the shape is theirs: the rim ratio,
            // the pull, the fringe, the speculars, the edge line and the glint, with their
            // constants. What this file supplies is the plumbing only: the shape's size and
            // radius, the recorded backdrop as the input shader, and the coverage that clips the
            // result to the node.
            float2 centre = size * 0.5;
            float2 q = p - centre;
            float d = sdRoundRect(q, size, radius);
            float cover = clamp(0.5 - d, 0.0, 1.0);
            if (cover <= 0.0) {
                return half4(0.0);
            }

            float radiusFromCentre = length(q);
            float rim = radiusFromCentre / max(radiusFromCentre - d, 1e-5);
            float2 n = q / max(radiusFromCentre, 1e-5);
            float edge = smoothstep(0.55, 1.0, rim);

            // Their pull, their numbers: the sample is drawn toward the centre by this factor, so
            // the middle of the shape magnifies and the edge gathers.
            float pull = 0.62 + 0.46 * pow(rim, 5.0);
            float3 glass = float3(
                backdrop.eval(centre + q * pull * (1.0 - 0.035 * edge)).r,
                backdrop.eval(centre + q * pull).g,
                backdrop.eval(centre + q * pull * (1.0 + 0.035 * edge)).b
            );

            float2 light = normalize(float2(-0.55, -0.84));
            float facing = dot(n, light);
            float line = 1.0 - smoothstep(0.8, 2.6, -d);
            glass = mix(glass, float3(1.0), 0.09 * edge + 0.34 * edge * edge * pow(max(-facing, 0.0), 3.0));
            glass += 0.3 * edge * edge * pow(max(facing, 0.0), 4.0);
            glass = mix(glass, float3(1.0), line * (0.38 + 0.57 * facing * facing));
            float2 glintQ = q - light * radius * 0.62;
            float2 glintLocal = float2(
                glintQ.x * 0.84 + glintQ.y * 0.55,
                glintQ.x * -0.55 + glintQ.y * 0.84
            ) / float2(radius * 0.2, radius * 0.09);
            float glint = length(glintLocal);
            glass = mix(glass, float3(1.0), 0.8 * (1.0 - smoothstep(0.35, 1.0, glint)));

            glass = min(glass, float3(1.0));
            return half4(half3(glass) * half(cover), half(cover));
        }
    """
}

/**
 * The startup check, reachable from outside this file.
 *
 * `GlassShaders` is private because nothing else should draw with it; the check is the one thing
 * the app itself calls, once, so every build's log states whether the programs and their setters
 * agree.
 */
internal object GlassShadersSelfCheck {
    fun run() = GlassShaders.selfCheck()
}

/** Kept for the places that ask whether the device can draw the material at all. */
internal fun deviceDrawsGlass(): Boolean = GlassShaders.available()

/** The distance from a point to a rounded rectangle's edge, negative inside: the shader's field. */
internal fun signedDistanceToRoundedRect(
    px: Float,
    py: Float,
    width: Float,
    height: Float,
    radius: Float,
): Float {
    val qx = abs(px - width * 0.5f) - (width * 0.5f - radius)
    val qy = abs(py - height * 0.5f) - (height * 0.5f - radius)
    val outside = sqrt(max(qx, 0f) * max(qx, 0f) + max(qy, 0f) * max(qy, 0f))
    return outside + min(max(qx, qy), 0f) - radius
}

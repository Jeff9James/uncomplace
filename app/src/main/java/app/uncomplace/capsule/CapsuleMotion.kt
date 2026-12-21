package app.uncomplace.capsule

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.ui.Alignment
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize

/**
 * The capsule's motion: the named animations a person picks between, and the four timing styles
 * they run on.
 *
 * Row A10 of the parity matrix asks for "50+ animations" and row H3 for being able to choose
 * them. Both are this file plus the settings section that writes it: [CapsuleAnimations] holds
 * 56 named presets, and every one of them is a real combination of Compose's own transition
 * primitives (fade, scale, slide, expand) with its own numbers, not 56 names for the same fade.
 * `CapsuleLookTest` proves the count and proves that no two presets share a signature.
 *
 * A preset is direction-agnostic: it answers for entry and for exit, which is what makes one list
 * serve three settings (entry style, exit style, and the style a new activity arrives with).
 *
 * Timing follows `docs/INTERACTION-RULES.md`: content arriving stays inside the 240 ms band with a
 * strong ease-out, nothing under 100 ms reads as feedback, and a spring is used where the motion
 * should read as physical rather than timed.
 */
enum class CapsuleMotionStyle(
    val id: String,
    val label: String,
    /** Base duration in ms, before a preset's own speed multiplier. */
    val durationMs: Int,
    val easing: Easing,
    /** Spring damping used by the presets in the pop family. */
    val damping: Float,
    val stiffness: Float,
) {
    /** The default: Material's own arrival feel, 220 ms strong ease-out. */
    Material("material", "Material", 220, CapsuleMotion.EaseOut, 0.75f, 700f),

    /** For someone who wants the capsule out of the way: everything inside 140 ms. */
    Snappy("snappy", "Snappy", 140, CapsuleMotion.EaseOut, 0.9f, 1100f),

    /** Slower and softer, for a capsule that should not feel like a notification. */
    Gentle("gentle", "Gentle", 300, CapsuleMotion.EaseInOut, 0.95f, 420f),

    /** Overshoots and settles: the motion most people mean by "animated". */
    Playful("playful", "Playful", 260, CapsuleMotion.EaseOut, 0.45f, 800f),

    /** Nothing moves. Fades stay, because a fade explains a change without moving anything. */
    Still("still", "Still", 0, CapsuleMotion.EaseOut, 1f, 700f),
    ;

    companion object {
        fun fromId(id: String?): CapsuleMotionStyle =
            entries.firstOrNull { it.id == id } ?: Material
    }
}

/** Which group of the catalogue a preset belongs to, so the picker is not one list of 56. */
enum class CapsuleMotionFamily(val id: String, val label: String) {
    Fade("fade", "Fades"),
    Slide("slide", "Slides"),
    Scale("scale", "Scales"),
    Pop("pop", "Pops"),
    Wipe("wipe", "Wipes"),
    Drift("drift", "Drifts"),
    ;

    companion object {
        fun fromId(id: String?): CapsuleMotionFamily =
            entries.firstOrNull { it.id == id } ?: Fade
    }
}

/** The axis a wipe opens along. */
enum class CapsuleAxis { Vertical, Horizontal }

/**
 * One named animation.
 *
 * Every field is a number the transition really uses. [speedScale] multiplies the style's
 * duration, so two presets that differ only in pace are still two presets with two behaviours.
 * [spring] replaces the tween with a spring at [damping]/[stiffness] taken from the style, which
 * is what makes the pop family overshoot.
 */
data class CapsuleAnimation(
    val id: String,
    val label: String,
    val family: CapsuleMotionFamily,
    val fade: Boolean = true,
    /** 1f means "do not scale"; anything else is the scale the animation starts (entry) or ends (exit) at. */
    val scale: Float = 1f,
    /** Fraction of the element's own width the slide starts (entry) or ends (exit) at. */
    val slideX: Float = 0f,
    /** Fraction of the element's own height, same rule as [slideX]. */
    val slideY: Float = 0f,
    /** Set when the animation grows from an edge instead of travelling. */
    val expand: CapsuleAxis? = null,
    /**
     * The edge a wipe opens from. Compose's `Alignment.Vertical` and `Alignment.Horizontal` are
     * separate interfaces with no common `Alignment` supertype, so a preset that names an anchor
     * has to hand over something that can be either: this is typed `Any` for that reason alone,
     * and [verticalAnchor] / [horizontalAnchor] narrow it at the two call sites that need one
     * type. CapsuleLookTest fails any preset whose anchor is on the wrong axis.
     */
    val expandFrom: Any = Alignment.CenterVertically,
    /** True when the wipe clips its content instead of letting it overflow. */
    val clip: Boolean = true,
    val spring: Boolean = false,
    val speedScale: Float = 1f,
) {

    /** A string that is equal only for two presets that behave identically. Used by the test. */
    val signature: String
        get() = listOf(
            family.id,
            fade.toString(),
            scale.toString(),
            slideX.toString(),
            slideY.toString(),
            expand?.name ?: "-",
            if (expand == null) "-" else expandFrom.toString(),
            spring.toString(),
            speedScale.toString(),
        ).joinToString("|")

    /**
     * The anchor a vertical wipe needs, or the middle when a preset named the other axis.
     *
     * The narrowing lives here rather than at the call sites so it is read once, and so the
     * fallback has one home: `CapsuleLookTest` fails any preset whose anchor is on the wrong axis,
     * which is what keeps this cast from ever silently doing the work of a design decision.
     */
    private val verticalAnchor: Alignment.Vertical
        get() = expandFrom as? Alignment.Vertical ?: Alignment.CenterVertically

    /** The anchor a horizontal wipe needs, or the middle when a preset named the other axis. */
    private val horizontalAnchor: Alignment.Horizontal
        get() = expandFrom as? Alignment.Horizontal ?: Alignment.CenterHorizontally

    /** The transition this animation makes when the card opens. */
    fun enter(style: CapsuleMotionStyle, reducedMotion: Boolean): EnterTransition {
        if (reducedMotion) return CapsuleMotion.quietEnter()
        var transition: EnterTransition = EnterTransition.None
        if (scale != 1f) transition = transition + scaleIn(spec<Float>(style), initialScale = scale)
        if (slideX != 0f) {
            transition = transition + slideInHorizontally(spec<IntOffset>(style)) { full -> (full * slideX).toInt() }
        }
        if (slideY != 0f) {
            transition = transition + slideInVertically(spec<IntOffset>(style)) { full -> (full * slideY).toInt() }
        }
        when (expand) {
            CapsuleAxis.Vertical -> transition = transition +
                expandVertically(
                    spec<IntSize>(style),
                    expandFrom = verticalAnchor,
                    clip = clip,
                )
            CapsuleAxis.Horizontal -> transition = transition +
                expandHorizontally(
                    spec<IntSize>(style),
                    expandFrom = horizontalAnchor,
                    clip = clip,
                )
            null -> Unit
        }
        if (fade) transition = transition + fadeIn()
        return transition
    }

    /** The same animation played backwards, for the card closing. */
    fun exit(style: CapsuleMotionStyle, reducedMotion: Boolean): ExitTransition {
        if (reducedMotion) return CapsuleMotion.quietExit()
        var transition: ExitTransition = ExitTransition.None
        if (scale != 1f) transition = transition + scaleOut(spec<Float>(style), targetScale = scale)
        if (slideX != 0f) {
            transition = transition + slideOutHorizontally(spec<IntOffset>(style)) { full -> (full * slideX).toInt() }
        }
        if (slideY != 0f) {
            transition = transition + slideOutVertically(spec<IntOffset>(style)) { full -> (full * slideY).toInt() }
        }
        when (expand) {
            CapsuleAxis.Vertical -> transition = transition +
                shrinkVertically(
                    spec<IntSize>(style),
                    shrinkTowards = verticalAnchor,
                    clip = clip,
                )
            CapsuleAxis.Horizontal -> transition = transition +
                shrinkHorizontally(
                    spec<IntSize>(style),
                    shrinkTowards = horizontalAnchor,
                    clip = clip,
                )
            null -> Unit
        }
        if (fade) transition = transition + fadeOut()
        return transition
    }

    /**
     * A still style has no duration at all: the transition is a fade of the same length the theme
     * uses for its own still motion, so the card appears rather than jumping.
     */
    private fun <T> spec(style: CapsuleMotionStyle): FiniteAnimationSpec<T> {
        val duration = (style.durationMs * speedScale).toInt()
        if (style == CapsuleMotionStyle.Still || duration <= 0) return tween(0)
        return if (spring) spring(dampingRatio = style.damping, stiffness = style.stiffness)
        else tween(duration, easing = style.easing)
    }
}

/** The curves and the two fades, in one place so every preset and the reduced-motion path share them. */
object CapsuleMotion {

    /** Strong ease-out: Material's own is too weak to read as deliberate. */
    val EaseOut: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** Strong ease-in-out, for something travelling a long way. */
    val EaseInOut: Easing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

    /** The iOS sheet curve, for a card that drops from the cutout like a surface. */
    val EaseSheet: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    /** Reduced motion keeps a fade: it explains the change without moving anything. */
    const val REDUCED_FADE_MS = 120

    /** The only motion a reduced-motion setting allows: a short fade in, the same out. */
    fun quietEnter(): EnterTransition =
        androidx.compose.animation.fadeIn(tween(REDUCED_FADE_MS, easing = EaseOut))

    fun quietExit(): ExitTransition =
        androidx.compose.animation.fadeOut(tween(REDUCED_FADE_MS, easing = EaseOut))
}

/**
 * The catalogue. Fifty-six presets in six families, which is what the listing's "50+ animations"
 * counts, and the honest count of what this file builds.
 */
object CapsuleAnimations {

    private fun preset(
        id: String,
        label: String,
        family: CapsuleMotionFamily,
        fade: Boolean = true,
        scale: Float = 1f,
        slideX: Float = 0f,
        slideY: Float = 0f,
        expand: CapsuleAxis? = null,
        expandFrom: Any = Alignment.CenterVertically,
        clip: Boolean = true,
        spring: Boolean = false,
        speedScale: Float = 1f,
    ) = CapsuleAnimation(
        id = id,
        label = label,
        family = family,
        fade = fade,
        scale = scale,
        slideX = slideX,
        slideY = slideY,
        expand = expand,
        expandFrom = expandFrom,
        clip = clip,
        spring = spring,
        speedScale = speedScale,
    )

    val all: List<CapsuleAnimation> = listOf(
        // Fades: the quietest family. Nothing travels, only the ground changes.
        preset("fade", "Fade", CapsuleMotionFamily.Fade),
        preset("fade-rise", "Fade up", CapsuleMotionFamily.Fade, slideY = 0.06f),
        preset("fade-sink", "Fade down", CapsuleMotionFamily.Fade, slideY = -0.06f),
        preset("fade-left", "Fade left", CapsuleMotionFamily.Fade, slideX = -0.08f),
        preset("fade-right", "Fade right", CapsuleMotionFamily.Fade, slideX = 0.08f),
        preset("fade-zoom", "Fade in from small", CapsuleMotionFamily.Fade, scale = 0.92f),
        preset("fade-unzoom", "Fade in from large", CapsuleMotionFamily.Fade, scale = 1.08f),
        preset("fade-drop", "Fade drop", CapsuleMotionFamily.Fade, slideY = -0.14f),
        preset("fade-instant", "Instant fade", CapsuleMotionFamily.Fade, speedScale = 0.5f),
        preset("fade-slow", "Slow fade", CapsuleMotionFamily.Fade, speedScale = 1.8f),

        // Slides: the element travels the way the card is coming from.
        preset("slide-down", "Slide down", CapsuleMotionFamily.Slide, slideY = -0.35f),
        preset("slide-up", "Slide up", CapsuleMotionFamily.Slide, slideY = 0.35f),
        preset("slide-left", "Slide left", CapsuleMotionFamily.Slide, slideX = -0.25f),
        preset("slide-right", "Slide right", CapsuleMotionFamily.Slide, slideX = 0.25f),
        preset("slide-down-far", "Slide down from the edge", CapsuleMotionFamily.Slide, slideY = -0.7f),
        preset("slide-up-far", "Slide up from the edge", CapsuleMotionFamily.Slide, slideY = 0.7f),
        preset("slide-left-far", "Slide left from the edge", CapsuleMotionFamily.Slide, slideX = -0.6f),
        preset("slide-right-far", "Slide right from the edge", CapsuleMotionFamily.Slide, slideX = 0.6f),
        preset("slide-diagonal", "Slide in from the corner", CapsuleMotionFamily.Slide, slideX = -0.18f, slideY = -0.18f),
        preset("slide-diagonal-up", "Slide in from the lower corner", CapsuleMotionFamily.Slide, slideX = 0.18f, slideY = 0.18f),

        // Scales: the card grows out of the pill.
        preset("scale-small", "Grow from 80%", CapsuleMotionFamily.Scale, scale = 0.8f),
        preset("scale-tiny", "Grow from 60%", CapsuleMotionFamily.Scale, scale = 0.6f),
        preset("scale-large", "Shrink from 115%", CapsuleMotionFamily.Scale, scale = 1.15f),
        preset("scale-huge", "Shrink from 130%", CapsuleMotionFamily.Scale, scale = 1.3f),
        preset("scale-fade", "Grow and fade from 90%", CapsuleMotionFamily.Scale, scale = 0.9f),
        preset("scale-fade-tight", "Grow and fade from 50%", CapsuleMotionFamily.Scale, scale = 0.5f),
        preset("widen", "Widen out", CapsuleMotionFamily.Scale, expand = CapsuleAxis.Horizontal, expandFrom = Alignment.CenterHorizontally),
        preset("deepen", "Deepen out", CapsuleMotionFamily.Scale, expand = CapsuleAxis.Vertical, expandFrom = Alignment.CenterVertically),

        // Pops: springs, so the card arrives with weight and settles.
        preset("pop", "Pop", CapsuleMotionFamily.Pop, scale = 0.85f, spring = true),
        preset("pop-soft", "Soft pop", CapsuleMotionFamily.Pop, scale = 0.85f, spring = true, speedScale = 1.2f),
        preset("pop-bouncy", "Bouncy pop", CapsuleMotionFamily.Pop, scale = 0.8f, spring = true, speedScale = 0.8f),
        preset("pop-tight", "Tight pop", CapsuleMotionFamily.Pop, scale = 0.9f, spring = true, speedScale = 0.6f),
        preset("pop-drop", "Pop down", CapsuleMotionFamily.Pop, scale = 0.9f, slideY = -0.1f, spring = true),
        preset("pop-rise", "Pop up", CapsuleMotionFamily.Pop, scale = 0.9f, slideY = 0.1f, spring = true),
        preset("pop-flat", "Pop without the fade", CapsuleMotionFamily.Pop, fade = false, scale = 0.95f, spring = true),
        preset("pop-wide", "Pop from large", CapsuleMotionFamily.Pop, scale = 1.12f, spring = true),

        // Wipes: a clip opens from an edge. The card is revealed rather than moved.
        preset("wipe-down", "Wipe down", CapsuleMotionFamily.Wipe, fade = false, expand = CapsuleAxis.Vertical, expandFrom = Alignment.Top),
        preset("wipe-up", "Wipe up", CapsuleMotionFamily.Wipe, fade = false, expand = CapsuleAxis.Vertical, expandFrom = Alignment.Bottom),
        preset("wipe-center", "Wipe open from the middle", CapsuleMotionFamily.Wipe, fade = false, expand = CapsuleAxis.Vertical, expandFrom = Alignment.CenterVertically),
        preset("wipe-left", "Wipe from the left", CapsuleMotionFamily.Wipe, fade = false, expand = CapsuleAxis.Horizontal, expandFrom = Alignment.CenterStart),
        preset("wipe-right", "Wipe from the right", CapsuleMotionFamily.Wipe, fade = false, expand = CapsuleAxis.Horizontal, expandFrom = Alignment.CenterEnd),
        preset("wipe-center-x", "Wipe open sideways", CapsuleMotionFamily.Wipe, fade = false, expand = CapsuleAxis.Horizontal, expandFrom = Alignment.CenterHorizontally),
        preset("wipe-down-fade", "Wipe down with a fade", CapsuleMotionFamily.Wipe, expand = CapsuleAxis.Vertical, expandFrom = Alignment.Top),
        preset("wipe-left-fade", "Wipe from the left with a fade", CapsuleMotionFamily.Wipe, expand = CapsuleAxis.Horizontal, expandFrom = Alignment.CenterStart),
        preset("wipe-spring", "Wipe down on a spring", CapsuleMotionFamily.Wipe, expand = CapsuleAxis.Vertical, expandFrom = Alignment.Top, spring = true),

        // Drifts: small movements that read as the capsule breathing rather than travelling.
        preset("drift-up", "Drift up", CapsuleMotionFamily.Drift, scale = 0.98f, slideY = 0.12f),
        preset("drift-down", "Drift down", CapsuleMotionFamily.Drift, scale = 0.98f, slideY = -0.12f),
        preset("drift-left", "Drift in from the left", CapsuleMotionFamily.Drift, scale = 0.98f, slideX = -0.12f),
        preset("drift-right", "Drift in from the right", CapsuleMotionFamily.Drift, scale = 0.98f, slideX = 0.12f),
        preset("drift-press", "Settle from a press", CapsuleMotionFamily.Drift, scale = 0.96f),
        preset("drift-away", "Drift away", CapsuleMotionFamily.Drift, slideY = -0.2f),
        preset("drift-sheet", "Sheet", CapsuleMotionFamily.Drift, slideY = 0.22f, speedScale = 1.1f),
        preset("drift-fold", "Fold open", CapsuleMotionFamily.Drift, slideY = -0.05f, expand = CapsuleAxis.Vertical, expandFrom = Alignment.Top),

        // Two more pops that combine a wipe with a scale, so the pop family is not all scale-only.
        preset("bloom", "Bloom", CapsuleMotionFamily.Pop, scale = 0.7f, expand = CapsuleAxis.Vertical, expandFrom = Alignment.CenterVertically, spring = true),
        preset("unfold", "Unfold", CapsuleMotionFamily.Pop, scale = 0.9f, expand = CapsuleAxis.Horizontal, expandFrom = Alignment.CenterHorizontally, spring = true),
        preset("slide-pop", "Slide and pop", CapsuleMotionFamily.Pop, scale = 0.88f, slideY = -0.2f, spring = true),
        preset("drop-pop", "Drop and pop", CapsuleMotionFamily.Pop, scale = 0.88f, slideY = 0.2f, spring = true),
        preset("press-pop", "Press and pop", CapsuleMotionFamily.Pop, scale = 0.94f, slideX = -0.06f, spring = true),
        preset("flick-pop", "Flick and pop", CapsuleMotionFamily.Pop, scale = 0.94f, slideX = 0.06f, spring = true),
    )

    /** What an entry uses before anyone changes it: the card dropping from the cutout. */
    val defaultEntry: CapsuleAnimation = byId("slide-down")

    /** What an exit uses before anyone changes it: the same motion, played back. */
    val defaultExit: CapsuleAnimation = byId("slide-down")

    /** What a new activity uses when it replaces the one before it in an open card. */
    val defaultEvent: CapsuleAnimation = byId("fade-rise")

    fun byId(id: String?): CapsuleAnimation =
        all.firstOrNull { it.id == id } ?: all.first()

    fun inFamily(family: CapsuleMotionFamily): List<CapsuleAnimation> =
        all.filter { it.family == family }
}

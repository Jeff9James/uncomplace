package app.uncomplace.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.staticCompositionLocalOf
import app.uncomplace.data.MotionStyle

/**
 * Motion tokens for everything the Material motion scheme does not cover: press feedback,
 * first-paint fades and the stagger used when a list settles in.
 *
 * Curves and durations follow Emil Kowalski's timing rules: strong ease-out on anything the
 * user's finger triggers, nothing under 100ms for feedback and nothing over 300ms for UI,
 * and a spring only where a finger was involved.
 */
object Motion {

    /** Strong ease-out. Material's built-in ease-out is too weak to read as deliberate. */
    val EaseOut: Easing = CubicBezierEasing(0.23f, 1f, 0.32f, 1f)

    /** Strong ease-in-out, for something travelling across the screen. */
    val EaseInOut: Easing = CubicBezierEasing(0.77f, 0f, 0.175f, 1f)

    /** The iOS-style sheet curve, for a surface that slides in from an edge. */
    val EaseSheet: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)

    /** Press feedback: fast enough to feel like it happened on touch-down. */
    const val PRESS_MS = 110

    /** Small surfaces: a sheet handle, a chip, a card appearing. */
    const val SMALL_MS = 180

    /** Content arriving or leaving. */
    const val MEDIUM_MS = 240

    /** Gap between consecutive items when a list settles in. */
    const val STAGGER_MS = 30L

    fun <T> pressSpec(): FiniteAnimationSpec<T> = tween(PRESS_MS, easing = EaseOut)

    /** Release: a spring, because the finger applied force and the return should read as physical. */
    fun <T> releaseSpec(): FiniteAnimationSpec<T> =
        spring(dampingRatio = 0.62f, stiffness = 780f)

    fun <T> enterSpec(): FiniteAnimationSpec<T> = tween(MEDIUM_MS, easing = EaseOut)
}

/**
 * A theme's motion, as numbers.
 *
 * The four profiles are complete sets rather than one dial: a theme that is a still panel must be
 * able to have no press movement at all, and a theme that is a soft one must be slower and
 * gentler, without either of them borrowing the other's curve.
 */
data class MotionTokens(
    val pressMs: Int = Motion.PRESS_MS,
    val pressScale: Float = 0.94f,
    val enterMs: Int = Motion.MEDIUM_MS,
    val staggerMs: Long = Motion.STAGGER_MS,
    val releaseDamping: Float = 0.62f,
    val releaseStiffness: Float = 780f,
    val easing: Easing = Motion.EaseOut,
    /** True when nothing moves: a press changes state but not shape. */
    val still: Boolean = false,
) {
    fun <T> pressSpec(): FiniteAnimationSpec<T> =
        if (still) tween(0) else tween(pressMs, easing = easing)

    fun <T> releaseSpec(): FiniteAnimationSpec<T> =
        if (still) tween(0) else spring(dampingRatio = releaseDamping, stiffness = releaseStiffness)

    fun <T> enterSpec(): FiniteAnimationSpec<T> =
        tween(if (still) FADE_MS else enterMs, easing = easing)
}

/** Reads a themeset's motion profile, with the system's reduced-motion setting always winning. */
fun motionTokens(style: MotionStyle, reducedMotion: Boolean): MotionTokens {
    if (reducedMotion) return MotionTokens(still = true, pressScale = 1f)
    return when (style.profile) {
        MotionStyle.PROFILE_SOFT -> MotionTokens(
            pressMs = 170,
            pressScale = style.pressScale.coerceAtLeast(0.9f),
            enterMs = 320,
            staggerMs = 40,
            releaseDamping = 0.9f,
            releaseStiffness = 420f,
            easing = Motion.EaseInOut,
        )

        MotionStyle.PROFILE_SPRINGY -> MotionTokens(
            pressMs = 90,
            pressScale = style.pressScale,
            enterMs = 260,
            staggerMs = 24,
            releaseDamping = 0.42f,
            releaseStiffness = 900f,
            easing = Motion.EaseOut,
        )

        MotionStyle.PROFILE_STILL -> MotionTokens(
            pressScale = 1f,
            still = true,
            easing = Motion.EaseOut,
        )

        else -> MotionTokens(pressScale = style.pressScale)
    }
}

/** A fade is always allowed: it explains a change without moving anything. */
private const val FADE_MS = 160

/** True when the system asks for reduced motion. Movement is dropped, comprehension fades stay. */
val LocalReducedMotion = staticCompositionLocalOf { false }

/** The motion in force, from the themeset. Read by anything that moves. */
val LocalMotionTokens = staticCompositionLocalOf { MotionTokens() }

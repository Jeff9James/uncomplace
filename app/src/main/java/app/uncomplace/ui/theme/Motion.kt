package app.uncomplace.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.runtime.staticCompositionLocalOf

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
 * True when the system asks for reduced motion. Movement is dropped, comprehension fades stay.
 */
val LocalReducedMotion = staticCompositionLocalOf { false }

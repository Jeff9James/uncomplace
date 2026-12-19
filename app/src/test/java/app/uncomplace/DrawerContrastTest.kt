package app.uncomplace

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.uncomplace.ui.drawer.DrawerScrim
import app.uncomplace.ui.theme.UncomplaceDarkColors
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The drawer sits on the wallpaper, so its labels have to survive a white wallpaper and a black
 * one. This computes the WCAG contrast rather than looking at it.
 *
 * The scrim is black at a fixed alpha, so a wallpaper pixel `c` becomes `c * (1 - alpha)`.
 */
class DrawerContrastTest {

    private val label = Color(0xFFF5F3F7) // onSurface, what app names are drawn in

    /** The alphabet strip is small text, so it gets the same treatment as the app names. */
    private val alphabetLetter = UncomplaceDarkColors.onSurface

    /** What the drawer used before: the dimmer role, kept here to show why it was dropped. */
    private val dimLabel = UncomplaceDarkColors.onSurfaceVariant

    @Test
    fun appNamesClearFourPointFiveToOneOverAnyWallpaper() {
        listOf("white" to Color.White, "black" to Color.Black).forEach { (name, wallpaper) ->
            val background = wallpaper.scrimmed(DrawerScrim.alpha)
            val ratio = contrast(label, background)
            assertTrue(
                "app names are ${"%.2f".format(ratio)}:1 over a $name wallpaper at " +
                    "scrim alpha ${DrawerScrim.alpha}, which is under 4.5:1",
                ratio >= 4.5f,
            )
        }
    }

    @Test
    fun theAlphabetStripClearsFourPointFiveToOneToo() {
        listOf("white" to Color.White, "black" to Color.Black).forEach { (name, wallpaper) ->
            val background = wallpaper.scrimmed(DrawerScrim.alpha)
            val ratio = contrast(alphabetLetter, background)
            assertTrue(
                "alphabet strip letters are ${"%.2f".format(ratio)}:1 over a $name wallpaper",
                ratio >= 4.5f,
            )
        }
    }

    @Test
    fun theDimmerRoleIsBelowTheBarOnABrightWallpaper() {
        val background = Color.White.scrimmed(DrawerScrim.alpha)
        assertTrue(
            "onSurfaceVariant now passes, so the note about it needing a heavier scrim is stale",
            contrast(dimLabel, background) < 4.5f,
        )
    }

    @Test
    fun theScrimIsSizedForTheWorstCaseNotJustTheNiceOne() {
        // A weaker scrim would look better and fail: this pins the reason the value is what it is.
        val tooWeak = Color.White.scrimmed(0.50f)
        assertTrue(
            "a 0.50 scrim would already pass, so the number is not doing any work",
            contrast(label, tooWeak) < 4.5f,
        )
    }

    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance()
        val b = second.luminance()
        val lighter = maxOf(a, b)
        val darker = minOf(a, b)
        return (lighter + 0.05f) / (darker + 0.05f)
    }

    private fun Color.scrimmed(alpha: Float): Color {
        val keep = 1f - alpha
        return Color(red = red * keep, green = green * keep, blue = blue * keep, alpha = 1f)
    }
}

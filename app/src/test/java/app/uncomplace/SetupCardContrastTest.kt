package app.uncomplace

import androidx.compose.material3.ColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.uncomplace.data.Themeset
import app.uncomplace.ui.theme.schemeFrom
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The setup card's text, measured against the card it sits on.
 *
 * The card on his screen had its body text on the wallpaper: the container was 94% opaque, so the
 * photograph came through the text block and the clock read over the top of it. Opaque is the fix
 * for the see-through part; this is the measurement for the other half, that the text on that
 * surface is legible. 4.5:1 is the ratio body text is held to.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SetupCardContrastTest {

    /** WCAG relative luminance contrast between two opaque colours. */
    private fun contrast(first: Color, second: Color): Float {
        val a = first.luminance() + 0.05f
        val b = second.luminance() + 0.05f
        return if (a > b) a / b else b / a
    }

    private fun check(scheme: ColorScheme, name: String) {
        val body = contrast(scheme.onSurfaceVariant, scheme.surfaceContainerHigh)
        assertTrue(
            "$name: the card's body text is at " + "%.2f".format(body) + ":1 on the card, 4.5:1 is the floor",
            body >= 4.5f,
        )
        val title = contrast(scheme.onSurface, scheme.surfaceContainerHigh)
        assertTrue(
            "$name: the card's title is at " + "%.2f".format(title) + ":1 on the card",
            title >= 4.5f,
        )
    }

    @Test
    fun theDefaultThemeCardIsLegible() {
        check(schemeFrom(Themeset.Default.palette), "default theme")
    }

    /** The two grounds a theme can be on: the card has to work on both. */
    @Test
    fun theDarkAndLightGroundsAreBothLegible() {
        check(schemeFrom(Themeset.Default.palette), "default, dark ground")
        check(schemeFrom(Themeset.Default.paletteLight ?: Themeset.Default.palette), "default, light ground")
    }
}

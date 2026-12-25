package app.uncomplace

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.test.junit4.createComposeRule
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The settings page once shipped in Material's baseline colours: a lavender slider, blue-grey
 * chips, a purple-ish sheet. It happened because the theme handed out wallpaper accents and left
 * every other role at the baseline.
 *
 * This test holds the line the right way: it checks the roles, not the components. Any M3
 * component added later draws from these roles, so a role left at the baseline is the bug, and
 * it is caught here before anyone has to look at a screenshot.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-night-xhdpi")
class ThemeColorRoleTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun theAccentIsTheRed() {
        // The instrument reference is black and paper with one red accent; his ruling of 25 Dec
        // keeps the brand orange for the store assets and the Play icon, never in the app.
        val scheme = captureScheme()
        assertEquals(Color(0xFFE2523B), scheme.primary)
    }

    @Test
    fun noRoleFallsBackToTheMaterialBaseline() {
        val scheme = captureScheme()
        val baseline = darkColorScheme()
        val ours = rolesOf(scheme)
        val theirs = rolesOf(baseline)
        val leaked = ours.filter { (role, color) -> color == theirs.getValue(role) }
            .map { it.key }
        assertEquals(
            "these roles are still the Material baseline, not the uncomplace palette: $leaked",
            emptyList<String>(),
            leaked,
        )
    }

    @Test
    fun everySurfaceRoleIsDarkOnTheBlackGroundAndEachOneStepsAboveTheLast() {
        // Measured on the black ground. The paper ground is the same theme following the phone's
        // light setting, and its surfaces are proved by the proof renders rather than here.
        val scheme = captureScheme()
        // Dark, but not all the same dark: every container role used to be the surface colour
        // itself, which made anything drawn with one of them invisible on it. The roles are
        // checked in Material's order, each a step brighter than the one before.
        val steps = listOf(
            "background" to scheme.background,
            "surface" to scheme.surface,
            "surfaceContainerLowest" to scheme.surfaceContainerLowest,
            "surfaceContainerLow" to scheme.surfaceContainerLow,
            "surfaceContainer" to scheme.surfaceContainer,
            "surfaceContainerHigh" to scheme.surfaceContainerHigh,
            "surfaceContainerHighest" to scheme.surfaceContainerHighest,
        )
        steps.forEach { (role, color) ->
            assertNotEquals("$role should not be pure black", 0f, color.luminance())
            assertEquals(
                "$role must stay dark, it is a launcher's ground: $color",
                true,
                color.luminance() < 0.2f,
            )
        }
        steps.zipWithNext().forEach { (lower, higher) ->
            assertTrue(
                "${higher.first} must sit above ${lower.first}: " +
                    "${higher.second.luminance()} vs ${lower.second.luminance()}",
                higher.second.luminance() > lower.second.luminance(),
            )
        }
        assertTrue(
            "surfaceContainerHigh must be a visible step above the ground, not the same colour",
            scheme.surfaceContainerHigh.luminance() > scheme.surface.luminance() + 0.004f,
        )
    }

    private fun captureScheme(): ColorScheme {
        var captured: ColorScheme? = null
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    captured = MaterialTheme.colorScheme
                }
            }
        }
        composeRule.waitForIdle()
        return requireNonNull(captured)
    }

    private fun requireNonNull(scheme: ColorScheme?): ColorScheme =
        scheme ?: error("the theme did not compose")
}

/** The roles Material components colour themselves from, by name, so a failure names the role. */
private fun rolesOf(scheme: ColorScheme): Map<String, Color> = linkedMapOf(
    "primary" to scheme.primary,
    "onPrimary" to scheme.onPrimary,
    "primaryContainer" to scheme.primaryContainer,
    "onPrimaryContainer" to scheme.onPrimaryContainer,
    "inversePrimary" to scheme.inversePrimary,
    "secondary" to scheme.secondary,
    "onSecondary" to scheme.onSecondary,
    "secondaryContainer" to scheme.secondaryContainer,
    "onSecondaryContainer" to scheme.onSecondaryContainer,
    "tertiary" to scheme.tertiary,
    "onTertiary" to scheme.onTertiary,
    "tertiaryContainer" to scheme.tertiaryContainer,
    "onTertiaryContainer" to scheme.onTertiaryContainer,
    "background" to scheme.background,
    "onBackground" to scheme.onBackground,
    "surface" to scheme.surface,
    "onSurface" to scheme.onSurface,
    "surfaceVariant" to scheme.surfaceVariant,
    "onSurfaceVariant" to scheme.onSurfaceVariant,
    "surfaceTint" to scheme.surfaceTint,
    "surfaceBright" to scheme.surfaceBright,
    "surfaceDim" to scheme.surfaceDim,
    "surfaceContainerLowest" to scheme.surfaceContainerLowest,
    "surfaceContainerLow" to scheme.surfaceContainerLow,
    "surfaceContainer" to scheme.surfaceContainer,
    "surfaceContainerHigh" to scheme.surfaceContainerHigh,
    "surfaceContainerHighest" to scheme.surfaceContainerHighest,
    "inverseSurface" to scheme.inverseSurface,
    "inverseOnSurface" to scheme.inverseOnSurface,
    "error" to scheme.error,
    "onError" to scheme.onError,
    "errorContainer" to scheme.errorContainer,
    "onErrorContainer" to scheme.onErrorContainer,
    "outline" to scheme.outline,
    "outlineVariant" to scheme.outlineVariant,
    // scrim is black in both palettes by design, so it is not a leak; it is left out.
)

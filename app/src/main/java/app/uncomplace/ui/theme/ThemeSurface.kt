package app.uncomplace.ui.theme

import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.uncomplace.data.Palette
import app.uncomplace.data.Themeset
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import app.uncomplace.ui.components.LocalControls
import app.uncomplace.ui.components.SquircleShape
import app.uncomplace.ui.components.iconMaskShape

/**
 * The palette actually in force, after the phone's own light or dark setting has picked between a
 * theme's two grounds. Anything drawing the theme's background by hand reads this rather than
 * `themeset.palette`, which is only the dark ground of a two-ground theme.
 */
val LocalResolvedPalette = staticCompositionLocalOf { Palette() }

/** The mask every app icon is drawn through, as the themeset asks for it. */
val LocalIconShape = staticCompositionLocalOf<Shape> { SquircleShape() }

/**
 * A themeset applied to whatever is inside it.
 *
 * This is the one place a themeset becomes pixels: the colour scheme, the type scale, the icon
 * mask, the surface radii, the motion and the theme itself are all provided here, and nothing
 * else in the app builds them. The app's own theme ([UncomplaceTheme]) goes through this, and so
 * does every preview, which is what makes a preview a preview: a theme that is not applied is
 * drawn by exactly the code that would draw it if it were.
 *
 * [fontScale] pins the type scale. A preview inside the launcher passes 1f so a phone set to a
 * large font does not turn the preview into a different design; the launcher itself passes
 * nothing and keeps the system scale, capped at [MAX_FONT_SCALE].
 */
@Composable
fun ThemeSurface(
    themeset: Themeset,
    reducedMotion: Boolean = false,
    fontScale: Float? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    // A theme with two grounds follows the phone; a theme with one ground never does.
    val darkGround = isSystemInDarkTheme()
    val palette = if (!darkGround) themeset.paletteLight ?: themeset.palette else themeset.palette
    val colorScheme = if (palette.mode == "dynamic" && Build.VERSION.SDK_INT >= 31) {
        // The phone's palette gives the accent and nothing else. Ground, ink and the container
        // steps are this theme's own neutral, so the rule "ground, ink, one accent" holds and two
        // phones with different wallpapers still read as the same app. Taking the whole dynamic
        // scheme was the audit's A14: five container hues from the wallpaper, no accent discipline.
        val system = dynamicDarkColorScheme(context)
        schemeFrom(palette).copy(
            primary = system.primary,
            onPrimary = system.onPrimary,
            primaryContainer = system.primaryContainer,
            onPrimaryContainer = system.onPrimaryContainer,
        )
    } else {
        schemeFrom(palette)
    }

    val definition = ThemeDefinition(
        id = themeset.id,
        name = themeset.name,
        tileCornerRadiusDp = themeset.grid.tileCornerRadiusDp,
        roundness = themeset.type.roundness,
    )

    val density = LocalDensity.current
    val cappedDensity = remember(density, fontScale) {
        Density(
            density = density.density,
            fontScale = fontScale ?: density.fontScale.coerceAtMost(MAX_FONT_SCALE),
        )
    }

    val tokens = remember(themeset.motion, reducedMotion) {
        motionTokens(themeset.motion, reducedMotion)
    }

    // The caret and the selection are the theme's ink too. Material derives them from the
    // accent, and a theme with no accent would otherwise get the baseline purple behind a word.
    val selection = remember(colorScheme.primary) {
        TextSelectionColors(
            handleColor = colorScheme.primary,
            backgroundColor = colorScheme.primary.copy(alpha = 0.3f),
        )
    }
    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalMotionTokens provides tokens,
        LocalThemeDefinition provides definition,
        LocalThemeset provides themeset,
        LocalIconShape provides iconMaskShape(themeset.icon),
        LocalResolvedPalette provides palette,
        LocalControls provides themeset.controls,
        LocalDensity provides cappedDensity,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = if (reducedMotion || tokens.still) {
                MotionScheme.standard()
            } else {
                MotionScheme.expressive()
            },
            shapes = shapesFor(themeset.surfaces.cornerRadiusDp),
            typography = AlloType.typography(definition, themeset.type),
        ) {
            // Inside the Material theme, because that is where Material installs its own selection
            // colours: provided outside, they would be replaced a moment later.
            CompositionLocalProvider(LocalTextSelectionColors provides selection) { content() }
        }
    }
}

/**
 * Every surface radius in the app, from the theme's one number.
 *
 * A theme whose surfaces are square is a different launcher from one whose sheets are pillows,
 * and it is the same fact at every size: the small radius is a fraction of the large one, so the
 * whole set moves together instead of five numbers being kept in step by hand.
 */
fun shapesFor(cornerRadiusDp: Float): Shapes {
    val r = cornerRadiusDp.coerceIn(0f, 32f)
    return Shapes(
        extraSmall = RoundedCornerShape((r * 0.4f).dp),
        small = RoundedCornerShape((r * 0.7f).dp),
        medium = RoundedCornerShape(r.dp),
        large = RoundedCornerShape((r * 1.3f).dp),
        extraLarge = RoundedCornerShape((r * 1.6f).dp),
    )
}

/**
 * The theme's own surface, stepped.
 *
 * Every container role used to be the surface colour itself, so anything drawn with one of them
 * was invisible on it: the pie's wedges measured 1.3:1 against the ground, and a panel built from
 * surfaceContainerHigh had no edge at all. Each role now mixes a little of the theme's ink into
 * the surface, in the order Material asks for, so a container is a step above the ground rather
 * than the same colour with a different name.
 */
fun schemeFrom(palette: Palette) = UncomplaceDarkColors.copy(
    background = palette.background,
    surface = palette.surface,
    surfaceContainerLowest = lerp(palette.surface, palette.onSurface, 0.04f),
    surfaceContainerLow = lerp(palette.surface, palette.onSurface, 0.07f),
    surfaceContainer = lerp(palette.surface, palette.onSurface, 0.10f),
    surfaceContainerHigh = lerp(palette.surface, palette.onSurface, 0.16f),
    surfaceContainerHighest = lerp(palette.surface, palette.onSurface, 0.22f),
    onBackground = palette.onSurface,
    onSurface = palette.onSurface,
    onSurfaceVariant = palette.onSurface.copy(alpha = 0.72f),
    // The lines inside a field, a switch and a checkbox come from the same ink as everything
    // else. Left unset they keep the Material default's blue-grey, which is a second colour in a
    // theme that is a ground and an ink.
    outline = palette.onSurface.copy(alpha = 0.45f),
    outlineVariant = palette.onSurface.copy(alpha = 0.20f),
    surfaceVariant = palette.surface,
    // Every other role a Material component can reach for is derived from the theme's own ground
    // and ink as well. The baseline scheme is a purple-accented dark theme, so anything left
    // unstated is a foreign colour: an orange surface tint, a purple container, a grey wash on an
    // inverted snackbar.
    primaryContainer = lerp(palette.surface, palette.onSurface, 0.22f),
    onPrimaryContainer = palette.onSurface,
    inversePrimary = palette.primary,
    tertiaryContainer = lerp(palette.surface, palette.onSurface, 0.16f),
    onTertiaryContainer = palette.onSurface,
    surfaceTint = palette.surface,
    surfaceBright = lerp(palette.surface, palette.onSurface, 0.12f),
    surfaceDim = palette.background,
    inverseSurface = palette.onSurface,
    inverseOnSurface = palette.background,
    // An error is a mark, not a hue. The palette has no red in it, and a red borrowed from
    // Material would be the loudest colour on a page that is already under stress, so the error
    // roles are the theme's own ink and the mark under the field carries the signal.
    error = palette.onSurface,
    onError = palette.background,
    errorContainer = lerp(palette.surface, palette.onSurface, 0.22f),
    onErrorContainer = palette.onSurface,
    primary = palette.primary,
    onPrimary = palette.onPrimary,
    secondary = palette.secondary,
    onSecondary = palette.onPrimary,
    secondaryContainer = palette.secondary,
    onSecondaryContainer = palette.onPrimary,
    tertiary = palette.tertiary,
    onTertiary = palette.onPrimary,
)

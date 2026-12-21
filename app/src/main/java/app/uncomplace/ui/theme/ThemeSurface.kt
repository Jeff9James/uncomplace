package app.uncomplace.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.uncomplace.data.IconStyle
import app.uncomplace.data.Palette
import app.uncomplace.data.Themeset
import app.uncomplace.ui.components.SquircleShape

/**
 * The palette actually in force, after the phone's own light or dark setting has picked between a
 * theme's two grounds. Anything drawing the theme's background by hand reads this rather than
 * `themeset.palette`, which is only the dark ground of a two-ground theme.
 */
val LocalResolvedPalette = androidx.compose.runtime.staticCompositionLocalOf { Palette() }

/** The mask every app icon is drawn through, as the themeset asks for it. */
val LocalIconShape = androidx.compose.runtime.staticCompositionLocalOf<Shape> { SquircleShape() }

/**
 * A themeset applied to whatever is inside it.
 *
 * This is the one place a themeset becomes pixels: the colour scheme, the Allo type scale, the
 * icon mask, the tile geometry and the theme itself are all provided here, and nothing else in
 * the app builds them. The app's own theme ([UncomplaceTheme]) goes through this, and so does
 * every preview, which is what makes a preview a preview: a theme that is not applied is drawn
 * by exactly the code that would draw it if it were.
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
        dynamicDarkColorScheme(context)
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

    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalThemeDefinition provides definition,
        LocalThemeset provides themeset,
        LocalIconShape provides iconShapeFor(themeset.icon),
        LocalResolvedPalette provides palette,
        LocalDensity provides cappedDensity,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = if (reducedMotion) MotionScheme.standard() else MotionScheme.expressive(),
            typography = AlloType.typography(definition, themeset.type.family),
            content = content,
        )
    }
}

/**
 * The mask every app icon is drawn through, as the themeset asks for it.
 *
 * `shape` picks the family and the other two fields only matter inside their own family:
 * `roundness` is the squircle's superellipse power, `cornerRadiusDp` the rounded rectangle's
 * radius. A theme that names `square` gets a rectangle, and there is no path where the mask
 * silently falls back to the squircle for a shape it does not recognise: an unknown value is
 * refused when the JSON is read, not here.
 */
fun iconShapeFor(icon: IconStyle): Shape = when (icon.shape) {
    "circle" -> CircleShape
    "square" -> RectangleShape
    "rounded" -> RoundedCornerShape(icon.cornerRadiusDp.dp)
    else -> SquircleShape(icon.roundness)
}

fun schemeFrom(palette: Palette) = UncomplaceDarkColors.copy(
    background = palette.background,
    surface = palette.surface,
    surfaceContainer = palette.surface,
    surfaceContainerHigh = palette.surface,
    surfaceContainerHighest = palette.surface,
    onBackground = palette.onSurface,
    onSurface = palette.onSurface,
    onSurfaceVariant = palette.onSurface.copy(alpha = 0.72f),
    primary = palette.primary,
    onPrimary = palette.onPrimary,
)

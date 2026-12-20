package app.uncomplace.ui.theme

import android.provider.Settings
import android.os.Build
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.ZeroCornerSize
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import app.uncomplace.data.Palette
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.SquircleShape
import androidx.compose.material3.MotionScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/**
 * The system font scale the launcher honours. Above this, app names and the two-line label
 * reservation stop fitting the grid, so the scale is capped here rather than the layout being
 * allowed to break. See docs/TYPE-SCALE.md.
 */
const val MAX_FONT_SCALE = 1.5f

@Composable
fun UncomplaceTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current

    // The look comes from the themeset in force, which is data. Switching a theme recomposes the
    // whole app, so it applies without a restart. See Themeset.kt for the schema.
    val store = remember(context) { ThemesetStore(context) }
    val themeset = store.current

    val colorScheme = if (themeset.palette.mode == "dynamic" && Build.VERSION.SDK_INT >= 31) {
        dynamicDarkColorScheme(context)
    } else {
        schemeFrom(themeset.palette)
    }

    val themeDefinition = ThemeDefinition(
        id = themeset.id,
        name = themeset.name,
        tileCornerRadiusDp = themeset.grid.tileCornerRadiusDp,
        roundness = themeset.type.roundness,
    )
    val iconShape = iconShapeFor(themeset.icon)

    val reducedMotion = remember(context) {
        Settings.Global.getFloat(
            context.contentResolver,
            Settings.Global.ANIMATOR_DURATION_SCALE,
            1f,
        ) == 0f
    }

    val density = LocalDensity.current
    val cappedDensity = remember(density) {
        Density(
            density = density.density,
            fontScale = density.fontScale.coerceAtMost(MAX_FONT_SCALE),
        )
    }

    CompositionLocalProvider(
        LocalReducedMotion provides reducedMotion,
        LocalThemeDefinition provides themeDefinition,
        LocalThemeset provides themeset,
        LocalThemesetStore provides store,
        LocalIconShape provides iconShape,
        LocalDensity provides cappedDensity,
    ) {
        MaterialExpressiveTheme(
            colorScheme = colorScheme,
            motionScheme = if (reducedMotion) MotionScheme.standard() else MotionScheme.expressive(),
            typography = AlloType.typography(themeDefinition),
            content = content,
        )
    }
}

/** The themeset in force, for anything that needs a value the Material scheme does not carry. */
val LocalThemeset = androidx.compose.runtime.staticCompositionLocalOf { Themeset.Default }

/** The store, so the picker can switch, import, export and delete. */
val LocalThemesetStore = androidx.compose.runtime.staticCompositionLocalOf<ThemesetStore?> { null }

/** The mask every app icon is drawn through, as the themeset asks for it. */
val LocalIconShape = androidx.compose.runtime.staticCompositionLocalOf<Shape> { SquircleShape() }

private fun iconShapeFor(icon: app.uncomplace.data.IconStyle): Shape = when (icon.shape) {
    "circle" -> CircleShape
    "square" -> RectangleShape
    "rounded" -> RoundedCornerShape(icon.cornerRadiusDp.dp)
    else -> SquircleShape(icon.roundness)
}

private fun schemeFrom(palette: Palette) = UncomplaceDarkColors.copy(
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

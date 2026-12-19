package app.uncomplace.ui.theme

import android.provider.Settings
import androidx.compose.material3.MaterialExpressiveTheme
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

    // One palette, on every phone. The launcher used to take its accents from the wallpaper on
    // Android 12+, which made the settings page look like a different app from the home screen.
    // See Color.kt.
    val colorScheme = UncomplaceDarkColors

    val themeDefinition = remember(context) { ThemeRepository(context).loadDefault() }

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

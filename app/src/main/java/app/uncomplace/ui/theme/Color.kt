package app.uncomplace.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * Fallback palette for devices without Material You. The home screen always draws over the
 * wallpaper, so the launcher runs a dark surface palette and lets the system accents come
 * through on Android 12 and up.
 */
val UncomplaceDarkColors = darkColorScheme(
    primary = Color(0xFFE6E1E5),
    onPrimary = Color(0xFF1C1B1F),
    primaryContainer = Color(0xFF3B3742),
    onPrimaryContainer = Color(0xFFE6E1E5),
    secondary = Color(0xFFCAC4CF),
    onSecondary = Color(0xFF1C1B1F),
    surface = Color(0xFF121114),
    onSurface = Color(0xFFF5F3F7),
    surfaceContainerHigh = Color(0xFF211F25),
    onSurfaceVariant = Color(0xFFC9C5D0),
)

package app.uncomplace.ui.theme

import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color

/**
 * The uncomplace palette: near-black surfaces and one orange accent.
 *
 * Every colour role Material 3 asks for is named here. That is the point of this file: a
 * component picks up `primary` or `secondaryContainer` or `surfaceContainerHigh`, and it gets
 * uncomplace rather than the Material baseline. Nothing in the app hand-colours a component,
 * because a component coloured by hand is a component that will be forgotten the next time the
 * palette moves.
 *
 * There is no wallpaper-derived colour. A launcher is on screen more than anything else on the
 * phone, and it should look like itself on every phone. Themesets in step 2 replace this palette
 * as a whole; until then there is exactly one.
 */
val UncomplaceDarkColors = darkColorScheme(
    // The accent: orange, light enough to read on near-black, warm enough to be the only
    // saturated thing on the screen.
    primary = Color(0xFFFF9E64),
    onPrimary = Color(0xFF2A1200),
    primaryContainer = Color(0xFF5A2A00),
    onPrimaryContainer = Color(0xFFFFDCC6),
    inversePrimary = Color(0xFF9C4400),

    // Second and third accents stay grey: the orange is the accent, not one of three.
    secondary = Color(0xFFC9C5D0),
    onSecondary = Color(0xFF1C1B1F),
    secondaryContainer = Color(0xFF3A2208),
    onSecondaryContainer = Color(0xFFFFDCC6),
    tertiary = Color(0xFFD9C48F),
    onTertiary = Color(0xFF221A00),
    tertiaryContainer = Color(0xFF3A2F0A),
    onTertiaryContainer = Color(0xFFF6E2AE),

    // Near-black, from the launcher icon's background up through the container ramp.
    background = Color(0xFF08080B),
    onBackground = Color(0xFFF5F3F7),
    surface = Color(0xFF0E0E12),
    onSurface = Color(0xFFF5F3F7),
    surfaceVariant = Color(0xFF2A2730),
    onSurfaceVariant = Color(0xFFC9C5D0),
    surfaceTint = Color(0xFFFF9E64),
    surfaceBright = Color(0xFF2A2730),
    surfaceDim = Color(0xFF0E0E12),
    surfaceContainerLowest = Color(0xFF07070A),
    surfaceContainerLow = Color(0xFF131218),
    surfaceContainer = Color(0xFF17161C),
    surfaceContainerHigh = Color(0xFF211F25),
    surfaceContainerHighest = Color(0xFF2A2730),

    inverseSurface = Color(0xFFF5F3F7),
    inverseOnSurface = Color(0xFF1C1B1F),

    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF93000A),
    onErrorContainer = Color(0xFFFFDAD6),

    outline = Color(0xFF6B6572),
    outlineVariant = Color(0xFF332F3A),
    scrim = Color(0xFF000000),

    // The fixed roles are the ones a Material component reaches for when it needs a colour that
    // does not change with the surface. Left at the baseline they would leak purple.
    primaryFixed = Color(0xFFFFDCC6),
    primaryFixedDim = Color(0xFFFF9E64),
    onPrimaryFixed = Color(0xFF2A1200),
    onPrimaryFixedVariant = Color(0xFF753400),
    secondaryFixed = Color(0xFFE7E1EC),
    secondaryFixedDim = Color(0xFFC9C5D0),
    onSecondaryFixed = Color(0xFF1C1B1F),
    onSecondaryFixedVariant = Color(0xFF47434E),
    tertiaryFixed = Color(0xFFF6E2AE),
    tertiaryFixedDim = Color(0xFFD9C48F),
    onTertiaryFixed = Color(0xFF221A00),
    onTertiaryFixedVariant = Color(0xFF544600),
)

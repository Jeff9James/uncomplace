package app.uncomplace.ui

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.systemGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp

/**
 * The system insets the launcher lays itself out against.
 *
 * Production never provides these: [systemBarsInsets] then returns Compose's own live
 * `WindowInsets.systemBars`, which updates when the window's insets change. The local exists so
 * a screenshot test can hand the real composables the insets a phone would have, and it is null
 * by default precisely so the production path stays the standard one.
 */
val LocalSystemBars = staticCompositionLocalOf<WindowInsets?> { null }
val LocalSystemGestures = staticCompositionLocalOf<WindowInsets?> { null }

@Composable
fun systemBarsInsets(): WindowInsets = LocalSystemBars.current ?: WindowInsets.systemBars

@Composable
fun systemGestureInsets(): WindowInsets = LocalSystemGestures.current ?: WindowInsets.systemGestures

/**
 * The band directly under the status bar that holds the settings mark. The drawer reserves the
 * same height at its top so the search field never runs under the mark.
 */
val SettingsMarkBandHeight = 56.dp

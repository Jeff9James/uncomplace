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
 * They are a composition local for one reason: a screenshot test has no system bars, and the
 * only honest way to prove that nothing is drawn underneath them is to hand the real
 * composables the same insets a phone would. [MainActivity] provides the window's real values
 * once; the tests provide simulated ones.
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

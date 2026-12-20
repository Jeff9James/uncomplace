package app.uncomplace.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Themeset
import app.uncomplace.ui.WallpaperScrim
import app.uncomplace.ui.theme.ThemeSurface

/**
 * A home screen under a themeset that may not be the one in force.
 *
 * It is drawn at a real phone width and then scaled to whatever box it is given, rather than
 * being laid out small: the grid density, the icon size, the clock, the label treatment and the
 * scrim are the theme's own numbers, and a preview that re-derived them at a smaller size would
 * stop being evidence of what the theme does.
 *
 * What it does not show is the system wallpaper, which the launcher only sees through the window.
 * A stand-in wash of the theme's primary stands in for it, which is what makes the scrim's
 * strength visible at all.
 */
@Composable
fun HomePreview(
    themeset: Themeset,
    apps: List<InstalledApp>,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier = modifier) {
        val width = maxWidth
        val height = maxHeight
        if (width <= 0.dp || height <= 0.dp) return@BoxWithConstraints
        // The preview is composed in the theme's own dp and scaled by density rather than by a
        // graphics transform: every dp and sp inside shrinks by the same factor, so the grid
        // density, the icon size and the clock are the theme's numbers at a smaller size, and
        // the text is rasterised at the size it is drawn instead of being scaled down as pixels.
        val scale = width.value / NOMINAL_WIDTH_DP
        val density = LocalDensity.current
        val previewDensity = remember(density, scale) {
            Density(density = density.density * scale, fontScale = 1f)
        }
        CompositionLocalProvider(LocalDensity provides previewDensity) {
            // The type scale is pinned to 1: a phone set to a large font must not change what
            // the preview is showing.
            ThemeSurface(themeset = themeset, fontScale = 1f) {
                HomePreviewBody(themeset = themeset, apps = apps)
            }
        }
    }
}

@Composable
private fun HomePreviewBody(themeset: Themeset, apps: List<InstalledApp>) {
    val columns = if (themeset.grid.columns == 0) AUTO_COLUMNS else themeset.grid.columns
    Box(modifier = Modifier.fillMaxSize().background(themeset.palette.background)) {
        // The stand-in wallpaper. It is the theme's own accent, so a theme with a soft palette
        // reads soft here for the same reason it does on the phone.
        Box(
            modifier = Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to themeset.palette.primary.copy(alpha = 0.55f),
                    0.55f to themeset.palette.background,
                    1f to themeset.palette.background,
                ),
            ),
        )
        WallpaperScrim(themeset.wallpaper.scrim)
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp)) {
            Spacer(Modifier.height(STATUS_BAND_DP.dp))
            PreviewClock(themeset)
            Spacer(Modifier.height(CLOCK_GAP_DP.dp))
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalArrangement = Arrangement.spacedBy(themeset.grid.rowSpacingDp.dp),
                userScrollEnabled = false,
            ) {
                items(apps, key = { it.componentName.flattenToString() }) { app ->
                    AppTile(
                        app = app,
                        onClick = {},
                        onLongClick = {},
                        iconSizeDp = themeset.grid.iconSizeDp,
                        labelLines = themeset.grid.labelLines,
                    )
                }
            }
        }
    }
}

/** The clock, in the shape the theme asks for: large, compact or monospaced. */
@Composable
private fun PreviewClock(themeset: Themeset) {
    val time = "8:41"
    val date = "Saturday 19 December"
    val style = themeset.clock.style
    if (style == "compact") {
        Text(
            text = if (themeset.clock.showDate) "$time · Sat 19 Dec" else time,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        return
    }
    val timeStyle = if (style == "mono") {
        MaterialTheme.typography.displayMedium.copy(fontFamily = FontFamily.Monospace)
    } else {
        MaterialTheme.typography.displayMedium
    }
    Column {
        Text(
            text = time,
            style = timeStyle,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (themeset.clock.showDate) {
            Text(
                text = date,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** The width a preview is composed at before it is scaled: a phone, in dp. */
private const val NOMINAL_WIDTH_DP = 360f

/** The columns a phone gets when a theme leaves the grid automatic. */
private const val AUTO_COLUMNS = 4

private const val STATUS_BAND_DP = 26
private const val CLOCK_GAP_DP = 12

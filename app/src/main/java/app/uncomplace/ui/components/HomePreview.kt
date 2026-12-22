package app.uncomplace.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import app.uncomplace.data.ClockStyle
import app.uncomplace.data.GlassStyle
import app.uncomplace.data.GridStyle
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Themeset
import android.text.format.DateFormat
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import app.uncomplace.ui.FooterBand
import app.uncomplace.ui.WallpaperScrim
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import app.uncomplace.ui.theme.LocalResolvedPalette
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

/** Lattice ink: 0.09 measured 1.31 against the canon floor of 1.6, so the ground read as a flat fill. */
internal const val LATTICE_ALPHA = 0.16f

/** 6dp pitch: the printed-grid look at normal viewing distance without turning into moire. */
internal val LATTICE_SPACING = 6.dp

/**
 * The lattice of dots a panel is printed on: one dot every [spacing], in the ink colour at a
 * whisper of an alpha, so it reads as paper rather than as a pattern.
 */
@Composable
internal fun DotLattice(
    color: Color,
    spacing: Dp = 8.dp,
    radius: Dp = 0.7.dp,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val step = spacing.toPx()
        val dot = radius.toPx()
        var y = step
        while (y < size.height) {
            var x = step
            while (x < size.width) {
                drawCircle(color = color, radius = dot, center = Offset(x, y))
                x += step
            }
            y += step
        }
    }
}

@Composable
private fun HomePreviewBody(themeset: Themeset, apps: List<InstalledApp>) {
    val columns = if (themeset.grid.columns == 0) AUTO_COLUMNS else themeset.grid.columns
    val list = themeset.grid.flow == GridStyle.FLOW_LIST
    val palette = LocalResolvedPalette.current
    // The preview shows the real clock: a made-up time is a number on screen that is not true.
    val now by rememberNow()
    val is24Hour = DateFormat.is24HourFormat(LocalContext.current)
    val time = remember(now, is24Hour) {
        now.format(DateTimeFormatter.ofPattern(if (is24Hour) "HH:mm" else "h:mm"))
    }
    val date = remember(now) { now.format(DateTimeFormatter.ofPattern("EEEE d MMMM")) }
    val shortDate = remember(now) { now.format(DateTimeFormatter.ofPattern("EEE d MMM")) }
    val clock = themeset.clock
    val glass = themeset.glass
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
    val backdrop = rememberPreviewBackdrop(glass, constraints.maxWidth, constraints.maxHeight)
    CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
    Box(modifier = Modifier.fillMaxSize().background(palette.background)) {
        if (!themeset.wallpaper.solid) {
            // The stand-in wallpaper. It is the theme's own accent, so a theme with a soft
            // palette reads soft here for the same reason it does on the phone. A theme that
            // paints its own ground has no wallpaper to stand in for. A glass theme gets the
            // wallpaper the sheet is drawn on instead, because a blur or a gradient has no edges
            // in it and a bend that bends nothing shows nothing.
            if (glass.draws() && backdrop != null) {
                Image(
                    bitmap = backdrop.bitmap.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Box(
                    modifier = Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            0f to palette.primary.copy(alpha = 0.55f),
                            0.55f to palette.background,
                            1f to palette.background,
                        ),
                    ),
                )
            }
            WallpaperScrim(themeset.wallpaper.scrim, themeset.surfaces.scrimColor)
        }
        TextureLayer(texture = themeset.texture, color = MaterialTheme.colorScheme.onSurface)
        if (false) {
            DotLattice(
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = LATTICE_ALPHA),
                spacing = LATTICE_SPACING,
            )
        }
        // The theme's own margins, asymmetry included. The preview used to draw every theme with
        // one fixed 14/10 margin, which is part of why nine themes read as one theme in nine
        // colours: the density and the gutters are the theme's, not the preview's.
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(
                    start = themeset.grid.startInsetDp().dp,
                    end = themeset.grid.endInsetDp().dp,
                ),
        ) {
            Spacer(Modifier.height(STATUS_BAND_DP.dp))
            if (clock.placement == ClockStyle.PLACEMENT_TOP) {
                ThemeClock(
                    themeset = themeset,
                    timeText = time,
                    dateText = date,
                    shortDateText = shortDate,
                )
                Spacer(Modifier.height(CLOCK_GAP_DP.dp))
            }
            if (list) {
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalArrangement = Arrangement.spacedBy(themeset.grid.rowSpacingDp.dp),
                    userScrollEnabled = false,
                ) {
                    itemsIndexed(
                        items = apps,
                        key = { _, app -> app.componentName.flattenToString() },
                    ) { index, app ->
                        AppTile(
                            app = app,
                            onClick = {},
                            onLongClick = {},
                            iconSizeDp = themeset.grid.iconSizeDp,
                            labelLines = themeset.grid.labelLines,
                            row = true,
                            index = if (themeset.grid.listIndex) index else -1,
                        )
                    }
                }
            } else {
                LazyVerticalGrid(
                    columns = GridCells.Fixed(columns),
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(themeset.grid.columnSpacingDp.dp),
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
            if (clock.placement == ClockStyle.PLACEMENT_BOTTOM) {
                Spacer(Modifier.height(CLOCK_GAP_DP.dp))
                ThemeClock(
                    themeset = themeset,
                    timeText = time,
                    dateText = date,
                    shortDateText = shortDate,
                )
            }
            if (glass.draws() && glass.dock) {
                // The dock is a band: the grid stops above it rather than running under it.
                Spacer(Modifier.height(DOCK_BAND_DP.dp))
            }
            FooterBand(themeset = themeset, appCount = apps.size, bottomInset = 0.dp)
        }
        if (glass.draws() && glass.dock && apps.isNotEmpty()) {
            GlassDock(
                apps = apps.take(GlassStyle.DOCK_SLOTS),
                glass = glass,
                sheetRadiusDp = themeset.surfaces.cornerRadiusDp,
                iconSizeDp = themeset.grid.iconSizeDp,
                bottomInset = 0.dp,
                onLaunch = { _, _ -> },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
    }
    }
    }
}

/**
 * The wallpaper a glass preview is drawn on, loaded from the asset the sheet is drawn on too.
 *
 * A preview has no system wallpaper to read, and glass with nothing behind it is a frosted tile
 * rather than glass. This is the same file `scripts/render_layout.py` draws the sheet on, so the
 * two can be compared.
 */
@Composable
private fun rememberPreviewBackdrop(glass: GlassStyle, widthPx: Int, heightPx: Int): GlassBackdrop? {
    if (!glass.draws() || widthPx <= 0 || heightPx <= 0) return null
    val context = LocalContext.current
    return remember(widthPx, heightPx) {
        val bitmap = runCatching {
            context.assets.open(PREVIEW_WALLPAPER).use { BitmapFactory.decodeStream(it) }
        }.getOrNull() ?: return@remember null
        val scale = maxOf(widthPx / bitmap.width.toFloat(), heightPx / bitmap.height.toFloat())
        GlassBackdrop(
            bitmap = bitmap,
            blurred = null,
            scale = scale,
            offsetX = (widthPx - bitmap.width * scale) / 2f,
            offsetY = (heightPx - bitmap.height * scale) / 2f,
        )
    }
}

/** The wallpaper the glass theme is drawn on, in the app's assets and in the reference renderer. */
private const val PREVIEW_WALLPAPER = "wallpapers/detail.png"

/** The band a glass dock needs under the grid: the sheet, and the air under it. */
private const val DOCK_BAND_DP = 98

/** Ticks over only when the displayed minute changes, so the preview shows the real time. */
@Composable
private fun rememberNow(): State<LocalDateTime> =
    produceState(initialValue = LocalDateTime.now()) {
        while (true) {
            val current = LocalDateTime.now()
            value = current
            val millisIntoMinute = current.second * 1_000L + current.nano / 1_000_000L
            delay((60_000L - millisIntoMinute).coerceAtLeast(500L))
        }
    }

/** The width a preview is composed at before it is scaled: a phone, in dp. */
private const val NOMINAL_WIDTH_DP = 360f

/** The columns a phone gets when a theme leaves the grid automatic. */
private const val AUTO_COLUMNS = 4

private const val STATUS_BAND_DP = 26
private const val CLOCK_GAP_DP = 12

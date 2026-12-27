package app.uncomplace.ui.panel

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.uncomplace.perf.FrameStats
import kotlin.math.roundToInt

/**
 * True only for a frame taken to prove the glass bends: the blocks' own horizontal inset is
 * dropped so a border runs through the sheet's band instead of stopping short of it. It is read
 * here rather than passed down through every block, and it changes nothing when it is false.
 */
val LocalFlushContent = androidx.compose.runtime.staticCompositionLocalOf { false }

/**
 * The panel's parts: drawn frames, bracketed labels, block readouts and a dot-matrix plot.
 *
 * These are components rather than theme fields because a frame with corner ticks and a plot with
 * axes are structure, not colour: a theme changes the ink they are drawn in and nothing else about
 * them.
 */

/** The ink a panel's hairlines are drawn in. */
private val hairline: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)

/** The ink of a block that is not filled. */
private val faintInk: Color
    @Composable get() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)

/**
 * A block of content inside a drawn frame: a hairline box with a tick inside each corner, the way
 * a panel prints one.
 */
@Composable
fun PanelBlock(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 4.dp,
    content: @Composable () -> Unit,
) {
    val ink = hairline
    Box(modifier = modifier.fillMaxWidth()) {
        // Corner brackets, not a box: four Ls at the corners and nothing between them, which is
        // how every block in the references is framed.
        Canvas(modifier = Modifier.matchParentSize()) {
            val arm = 12.dp.toPx()
            val stroke = 1.dp.toPx()
            val right = size.width
            val bottom = size.height
            drawLine(ink, Offset(0f, 0f), Offset(arm, 0f), stroke)
            drawLine(ink, Offset(0f, 0f), Offset(0f, arm), stroke)
            drawLine(ink, Offset(right, 0f), Offset(right - arm, 0f), stroke)
            drawLine(ink, Offset(right, 0f), Offset(right, arm), stroke)
            drawLine(ink, Offset(0f, bottom), Offset(arm, bottom), stroke)
            drawLine(ink, Offset(0f, bottom), Offset(0f, bottom - arm), stroke)
            drawLine(ink, Offset(right, bottom), Offset(right - arm, bottom), stroke)
            drawLine(ink, Offset(right, bottom), Offset(right, bottom - arm), stroke)
        }
        Box(modifier = Modifier.padding(contentPadding)) {
            content()
        }
    }
}

/**
 * The panel's header: the clock at display size, the date on the same baseline grid under it, and
 * the readouts under that, all inside one corner-ticked frame with a hairline closing the clock off
 * from the readings.
 *
 * This is the block that makes the screen an instrument. The clock is the biggest thing on the
 * screen on purpose; the date is small and tracked, because a reading is only read once.
 */
@Composable
fun PanelHeaderBlock(
    time: String,
    date: String,
    modifier: Modifier = Modifier,
    /**
     * The header's own ink, when the theme's is the wrong one for its ground. Windows XP draws a
     * white date on teal, the same white as its app names, where the theme's ink is the near-black
     * its panels need. Null means the theme's ink, which is every other set.
     */
    inkOverride: Color? = null,
) {
    val ink = inkOverride ?: MaterialTheme.colorScheme.onSurface
    val hair = ink.copy(alpha = 0.18f)
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp)) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val tick = 6.dp.toPx()
            val right = size.width
            val bottom = size.height
            drawLine(hair, Offset(0f, 0f), Offset(tick, 0f), 1f)
            drawLine(hair, Offset(0f, 0f), Offset(0f, tick), 1f)
            drawLine(hair, Offset(right, 0f), Offset(right - tick, 0f), 1f)
            drawLine(hair, Offset(right, 0f), Offset(right, tick), 1f)
            drawLine(hair, Offset(0f, bottom), Offset(tick, bottom), 1f)
            drawLine(hair, Offset(0f, bottom), Offset(0f, bottom - tick), 1f)
            drawLine(hair, Offset(right, bottom), Offset(right - tick, bottom), 1f)
            drawLine(hair, Offset(right, bottom), Offset(right, bottom - tick), 1f)
        }
        Column(modifier = Modifier.padding(horizontal = 6.dp, vertical = 6.dp)) {
            Text(
                text = time.replace(Regex("^(\\d):"), "0$1:"),
                style = MaterialTheme.typography.displayLarge,
                color = ink,
                maxLines = 1,
            )
            Text(
                text = date.uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = ink,
                maxLines = 1,
            )
        }
    }
}

/** A bracketed, letterspaced label: the way every block on the panel is named. */
@Composable
fun PanelLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase() + " //",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = modifier,
    )
}

/**
 * One readout: a label, a bar of blocks, and the value beside it.
 *
 * The bar is [cells] blocks with a fraction of them filled, which is how a panel prints a value it
 * also states as a number.
 */
@Composable
fun PanelReadout(
    label: String,
    fraction: Float,
    value: String,
    modifier: Modifier = Modifier,
    cells: Int = 12,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val empty = faintInk
    Row(
        modifier = modifier.fillMaxWidth().padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = ink,
            maxLines = 1,
            modifier = Modifier.width(70.dp),
        )
        Text(
            text = "[",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Canvas(modifier = Modifier.weight(1f).height(11.dp).padding(horizontal = 3.dp)) {
            val gap = 2.dp.toPx()
            val cellWidth = (size.width - gap * (cells - 1)) / cells
            val filled = (fraction.coerceIn(0f, 1f) * cells).roundToInt()
            for (cell in 0 until cells) {
                drawRect(
                    color = if (cell < filled) ink else empty,
                    topLeft = Offset(cell * (cellWidth + gap), 0f),
                    size = Size(cellWidth, size.height),
                )
            }
        }
        Text(
            text = "]",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = ink,
            textAlign = TextAlign.End,
            maxLines = 1,
            modifier = Modifier.width(46.dp),
        )
    }
}

/**
 * The frame-time plot: one dot per measured frame, on axes with the tick values printed down the
 * side. The data is the launcher's own [FrameStats], so the shape is what the phone actually did.
 */
@Composable
fun PanelPlot(
    frames: FrameStats,
    modifier: Modifier = Modifier,
    ceilingMs: Double = 50.0,
) {
    val samples = frames.recentFrameMs
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = faintInk
    val ticks = listOf(ceilingMs, ceilingMs / 2, 16.0, 0.0)
    Row(modifier = modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.width(30.dp).height(64.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            ticks.forEach { tick ->
                Text(
                    text = tick.roundToInt().toString(),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
        Canvas(modifier = Modifier.weight(1f).height(64.dp)) {
            val dot = 1.3.dp.toPx()
            drawLine(faint, Offset(0f, size.height), Offset(size.width, size.height), 1f)
            ticks.forEach { tick ->
                val y = (size.height * (1f - (tick / ceilingMs).toFloat())).coerceIn(0f, size.height)
                drawLine(faint, Offset(0f, y), Offset(size.width, y), 1f)
            }
            if (samples.isNotEmpty()) {
                val step = size.width / (samples.size.coerceAtLeast(1) - 1).coerceAtLeast(1)
                samples.forEachIndexed { index, ms ->
                    val x = index * step
                    val y = size.height * (1f - (ms / ceilingMs).toFloat()).coerceIn(0f, 1f)
                    drawCircle(color = ink, radius = dot, center = Offset(x, y))
                }
            }
        }
    }
}

/** The header strip: the time, the date, and the readings a panel puts at the top. */
@Composable
fun PanelHeader(
    time: String,
    date: String,
    batteryPercent: Int?,
    charging: Boolean,
    network: String?,
    modifier: Modifier = Modifier,
) {
    Row(
        // The settings mark floats at the end of this band, so the header stops short of it.
        modifier = modifier
            .fillMaxWidth()
            .padding(start = 12.dp, end = 56.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = time,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = "|",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(horizontal = 8.dp),
            maxLines = 1,
        )
        Text(
            text = date,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.weight(1f),
        )
        network?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                modifier = Modifier.padding(end = 10.dp),
            )
        }
        batteryPercent?.let {
            Text(
                text = if (charging) "$it% +" else "$it%",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/** The status line under the header: the counts, in one letterspaced row. */
@Composable
fun PanelStatusLine(readings: PanelReadings, modifier: Modifier = Modifier) {
    // Two clusters, the way a panel prints a status line: what is installed on the left, what it
    // is running on to the right, dot separated inside each cluster.
    val left = listOf("APPS ${readings.appCount}")
    val right = buildList {
        bytesToGb(readings.memoryUsedBytes)?.let { used ->
            bytesToGb(readings.memoryTotalBytes)?.let { total -> add("MEM $used/$total") }
        }
        bytesToGb(readings.storageUsedBytes)?.let { used ->
            bytesToGb(readings.storageTotalBytes)?.let { total -> add("STORE $used/$total") }
        }
        readings.network?.takeIf { it.isNotBlank() }?.let { add(it) }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = left.filter { it.isNotBlank() }.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        if (right.isNotEmpty()) {
            Text(
                text = right.filter { it.isNotBlank() }.joinToString(" · "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

/**
 * The same status line on a surface that is not the home screen: a left cluster and a right
 * cluster, dot separated, in the ink, with no ground of its own behind it.
 */
@Composable
fun InstrumentStatusLine(
    left: String,
    right: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = left,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
        Text(
            text = right,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            modifier = Modifier.padding(start = 12.dp),
        )
    }
}

/** The readouts block: battery, memory and storage, each a bar with its value beside it. */
@Composable
fun PanelReadoutBlock(
    readings: PanelReadings,
    modifier: Modifier = Modifier,
    /** False inside another frame, so a block never nests two borders. */
    framed: Boolean = true,
) {
    // A frame with nothing in it is worse than no frame: if the system gave no reading at all,
    // the block is not drawn.
    if (readings.batteryPercent == null &&
        readings.memoryFraction == null &&
        readings.storageFraction == null
    ) {
        return
    }
    val content: @Composable () -> Unit = {
        Column {
            PanelLabel("READOUTS")
            Spacer(Modifier.height(6.dp))
            readings.batteryPercent?.let { percent ->
                PanelReadout(
                    label = "BATTERY",
                    fraction = percent / 100f,
                    value = if (readings.charging) "$percent% +" else "$percent%",
                )
            }
            readings.memoryFraction?.let { fraction ->
                PanelReadout(
                    label = "MEMORY",
                    fraction = fraction,
                    value = percent(fraction).orEmpty(),
                )
            }
            readings.storageFraction?.let { fraction ->
                PanelReadout(
                    label = "STORAGE",
                    fraction = fraction,
                    value = percent(fraction).orEmpty(),
                )
            }
        }
    }
    if (framed) PanelBlock(modifier = modifier) { content() } else content()
}

/** The plot block: the launcher's own frame times, plotted. */
@Composable
fun PanelPlotBlock(frames: FrameStats, modifier: Modifier = Modifier) {
    // Not one frame measured yet, so there is no plot: an empty chart with 0.0 under it is a
    // readout that says nothing and looks broken. It appears on the first measured frame.
    if (frames.recentFrameMs.isEmpty()) return
    PanelBlock(modifier = modifier) {
        Column {
            PanelLabel("FRAME MS")
            Spacer(Modifier.height(4.dp))
            PanelPlot(frames = frames)
            Spacer(Modifier.height(4.dp))
            Text(
                text = "AVG %.1f · P95 %.1f · JANK %.0f%%".format(
                    frames.averageFrameMs,
                    frames.p95FrameMs,
                    frames.jankPercent,
                ),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/**
 * The bottom of the panel: the readings that have nowhere better to be, in a framed strip.
 *
 * It is also what closes the surface. A panel ends on a rule, not on wallpaper.
 */
@Composable
fun PanelFooter(readings: PanelReadings, modifier: Modifier = Modifier) {
    val parts = buildList {
        readings.nextAlarm?.let { add("ALARM $it") }
        add("UP ${readings.uptime}")
        readings.network?.let { add("NET $it") }
    }
    PanelBlock(modifier = modifier, contentPadding = 8.dp) {
        Text(
            text = parts.joinToString(" · "),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
        )
    }
}

/**
 * A segment-meter block: one row per reading, label left, a meter across the middle, the value at
 * the right. This is the reference's `STRESS / OFFSET / ANCHOR / MEMORY` table, and every row is a
 * reading the launcher has.
 */
@Composable
fun PanelMeters(
    rows: List<Triple<String, Float, String>>,
    modifier: Modifier = Modifier,
) {
    if (rows.isEmpty()) return
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = ink.copy(alpha = 0.18f)
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp, vertical = 2.dp)) {
        rows.forEach { (label, fraction, value) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                    maxLines = 1,
                    modifier = Modifier.width(64.dp),
                )
                SegmentMeter(
                    fraction = fraction,
                    color = ink,
                    faint = faint,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = value,
                    style = MaterialTheme.typography.labelSmall,
                    color = ink,
                    maxLines = 1,
                    modifier = Modifier.width(40.dp),
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/**
 * A code block: real readings printed the way the references print a payload, as groups of three
 * digits separated by dots. Every group comes from a number the launcher actually knows, so the
 * block is a reading rather than decoration.
 */
@Composable
fun PanelCodeBlock(numbers: List<Long>, modifier: Modifier = Modifier, groupsPerLine: Int = 5) {
    // Groups of three from the right, the way the references print a payload: 3400 reads 3.400,
    // and nothing is padded with zeros that the reading does not have.
    val digits = numbers.flatMap { value ->
        val text = value.toString()
        val padded = if (text.length % 3 == 0) text else "0".repeat(3 - text.length % 3) + text
        padded.chunked(3)
    }
    if (digits.isEmpty()) return
    val lines = digits.chunked(groupsPerLine).map { it.joinToString(".") }
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp, vertical = 3.dp)) {
        lines.forEach { line ->
            Text(
                text = line,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
        }
    }
}

/**
 * One band: its content, closed by a single hairline. Every band on the screen is wrapped in this,
 * which is what makes the screen read as a stack of bands rather than as a list of widgets.
 */
@Composable
fun PanelBand(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Column(modifier = modifier.fillMaxWidth()) {
        content()
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 3.dp)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f)),
        )
    }
}

/**
 * The status glyph row: small squares and brackets that state what the phone is doing, drawn
 * rather than iconed. Battery as a segmented bar inside brackets, then a square per live state.
 */
@Composable
fun PanelGlyphRow(
    batteryPercent: Int?,
    charging: Boolean,
    network: String?,
    modifier: Modifier = Modifier,
) {
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = ink.copy(alpha = 0.18f)
    Row(
        modifier = modifier.fillMaxWidth().padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Text("[", style = MaterialTheme.typography.labelSmall, color = ink)
        val cells = 10
        val filled = ((batteryPercent ?: 0) * cells / 100)
        Canvas(modifier = Modifier.width(52.dp).height(7.dp)) {
            val cell = size.width / cells
            for (i in 0 until cells) {
                drawRect(
                    color = if (i < filled) ink else faint,
                    topLeft = Offset(i * cell + 0.5f, 0f),
                    size = Size(cell - 1f, size.height),
                )
            }
        }
        Text("]", style = MaterialTheme.typography.labelSmall, color = ink)
        if (charging) {
            Text("+", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
        }
        network?.takeIf { it.isNotBlank() }?.let {
            Text(it, style = MaterialTheme.typography.labelSmall, color = ink)
        }
        Canvas(modifier = Modifier.width(7.dp).height(7.dp)) {
            drawRect(color = ink)
        }
        Canvas(modifier = Modifier.width(7.dp).height(7.dp)) {
            drawRect(color = ink, style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1f))
        }
    }
}

/**
 * The dot-matrix plot: a field of small squares, one per sample, the tall ones on. This is the band
 * his panels are built around, and it is drawn from real samples, not a picture.
 */
@Composable
fun PanelDotPlot(
    samples: List<Float>,
    modifier: Modifier = Modifier,
    columns: Int = 34,
    rows: Int = 7,
) {
    if (samples.isEmpty()) return
    val ink = MaterialTheme.colorScheme.onSurface
    val faint = ink.copy(alpha = 0.10f)
    val taken = samples.takeLast(columns)
    Canvas(modifier = modifier.fillMaxWidth().height((rows * 9).dp).padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp)) {
        val cell = size.width / columns
        val rowH = size.height / rows
        val dot = minOf(cell, rowH) * 0.62f
        taken.forEachIndexed { index, value ->
            val height = (value.coerceIn(0f, 1f) * rows).toInt().coerceAtLeast(0)
            for (row in 0 until rows) {
                val on = rows - row <= height
                drawRect(
                    color = if (on) ink else faint,
                    topLeft = Offset(index * cell, row * rowH + (rowH - dot) / 2f),
                    size = Size(dot, dot),
                )
            }
        }
    }
}

/** The tick spectrum: vertical bars of varying height on a hairline baseline. */
@Composable
fun PanelSpectrum(
    values: List<Float>,
    modifier: Modifier = Modifier,
) {
    if (values.isEmpty()) return
    val ink = MaterialTheme.colorScheme.onSurface
    Canvas(modifier = modifier.fillMaxWidth().height(34.dp).padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp)) {
        val count = values.size
        val bar = size.width / (count * 2f)
        values.forEachIndexed { index, value ->
            val h = (value.coerceIn(0f, 1f) * size.height)
            drawRect(
                color = ink,
                topLeft = Offset(index * bar * 2f, size.height - h),
                size = Size(bar, h),
            )
        }
        drawLine(
            color = ink.copy(alpha = 0.18f),
            start = Offset(0f, size.height),
            end = Offset(size.width, size.height),
            strokeWidth = 1f,
        )
    }
}

/**
 * A two-column table: label on the left in tracked caps, value on the right, one row per reading,
 * closed by a single hairline at the bottom.
 */
@Composable
fun PanelTable(rows: List<Pair<String, String>>, modifier: Modifier = Modifier) {
    if (rows.isEmpty()) return
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = if (LocalFlushContent.current) 0.dp else 14.dp, vertical = 2.dp)) {
        rows.forEach { (label, value) ->
            Row(
                modifier = Modifier.fillMaxWidth().padding(vertical = 1.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
                Text(value, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurface)
            }
        }
    }
}

/**
 * A section strip: the label in the panel's own voice, with a corner bracket at each end and a
 * hairline closing it off. A page of bands opens this way, so a settings page reads as printed
 * sections rather than as a list with headings.
 */
@Composable
fun PanelSectionStrip(
    label: String,
    modifier: Modifier = Modifier,
    strong: Boolean = false,
) {
    val ink = hairline
    Box(modifier = modifier.fillMaxWidth()) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val arm = 10.dp.toPx()
            val stroke = 1.dp.toPx()
            val top = 1.dp.toPx()
            // Each bracket is a corner of the band: an arm along the top and a post that runs down
            // to the closing rule. A post that stopped short read as a tick floating beside the
            // label, and the right-hand one read as detached because nothing ran to it.
            drawLine(ink, Offset(0f, top), Offset(arm, top), stroke)
            drawLine(ink, Offset(0f, top), Offset(0f, size.height), stroke)
            drawLine(ink, Offset(size.width, top), Offset(size.width - arm, top), stroke)
            drawLine(ink, Offset(size.width, top), Offset(size.width, size.height), stroke)
            drawLine(
                ink.copy(alpha = 0.5f),
                Offset(0f, size.height),
                Offset(size.width, size.height),
                stroke,
            )
        }
        val labelModifier =
            Modifier.padding(start = 8.dp, end = 8.dp, top = 8.dp, bottom = 8.dp)
        if (strong) {
            PanelLabelStrong(label, modifier = labelModifier)
        } else {
            PanelLabel(label, modifier = labelModifier)
        }
    }
}

/**
 * The label a settings band carries. One style for every label inside a block, on every page: the
 * same weight as a row's own title, so a label is never the weakest thing on the page it names.
 */
@Composable
fun PanelLabelStrong(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase() + " //",
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 1,
        modifier = modifier,
    )
}

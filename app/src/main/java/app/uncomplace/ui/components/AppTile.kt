package app.uncomplace.ui.components

import android.graphics.Rect as AndroidRect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.uncomplace.R
import app.uncomplace.data.IconArtwork
import app.uncomplace.data.IconOverrides
import app.uncomplace.data.IconStyle
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.LabelStyle
import app.uncomplace.data.Palette
import app.uncomplace.ui.theme.LocalMotionTokens
import app.uncomplace.ui.theme.LocalResolvedPalette
import app.uncomplace.ui.theme.LocalIconShape
import app.uncomplace.ui.theme.LocalThemeDefinition
import app.uncomplace.ui.theme.LocalThemeset
import app.uncomplace.ui.theme.Motion

/**
 * One app on the home screen: its real icon, its label, and the two things a finger can do
 * to it. Press feedback lands on touch-down rather than on release, and it is drawn on the
 * layer so a press never recomposes the grid.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun AppTile(
    app: InstalledApp,
    onClick: (AndroidRect) -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconSizeDp: Int = 52,
    labelLines: Int = 2,
    selected: Boolean = false,
    /** A list flow draws the app as a row: index, icon, name beside it, a hairline under it. */
    row: Boolean = false,
    /** The row's number, when the theme numbers its list. -1 draws no number. */
    index: Int = -1,
) {
    val haptics = LocalHapticFeedback.current
    val themeDefinition = LocalThemeDefinition.current
    // The theme's label treatment: one of the few things a theme can change that is visible in
    // the grid itself rather than in a menu.
    val themeset = LocalThemeset.current
    val palette = LocalResolvedPalette.current
    val tokens = LocalMotionTokens.current
    val labelTreatment = themeset.type.labelStyle
    val labelText = if (labelTreatment == "upper") app.label.uppercase() else app.label
    val measurer = rememberTextMeasurer()
    val tileShape = RoundedCornerShape(themeDefinition.tileCornerRadiusDp.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = remember { Animatable(1f) }
    var bounds by remember { mutableStateOf(AndroidRect()) }

    LaunchedEffect(pressed, tokens) {
        when {
            tokens.still -> scale.snapTo(1f)
            pressed -> scale.animateTo(tokens.pressScale, tokens.pressSpec())
            else -> scale.animateTo(1f, tokens.releaseSpec())
        }
    }

    // Allocated once per typography, not on every recomposition of every tile.
    // Five and six column grids get 12sp: 13sp at six columns pushes names past the cell and
    // the label truncates, which is the fault the audit measured.
    // One size for every app on the grid. The label used to shrink per name until the name fitted
    // its cell, which drew a two-line name at full size next to a one-word name reduced to a
    // hairline: the grid read as a mistake. A name that does not fit is cut with an ellipsis at the
    // one size, which is the same treatment for every app.
    val labelSize = GRID_LABEL_SP.sp
    val baseLabel = MaterialTheme.typography.labelLarge.copy(fontSize = labelSize)
    val labelSpec = themeset.label
    val labelStyle = remember(baseLabel, labelTreatment, labelSpec) {
        val treated = when (labelTreatment) {
            // No second family: a theme that asks for mono gets the theme's own face, which for
            // the pixel theme is already monospaced, with tabular figures and wider tracking.
            "mono" -> baseLabel.copy(letterSpacing = 0.05.em)
            "wide" -> baseLabel.copy(letterSpacing = 0.04.em)
            else -> baseLabel
        }
        treated.copy(
            // A name over a wallpaper needs the platform's treatment whether or not the theme
            // asked for one: white text on a light photograph is unreadable, and his own screen
            // has "Documents" and "Gallery" sitting on pale branches. A plate is the stronger
            // treatment; when the theme has none, the shadow is the one that always applies.
            shadow = if (labelSpec.shadow || labelSpec.plate == LabelStyle.PLATE_NONE || labelSpec.plate.isEmpty()) {
                Shadow(
                    color = Color.Black.copy(alpha = 0.45f),
                    offset = Offset(0f, 1f),
                    blurRadius = 6f,
                )
            } else {
                null
            },
        )
    }
    // A plate behind the name is what makes a label readable on a bright wallpaper without
    // darkening the whole screen. The text flips to the ground when the plate is the ink.
    //
    // A plate behind the name is what makes a label readable on a bright wallpaper without
    // darkening the whole screen. The text flips to the ground when the plate is the ink.
    val labelPlateColor = when (labelSpec.plate) {
        LabelStyle.PLATE_INK -> palette.onSurface
        LabelStyle.PLATE_SURFACE -> palette.surface
        LabelStyle.PLATE_TINT -> palette.background
        else -> null
    }
    val labelColor = labelSpec.color?.let {
        runCatching { androidx.compose.ui.graphics.Color(android.graphics.Color.parseColor(it)) }
            .getOrNull()
    } ?: if (labelPlateColor == palette.onSurface) palette.background
    else MaterialTheme.colorScheme.onSurface

    // Everything a finger can do to a tile, in one chain, so a row and a cell behave the same.
    val tileModifier = modifier
        .fillMaxWidth()
        .onGloballyPositioned { coordinates ->
            val position = coordinates.positionInWindow()
            val size = coordinates.size
            bounds = AndroidRect(
                position.x.toInt(),
                position.y.toInt(),
                (position.x + size.width).toInt(),
                (position.y + size.height).toInt(),
            )
        }
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .clip(tileShape)
        .then(
            if (selected) {
                Modifier.background(MaterialTheme.colorScheme.secondaryContainer)
            } else {
                Modifier
            },
        )
        .combinedClickable(
            interactionSource = interactionSource,
            indication = ripple(color = MaterialTheme.colorScheme.onSurface),
            onClickLabel = app.label,
            onLongClickLabel = app.label,
            onLongClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onLongClick()
            },
            onClick = { onClick(bounds) },
        )

    // A list flow: one app per row, its number, its icon, its name beside the icon, and a
    // hairline under it. This is a different home screen from a grid of cells, not a grid with
    // one column, because the name is read across rather than under.
    if (row) {
        Column(modifier = tileModifier.padding(vertical = 2.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (index >= 0) {
                    Text(
                        text = (index + 1).toString().padStart(2, '0'),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        modifier = Modifier.width(26.dp),
                    )
                }
                AppIcon(app = app, side = iconSizeDp.dp)
                Spacer(Modifier.width(12.dp))
                if (themeset.label.show) {
                    Text(
                        text = labelText,
                        style = labelStyle.copy(
                            shadow = if (labelSpec.shadow) {
                                Shadow(
                                    color = Color.Black.copy(alpha = 0.45f),
                                    offset = Offset(0f, 1f),
                                    blurRadius = 6f,
                                )
                            } else {
                                null
                            },
                        ),
                        color = labelColor,
                        maxLines = 1,
                        softWrap = false,
                        // A one-line name is cut at the cell edge rather than ended with an
                        // ellipsis: a row of dots at the end of every clipped name is noise on a
                        // panel, and the name is still there in full in the app's own page.
                        overflow = TextOverflow.Clip,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f),
            )
        }
        return
    }

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = tileModifier.padding(horizontal = 4.dp, vertical = 10.dp),
    ) {
        BoxWithConstraints {
            // A theme can ask for an icon wider than the cell a dense grid leaves it. An icon
            // clipped by its own cell stops being the mask's shape (a 58dp icon in a 53dp cell
            // draws as an oval), so the cell's width is the ceiling.
            AppIcon(app = app, side = minOf(iconSizeDp.dp, maxWidth), selected = selected)
            // A panel numbers its cells, so a reading can be called out by position.
            if (index >= 0) {
                Text(
                    text = (index + 1).toString().padStart(2, '0'),
                    style = MaterialTheme.typography.labelSmall.copy(fontSize = 6.sp),
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.55f),
                    maxLines = 1,
                    modifier = Modifier.align(Alignment.TopStart),
                )
            }
        }
        // A theme styles the name; it does not get to remove it. This used to be a theme field, and
        // every set that left it out drew a wall of icons nobody could name.
        Spacer(Modifier.height(themeset.grid.labelGapDp.dp))
        // A name is never broken mid-word. A theme that reserves one line gets exactly one line:
        // the label shrinks until the name fits the cell, and only if it is still too wide at the
        // floor does it cut with an ellipsis. A two-line theme shrinks the same way and may wrap
        // between words, which is what a two-line label is for. minLines reserves the same height
        // on every tile whether the name needs it or not, so the grid never goes uneven.
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val availableWidth = constraints.maxWidth
            // The plate's padding is inside the cell, so the name's own width is the cell less
            // that padding. The measurement used the whole cell, so a name that fitted the cell
            // and not the plate was called a fit, never shrank, and was then cut with an
            // ellipsis by the layout: "Wellbeing" and "Lightroom" both ended in dots at four
            // columns with the type still at full size. The width the layout will really get is
            // the width the fit is measured at.
            val platePadPx = if (labelPlateColor != null) {
                with(LocalDensity.current) { (PLATE_PAD_DP * 2).dp.roundToPx() }
            } else {
                0
            }
            val labelWidth = (availableWidth - platePadPx).coerceAtLeast(0)
            // A label wraps only at a space. A name that is one word gets one line and an
            // ellipsis, because there is no space in it to break at and breaking inside a word
            // is what makes a launcher look broken.
            val lines = if (labelLines <= 1 || !labelText.contains(' ')) 1 else 2
            // One line: one size for every app, cut with an ellipsis when it does not fit. Two
            // lines: the name is shrunk only if a word would otherwise be split in half, which is
            // a different fault from a grid of names at different sizes.
            // Every name is measured at the width it will really get, one line or two. A one
            // line name used to be drawn at the role's size and clipped at the cell edge, so
            // "Instagram" read "Instagra": a cut name is the last resort in either shape, and the
            // last resort is only reached after the type has been given every step down to the
            // floor.
            val fittedStyle = remember(labelText, labelStyle, labelWidth, lines) {
                fitLabelToWidth(measurer, labelText, labelStyle, labelWidth, lines)
            }
            Text(
                text = labelText,
                style = fittedStyle,
                color = labelColor,
                // The row height is reserved by the container, not by minLines: minLines with an
                // ellipsis truncates the second line to a few characters.
                maxLines = lines,
                // A single-line label never soft-wraps: wrapping is what turned "Instagram" into
                // "Instagra" and "m" on the Windows XP grid.
                softWrap = lines > 1,
                // A one-line name is cut at the cell edge, not ended with an ellipsis: a row of
                // dots under every clipped name is noise on a panel.
                overflow = if (lines == 1) TextOverflow.Clip else TextOverflow.Ellipsis,
                textAlign = if (labelSpec.align == "start") TextAlign.Start else TextAlign.Center,
                modifier = Modifier
                    // The plate hugs the name instead of spanning the cell, so it reads as a
                    // caption and not as a bar. It is still bounded by the cell, which is what
                    // gives the ellipsis something to cut against.
                    // The cell's width, not the measured width: the plate's padding is inside
                    // this modifier, so the name's own width is what is left after it. Narrowing
                    // this as well subtracted the padding twice and split "Google" into "Googl".
                    .widthIn(max = with(LocalDensity.current) { availableWidth.toDp() })
                    .then(
                        if (labelPlateColor != null) {
                            Modifier
                                // A ground, not a chip: the same fill, with its edge blurred out,
                                // so it sits under the name instead of framing it. The blur is
                                // spent on the padding, so every glyph stays on fill at full
                                // strength and the contrast the plate was chosen for is unchanged.
                                .drawBehind {
                                    val blur = PLATE_BLUR_DP.dp.toPx()
                                    val paint = android.graphics.Paint(
                                        android.graphics.Paint.ANTI_ALIAS_FLAG,
                                    ).apply {
                                        color = labelPlateColor.copy(alpha = PLATE_ALPHA).toArgb()
                                        maskFilter = android.graphics.BlurMaskFilter(
                                            blur,
                                            android.graphics.BlurMaskFilter.Blur.NORMAL,
                                        )
                                    }
                                    drawContext.canvas.nativeCanvas.drawRoundRect(
                                        0f,
                                        0f,
                                        size.width,
                                        size.height,
                                        PLATE_RADIUS_DP.dp.toPx(),
                                        PLATE_RADIUS_DP.dp.toPx(),
                                        paint,
                                    )
                                }
                                .padding(horizontal = PLATE_PAD_DP.dp, vertical = 3.dp)
                        } else {
                            Modifier
                        },
                    )
                    .heightIn(
                        min = with(LocalDensity.current) {
                            (fittedStyle.lineHeight * labelLines.coerceAtLeast(1)).toDp()
                        },
                    ),
            )
        }
    }
}

/**
 * One app's icon, composited and masked once.
 *
 * A cell and a row draw the same icon the same way: the bitmap comes from [IconComposition] with
 * the theme's own style, and the tile adds nothing to it, no second shape and no plate ring.
 */
/** The fallback icon: a dithered block in the theme's ink, with the app's first letter on it. */
@Composable
private fun MonogramIcon(label: String, side: Dp, selected: Boolean) {
    val ink = MaterialTheme.colorScheme.onSurface
    Box(
        modifier = Modifier
            .size(side)
            .clip(
                IconGeometry.shape(
                    side.value,
                    LocalThemeset.current.icon.cornerRadiusDp,
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        app.uncomplace.ui.panel.DitherField(
            level = 0.3f,
            modifier = Modifier.matchParentSize(),
            cell = 2.dp,
            cells = 4,
            color = ink.copy(alpha = 0.35f),
        )
        Text(
            text = label.trim().take(1).uppercase(),
            style = MaterialTheme.typography.titleLarge,
            color = ink,
        )
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(2.dp),
            )
        }
    }
}

@Composable
private fun AppIcon(app: InstalledApp, side: Dp, selected: Boolean = false) {
    // The picture he put on this app, if he put one there. Read through the store's version so a
    // change redraws the tile at once, and taken before the no-icon check: an app whose own icon
    // the system would not give still shows the picture he chose for it.
    val overridesVersion = IconOverrides.version
    val override = remember(overridesVersion, app.packageName) {
        IconOverrides.bitmapFor(app.packageName)
    }
    // An app the system gave no icon for is drawn as a dithered block with its initial, in the
    // theme's ink: the same ordered screen the rest of the design uses, and a mark a person can
    // still tell apart from the app next to it.
    if (!app.hasIcon && override == null) {
        MonogramIcon(label = app.label, side = side, selected = selected)
        return
    }
    val themeset = LocalThemeset.current
    val palette = LocalResolvedPalette.current
    val iconStyle = themeset.icon
    val glyphSide = side
    val plate = plateColorFor(iconStyle, palette)
    val sidePx = with(LocalDensity.current) { glyphSide.roundToPx() }
    val composed = remember(app.icon, app.glyph, override, iconStyle, palette, plate, sidePx) {
        IconComposition.render(
            // His picture is drawn through the same mask and scale as every other icon: it is the
            // same squircle on the same tile, not a rectangle pasted over one. It has no separate
            // foreground layer, so the composition treats it as a flat picture.
            source = override ?: app.icon,
            glyph = if (override != null) null else app.glyph,
            componentKey = app.componentName.flattenToString(),
            icon = iconStyle,
            palette = palette,
            plateColor = plate,
            sizePx = sidePx.coerceAtLeast(1),
        )
    }
    val glass = themeset.glass
    val liquidBackdrop = LocalLiquidBackdrop.current
    val glassTile = glass.draws()
    val tileShape = liquidShape(glassShapeRadius(iconStyle, side))
    // The tile is the glass and the icon sits inside it. Drawn at the icon's own size the pane is
    // behind the artwork and no edge of it is ever visible: the first frames of this theme showed
    // icons with no material at all, because there was nowhere for the material to be.
    val glyphSize = if (glassTile) side * GLASS_ICON_INSET else side
    Box(
        modifier = if (glassTile) {
            Modifier
                .size(side)
                .liquidGlass(glass = glass, shape = tileShape, backdrop = liquidBackdrop)
        } else {
            Modifier
        },
        contentAlignment = Alignment.Center,
    ) {
        Image(
            bitmap = composed,
            contentDescription = null,
            contentScale = ContentScale.FillBounds,
            modifier = Modifier
                .size(glyphSize)
                // The set's own corner: a set with no corner radius draws a square, and the
                // composed bitmap is already square, so nothing may round it again here.
                .clip(IconGeometry.shape(glyphSize.value, iconStyle.cornerRadiusDp)),
        )
        if (selected) {
            Icon(
                painter = painterResource(R.drawable.ic_check),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .size(20.dp)
                    .background(MaterialTheme.colorScheme.surface, CircleShape)
                    .padding(2.dp),
            )
        }
    }
}

/**
 * One app's artwork, masked, with none of the tile around it.
 *
 * This is what a dock holds: the glass sheet is the dock's, so the thing inside it is the app's own
 * icon at the radius the sheet gives it, and no plate of its own.
 */
@Composable
fun AppGlyph(app: InstalledApp, side: Dp, cornerRadius: Dp) {
    val iconStyle = LocalThemeset.current.icon
    val palette = LocalResolvedPalette.current
    val sidePx = with(LocalDensity.current) { side.roundToPx() }
    val overridesVersion = IconOverrides.version
    val override = remember(overridesVersion, app.packageName) {
        IconOverrides.bitmapFor(app.packageName)
    }
    val composed = remember(app.icon, app.glyph, override, iconStyle, palette, sidePx) {
        IconComposition.render(
            source = override ?: app.icon,
            glyph = if (override != null) null else app.glyph,
            componentKey = app.componentName.flattenToString(),
            icon = iconStyle,
            palette = palette,
            plateColor = null,
            sizePx = sidePx.coerceAtLeast(1),
        )
    }
    Image(
        bitmap = composed,
        contentDescription = null,
        contentScale = ContentScale.FillBounds,
        modifier = Modifier
            .size(side)
            .clip(RoundedCornerShape(cornerRadius)),
    )
}

/** How much of a glass tile the icon fills: the rest of the tile is the material around it. */
// Their icons fill the tile: the squircle is the icon's own edge, not a plate with a small glyph
// floating in the middle of it. 0.62 left a wide empty margin inside every tile.
private const val GLASS_ICON_INSET = 0.92f

/**
 * The radius a glass tile is cut to: the theme's own tile corner, and a rounded default when a
 * theme that predates the field asks for glass.
 */
private fun glassShapeRadius(iconStyle: IconStyle, side: Dp): Dp =
    if (iconStyle.cornerRadiusDp > 0f) iconStyle.cornerRadiusDp.dp else (side.value * 0.26f).dp

/**
 * What a theme paints behind its icons: its surface, its ink, or its accent. Nothing is painted
 * for `none`, and the artwork sits straight on the ground.
 */
internal fun plateColorFor(icon: IconStyle, palette: Palette): Color? = when (icon.plate) {
    IconStyle.PLATE_SURFACE -> palette.surface
    IconStyle.PLATE_INK -> palette.onSurface
    IconStyle.PLATE_ACCENT -> palette.primary
    else -> null
}

private const val PRESSED_SCALE = 0.94f

/** The label ground: the alpha it is drawn at, its corner radius, and how far its edge is blurred. */
private const val PLATE_ALPHA = 0.92f
private const val PLATE_RADIUS_DP = 10f
private const val PLATE_BLUR_DP = 4f

/** The size every app's name is set at on the grid. One size, whatever the name is. */
private const val GRID_LABEL_SP = 12f

/**
 * The smallest a label is allowed to shrink to before it is cut. A panel's names are small to
 * begin with, so the floor is low: a name that fits at six is better than a name cut at eight.
 */
/** The plate's side padding. The name is measured against the cell less twice this. */
private const val PLATE_PAD_DP = 8f

private const val MIN_LABEL_SP = 6f

/** How much the label shrinks per attempt while it is being fitted to its cell. */
private const val LABEL_STEP_SP = 0.5f

/**
 * The label's style at the largest size at or below the role's own size where the name fits the
 * cell it has.
 *
 * A single-line label is measured whole, because one line is all it will get. A two-line label is
 * measured at its longest word: the whole name always needs the second line, but a word that does
 * not fit a line is what breaks mid-word, and shrinking to fit the longest word is what prevents
 * that. The role's size is a maximum, never a minimum: the floor is [MIN_LABEL_SP], and past that
 * the ellipsis does the rest.
 */
private fun fitLabelToWidth(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    availableWidthPx: Int,
    lines: Int,
): TextStyle {
    if (availableWidthPx <= 0 || text.isBlank()) return style
    var size = style.fontSize.value
    while (size > MIN_LABEL_SP) {
        // The real layout, at the real width, is what decides: measuring the longest word alone
        // misses the letter spacing and the trailing space that push a name over the edge, and
        // those are exactly what broke "Instagram" in two.
        val laid = measurer.measure(
            text = AnnotatedString(text),
            style = style.copy(fontSize = size.sp),
            maxLines = lines,
            softWrap = lines > 1,
            constraints = Constraints(maxWidth = availableWidthPx),
        )
        // Either fault is a reason to try a size smaller: a word split across two lines, or a
        // name that does not fit the lines it has and would be cut short.
        if (!laid.breaksInsideAWord(text) && !laid.hasVisualOverflow) break
        size -= LABEL_STEP_SP
    }
    return style.copy(fontSize = size.coerceAtLeast(MIN_LABEL_SP).sp)
}

/**
 * True when the layout put part of a word on the next line. A break is inside a word when the
 * character before it and the character after it are both part of the name rather than spaces.
 */
private fun TextLayoutResult.breaksInsideAWord(text: String): Boolean {
    for (line in 0 until lineCount - 1) {
        val end = getLineEnd(line, visibleEnd = false)
        if (end <= 0 || end >= text.length) continue
        if (!text[end - 1].isWhitespace() && !text[end].isWhitespace()) return true
    }
    return false
}

/**
 * A mono theme's one colour, applied so the artwork survives it.
 *
 * A plain tint filter replaces every opaque pixel with one colour, and an adaptive icon's
 * background layer is opaque from edge to edge: the icon became a blank square of the theme's
 * colour on a real phone. This matrix maps each pixel's luminance into the theme colour instead,
 * so a dark background stays dark and a bright glyph stays bright. The theme still speaks in one
 * colour; the icon still says which app it is.
 */
internal fun monoTint(color: Color): ColorMatrix {
    // Rec. 709 luma weights: what the eye reads as brightness.
    val lr = 0.2126f
    val lg = 0.7152f
    val lb = 0.0722f
    return ColorMatrix(
        floatArrayOf(
            lr * color.red, lg * color.red, lb * color.red, 0f, 0f,
            lr * color.green, lg * color.green, lb * color.green, 0f, 0f,
            lr * color.blue, lg * color.blue, lb * color.blue, 0f, 0f,
            0f, 0f, 0f, 1f, 0f,
        ),
    )
}


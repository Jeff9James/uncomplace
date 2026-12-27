package app.uncomplace.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.uncomplace.data.Control
import app.uncomplace.data.ControlRule
import app.uncomplace.data.Modal
import app.uncomplace.ui.theme.LocalThemeset
import kotlinx.coroutines.delay

/**
 * The app's controls, drawn from the theme's control language.
 *
 * A theme is a material, a type and a control language for the whole app, not a home screen with a
 * palette. Every component here asks its theme what it is made of through [ControlSurface] and what
 * its label is set in through [controlTextStyle], so the same settings page is a stack of glass
 * pods, a terminal session or a printed sheet depending on the theme - and a new control that
 * nobody gave a rule still draws, from the theme's own default.
 *
 * Nothing here is a Material control with a colour swapped. That is the whole point: a Material
 * top bar in three palettes is one top bar, and the theme would stop where the launcher does.
 */

/** A top bar in the theme's own language: a glass slab, a terminal header, a printed band. */
@Composable
fun ControlTopBar(
    title: String,
    backLabel: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (LocalPlainMaterial.current) {
        androidx.compose.material3.TopAppBar(
            modifier = modifier,
            title = { Text(title) },
            navigationIcon = {
                androidx.compose.material3.IconButton(onClick = onBack) {
                    androidx.compose.material3.Icon(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.ic_arrow_back),
                        contentDescription = backLabel,
                    )
                }
            },
            actions = actions,
        )
        return
    }
    val rule = controlRule(Control.TOP_BAR)
    val ink = MaterialTheme.colorScheme.onSurface
    val terminal = rule.surface == ControlRule.SURFACE_TERMINAL
    ControlSurface(
        control = Control.TOP_BAR,
        modifier = modifier
            .fillMaxWidth()
            .then(if (rule.heightDp > 0f) Modifier.heightIn(min = rule.heightDp.dp) else Modifier),
        contentPadding = rule.insetDp.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            BackChevron(terminal = terminal, ink = ink, label = backLabel, onBack = onBack)
            Spacer(Modifier.width(rule.insetDp.dp * 0.75f))
            Text(
                text = if (terminal) title.uppercase() else title,
                style = controlTextStyle(Control.TOP_BAR),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            actions()
        }
    }
}

/**
 * The back control. Drawn rather than set in type: a theme's face may not have the character, and
 * a box in the corner of a top bar is worse than no chevron at all.
 */
@Composable
private fun BackChevron(
    terminal: Boolean,
    ink: Color,
    label: String,
    onBack: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(if (terminal) androidx.compose.foundation.shape.RoundedCornerShape(0.dp) else androidx.compose.foundation.shape.CircleShape)
            .semantics { contentDescription = label }
            .clickable(onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(18.dp)) {
            val stroke = if (terminal) 1.5.dp.toPx() else 2.dp.toPx()
            val left = size.width * 0.34f
            val right = size.width * 0.66f
            drawLine(ink, Offset(right, size.height * 0.16f), Offset(left, size.height * 0.5f),
                strokeWidth = stroke, cap = StrokeCap.Round)
            drawLine(ink, Offset(left, size.height * 0.5f), Offset(right, size.height * 0.84f),
                strokeWidth = stroke, cap = StrokeCap.Round)
        }
    }
}

/**
 * What a theme does to the page behind a modal.
 *
 * One grey scrim shared by three themes would make every dialog the same dialog. Glass takes the
 * light away, a terminal goes darker, a poster takes a second impression - the rule is in the
 * theme, and this is the only place it is read.
 */
@Composable
fun ControlScrim(modifier: Modifier = Modifier) {
    val modal = LocalThemeset.current.controls.modal
    val ink = MaterialTheme.colorScheme.onSurface
    // A scrim takes the page back; it never brings it forward. The theme's surface is the wrong
    // base for that, because on a light theme the surface is lighter than the page: washing a
    // cream page with cream makes the page brighter than it was, which is the opposite of a modal.
    // So the wash is the ground on a dark theme and the ink on a light one, and either way the
    // page behind a dialog measures darker than the page did.
    val ground = MaterialTheme.colorScheme.background
    val wash = if (ground.luminance() < 0.45f) {
        ground.copy(alpha = modal.amount)
    } else {
        ink.copy(alpha = modal.amount * 0.35f)
    }
    when (modal.scrim) {
        Modal.SCRIM_HATCH -> Box(
            modifier = modifier
                .background(ground.copy(alpha = modal.amount))
                .drawBehind {
                    val step = 5.dp.toPx()
                    val dot = 1.5.dp.toPx()
                    val colour = ink.copy(alpha = 0.41f)
                    var y = step / 2f
                    var row = 0
                    while (y < size.height) {
                        var x = if (row % 2 == 0) step / 2f else step
                        while (x < size.width) {
                            drawRect(colour, topLeft = Offset(x, y), size = androidx.compose.ui.geometry.Size(dot, dot))
                            x += step
                        }
                        y += step
                        row += 1
                    }
                },
        )
        Modal.SCRIM_FROST -> Box(
            modifier = modifier
                .background(wash)
                .drawBehind {
                    // Frost is the glass theme's answer: the page is still there, one sheet of
                    // light away, rather than gone.
                    drawRect(Color.White.copy(alpha = 0.12f))
                },
        )
        Modal.SCRIM_SCANLINE -> Box(
            modifier = modifier
                .background(wash)
                .drawBehind {
                    val step = 4.dp.toPx()
                    val stroke = 1.dp.toPx()
                    val colour = ink.copy(alpha = 0.12f)
                    var y = 0f
                    while (y < size.height) {
                        drawRect(colour, topLeft = Offset(0f, y), size = Size(size.width, stroke))
                        y += step
                    }
                },
        )
        Modal.SCRIM_VIGNETTE -> Box(
            modifier = modifier
                .background(Color.Black.copy(alpha = modal.amount * 0.45f))
                .drawBehind {
                    drawRect(
                        Brush.radialGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = modal.amount),
                            ),
                            center = center,
                            radius = size.maxDimension * 0.75f,
                        ),
                    )
                },
        )
        Modal.SCRIM_VEIL -> Box(
            // A light page does not go dark behind a modal: it goes soft, which is a light wash
            // rather than a black one.
            modifier = modifier.background(Color.White.copy(alpha = modal.amount * 0.55f)),
        )
        Modal.SCRIM_GRID -> Box(
            modifier = modifier
                .background(wash)
                .drawBehind {
                    val step = 16.dp.toPx()
                    val stroke = 1.dp.toPx()
                    val colour = ink.copy(alpha = 0.10f)
                    var x = 0f
                    while (x < size.width) {
                        drawRect(colour, topLeft = Offset(x, 0f), size = Size(stroke, size.height))
                        x += step
                    }
                    var y = 0f
                    while (y < size.height) {
                        drawRect(colour, topLeft = Offset(0f, y), size = Size(size.width, stroke))
                        y += step
                    }
                },
        )
        Modal.SCRIM_STRIPE -> Box(
            modifier = modifier
                .background(wash)
                .drawBehind {
                    val step = 12.dp.toPx()
                    val wide = 6.dp.toPx()
                    val colour = ink.copy(alpha = 0.07f)
                    var x = 0f
                    while (x < size.width) {
                        drawRect(colour, topLeft = Offset(x, 0f), size = Size(wide, size.height))
                        x += step
                    }
                },
        )
        Modal.SCRIM_BLINDS -> Box(
            // Noir's modal is light through a blind: hard horizontal bands, so the page behind is
            // a room seen through slats rather than a page turned down.
            modifier = modifier
                .background(ground.copy(alpha = modal.amount))
                .drawBehind {
                    val step = 9.dp.toPx()
                    val slat = 5.dp.toPx()
                    val colour = Color.Black.copy(alpha = (modal.amount * 0.9f).coerceAtMost(1f))
                    var y = 0f
                    while (y < size.height) {
                        drawRect(colour, topLeft = Offset(0f, y), size = Size(size.width, slat))
                        y += step
                    }
                },
        )
        Modal.SCRIM_HALFTONE -> Box(
            // Dot's modal is print: the page becomes a halftone screen whose dots grow toward the
            // edges, so the dialog sits in the one clean patch on the sheet.
            modifier = modifier
                .background(wash)
                .drawBehind {
                    val step = 7.dp.toPx()
                    val colour = ink.copy(alpha = 0.30f)
                    val reach = size.maxDimension * 0.75f
                    var y = step / 2f
                    var row = 0
                    while (y < size.height) {
                        var x = if (row % 2 == 0) step / 2f else step
                        while (x < size.width) {
                            val dx = x - size.width / 2f
                            val dy = y - size.height / 2f
                            val far = (kotlin.math.sqrt(dx * dx + dy * dy) / reach).coerceIn(0f, 1f)
                            drawCircle(
                                colour,
                                radius = step * (0.10f + 0.40f * far),
                                center = Offset(x, y),
                            )
                            x += step
                        }
                        y += step
                        row += 1
                    }
                },
        )
        Modal.SCRIM_DARKER -> Box(
            modifier = modifier.background(
                Color.Black.copy(alpha = (modal.amount * 1.35f).coerceAtMost(1f)),
            ),
        )
        else -> Box(modifier.background(Color.Black.copy(alpha = modal.amount)))
    }
}

/**
 * A sheet: the theme's own panel, rising from the bottom of the screen on the theme's scrim.
 *
 * Material's bottom sheet is the same sheet in every app, with a drag handle it owns. This one is
 * a glass slab, a terminal panel or a printed card, and what happens to the page behind it is the
 * theme's modal rule, the same one a dialog uses.
 */
@Composable
fun ControlSheet(
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            ControlScrim(Modifier.fillMaxSize().clickable(onClick = onDismiss))
            Box(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .navigationBarsPadding(),
            ) {
                ControlSurface(
                    control = Control.SHEET,
                    // The same explicit ground the dialog carries. Without it the sheet's material
                    // had nothing of its own under it: the measured pair came back identical inside
                    // the sheet at 92 in every column, with the rim visible only above the top edge.
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.background),
                ) {
                    Column(content = content)
                }
            }
        }
    }
}

/**
 * How far a dialog stands off the page's edge.
 *
 * Narrower than the page's own 16dp text margin on purpose: a dialog that stands off further than
 * the page's text starts leaves a gutter of cut-off words beside its title, and a cut word reads as
 * a stray prefix on the dialog rather than as the page behind it.
 */
private val DIALOG_SIDE_DP = 12

/** True inside a dialog's confirm slot, so the same button draws as the primary one there. */
val LocalPrimaryButton = androidx.compose.runtime.compositionLocalOf { false }

/**
 * A dialog's button, in the theme's own language.
 *
 * It takes the same shape as a Material `TextButton`, so a call site changes by its name and
 * nothing else, and it reads [LocalPrimaryButton] to know whether it is the one the dialog is
 * asking for.
 */
@Composable
fun ControlDialogButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    content: @Composable () -> Unit,
) {
    val primary = LocalPrimaryButton.current
    val control = if (primary) Control.PRIMARY_BUTTON else Control.SECONDARY_BUTTON
    val rule = controlRule(control)
    // Read outside the draw lambda: a draw scope is not a composition, so the theme cannot be
    // asked for a colour in there.
    val accentFill = MaterialTheme.colorScheme.primary
    ControlSurface(
        control = control,
        modifier = modifier
            .then(if (rule.heightDp > 0f) Modifier.heightIn(min = rule.heightDp.dp) else Modifier)
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier),
        contentPadding = rule.insetDp.dp,
    ) {
        Box(
            modifier = Modifier.then(
                if (primary && rule.tint == ControlRule.TINT_ACCENT && enabled) {
                    Modifier.drawBehind { drawRect(accentFill) }
                } else {
                    Modifier
                },
            ),
            contentAlignment = Alignment.Center,
        ) {
            ProvideTextStyle(
                controlTextStyle(control).copy(
                    color = if (primary && rule.tint == ControlRule.TINT_ACCENT) {
                        MaterialTheme.colorScheme.onPrimary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    },
                ),
            ) { content() }
        }
    }
}

/**
 * A dialog frame that takes the app's own buttons.
 *
 * Same shape as a Material `AlertDialog`, so a page keeps its own content and its own actions and
 * only the frame, the scrim and the buttons change.
 */
@Composable
fun ControlDialogFrame(
    title: String? = null,
    onDismiss: () -> Unit,
    confirmSlot: @Composable () -> Unit,
    dismissSlot: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            ControlScrim(Modifier.fillMaxSize().clickable(onClick = onDismiss))
            ControlSurface(
                control = Control.DIALOG,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = DIALOG_SIDE_DP.dp)
                    .fillMaxWidth()
                    // A dialog needs a ground of its own. Without one its text was drawn straight
                    // over the page's text, so a sheet asking about a capability printed over the
                    // button that opened it and the two sets of lines crossed. The theme's own
                    // background, at full opacity, over the scrim: the page steps back and the
                    // dialog stands on something.
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Column {
                    if (title != null) {
                        Text(
                            text = title,
                            style = controlTextStyle(Control.DIALOG),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    content()
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        if (dismissSlot != null) {
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalPrimaryButton provides false,
                            ) { dismissSlot() }
                            Spacer(Modifier.width(10.dp))
                        }
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalPrimaryButton provides true,
                        ) { confirmSlot() }
                    }
                }
            }
        }
    }
}

/** One button in a dialog: its label and what it does. */
data class DialogAction(val label: String, val onClick: () -> Unit)

/**
 * A dialog in the theme's language, on the theme's scrim.
 *
 * Material's dialog is the same dialog in every app; this one is a glass sheet, a boxed terminal
 * panel or a printed card, and the page behind it steps back the way that theme steps back. The
 * frame takes the app's own content, because a dialog here can hold a text field, a preview or a
 * schema and still belong to the theme.
 */
@Composable
fun ControlDialogFrame(
    title: String? = null,
    onDismiss: () -> Unit,
    confirm: DialogAction,
    dismiss: DialogAction? = null,
    content: @Composable ColumnScope.() -> Unit = {},
) {
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxSize()) {
            ControlScrim(Modifier.fillMaxSize().clickable(onClick = onDismiss))
            ControlSurface(
                control = Control.DIALOG,
                modifier = Modifier
                    .align(Alignment.Center)
                    .padding(horizontal = DIALOG_SIDE_DP.dp)
                    .fillMaxWidth()
                    // A dialog needs a ground of its own. Without one its text was drawn straight
                    // over the page's text, so a sheet asking about a capability printed over the
                    // button that opened it and the two sets of lines crossed. The theme's own
                    // background, at full opacity, over the scrim: the page steps back and the
                    // dialog stands on something.
                    .background(MaterialTheme.colorScheme.background),
            ) {
                Column {
                    if (title != null) {
                        Text(
                            text = title,
                            style = controlTextStyle(Control.DIALOG),
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Spacer(Modifier.height(10.dp))
                    }
                    content()
                    Spacer(Modifier.height(20.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                    ) {
                        if (dismiss != null) {
                            ControlButton(
                                label = dismiss.label,
                                primary = false,
                                onClick = dismiss.onClick,
                                fullWidth = false,
                            )
                            Spacer(Modifier.width(10.dp))
                        }
                        ControlButton(
                            label = confirm.label,
                            primary = true,
                            onClick = confirm.onClick,
                            fullWidth = false,
                        )
                    }
                }
            }
        }
    }
}

/** A dialog that is one sentence and one button, the shape most of them have. */
@Composable
fun ControlDialog(
    title: String? = null,
    body: String,
    confirm: String,
    cancel: String? = null,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    ControlDialogFrame(
        title = title,
        onDismiss = onDismiss,
        confirm = DialogAction(confirm, onConfirm),
        dismiss = cancel?.let { DialogAction(it, onDismiss) },
    ) {
        Text(
            text = body,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.85f),
        )
    }
}

/**
 * An error mark: a dithered bar under the field that is wrong.
 *
 * The app has one ground and one ink, and an error must not introduce a colour the palette never
 * had, so the mark carries the signal and the words stay in the ink. A bar under the field is
 * enough to find it; a field that also needs corner brackets gets them from its own surface.
 */
@Composable
fun ControlErrorMark(modifier: Modifier = Modifier, visible: Boolean = true) {
    if (!visible) return
    val ink = MaterialTheme.colorScheme.onSurface
    // Two rows of cells at a level that inks two of the four in a 2x2 screen, so the bar reads as
    // a diagonal dither. A higher level inks every cell and the mark becomes a thicker rule.
    app.uncomplace.ui.panel.DitherField(
        level = 0.2f,
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp)
            .height(6.dp),
        cell = 3.dp,
        cells = 2,
        color = ink,
    )
}

/** A button whose ground, edge and corner come from the theme's primary or secondary rule. */
@Composable
fun ControlButton(
    label: String,
    primary: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    // A button alone in its row spans the row; two buttons in one row each take the width their
    // label needs, because a full-width first button leaves the second one no room to be drawn.
    fullWidth: Boolean = true,
) {
    val control = if (primary) Control.PRIMARY_BUTTON else Control.SECONDARY_BUTTON
    val rule = controlRule(control)
    val tint = if (primary) rule.tintColor() else Color.Transparent
    // The label sits on whatever was just painted behind it. A primary button filled with the
    // accent takes the accent's own on-colour; one filled with the theme's ink takes the theme's
    // ground. Left as the ink it was the ink drawn on the ink: the Hacker terminal theme's
    // primary button came out as a solid green block with no word in it.
    val ink = when {
        !primary -> MaterialTheme.colorScheme.onSurface
        rule.tint == ControlRule.TINT_ACCENT -> MaterialTheme.colorScheme.onPrimary
        rule.tint == ControlRule.TINT_INK -> MaterialTheme.colorScheme.background
        else -> MaterialTheme.colorScheme.onSurface
    }
    ControlSurface(
        control = control,
        modifier = modifier
            .then(if (rule.heightDp > 0f) Modifier.heightIn(min = rule.heightDp.dp) else Modifier)
            .clickable(onClick = onClick),
        contentPadding = rule.insetDp.dp,
    ) {
        Box(
            modifier = Modifier
                .then(if (fullWidth) Modifier.fillMaxWidth() else Modifier)
                .then(if (tint != Color.Transparent) Modifier.drawBehind { drawRect(tint) } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = controlTextStyle(control),
                color = ink,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** A switch: the theme's track with a solid knob sitting in it, not a dot on the right. */
@Composable
fun ControlSwitch(
    checked: Boolean,
    onCheckedChange: ((Boolean) -> Unit)?,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    if (LocalPlainMaterial.current) {
        androidx.compose.material3.Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            modifier = modifier,
        )
        return
    }
    val rule = controlRule(Control.TOGGLE)
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val track = if (rule.heightDp > 0f) rule.heightDp.dp else 32.dp
    val width = track * 1.9f
    val terminal = rule.surface == ControlRule.SURFACE_TERMINAL
    // Read here, not inside the canvas: a draw scope cannot compose.
    val onAccent = MaterialTheme.colorScheme.onPrimary
    ControlSurface(
        control = Control.TOGGLE,
        modifier = modifier
            .size(width, track)
            .then(
                if (enabled && onCheckedChange != null) {
                    Modifier.clickable { onCheckedChange(!checked) }
                } else {
                    Modifier
                },
            ),
        contentPadding = 0.dp,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val pad = rule.insetDp.dp.toPx()
            if (terminal) {
                // A terminal has no round things: the state is a pair of brackets and a cell.
                val cell = size.height - 2 * pad
                val x = if (checked) size.width - pad - cell else pad
                val stroke = 1.5.dp.toPx()
                drawRect(ink, topLeft = Offset(pad, pad),
                    size = androidx.compose.ui.geometry.Size(cell, cell),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                drawRect(ink, topLeft = Offset(size.width - pad - cell, pad),
                    size = androidx.compose.ui.geometry.Size(cell, cell),
                    style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                if (checked) {
                    drawRect(ink, topLeft = Offset(x, pad), size = androidx.compose.ui.geometry.Size(cell, cell))
                }
            } else {
                // A track and a knob, which is what a switch is. It used to draw the knob alone
                // inside the control's outline, so on a page whose surface is the same colour as
                // the knob the whole switch read as an empty pill: three of them on one page and
                // the page looked broken.
                val corner = androidx.compose.ui.geometry.CornerRadius(size.height / 2f)
                val trackColour = when {
                    !enabled -> ink.copy(alpha = 0.12f)
                    checked -> accent
                    else -> ink.copy(alpha = 0.28f)
                }
                drawRoundRect(color = trackColour, cornerRadius = corner)
                // The knob is nearly the track's height. It was sized from the rule's inset,
                // which is meant for padding text off an edge, so the knob came out as a dot and
                // the switch read as a coloured lozenge with a speck on it.
                val knobPad = size.height * 0.16f
                val d = (size.height - 2f * knobPad).coerceAtLeast(1f)
                val cx = if (checked) size.width - knobPad - d / 2f else knobPad + d / 2f
                val knobColour = when {
                    !enabled -> ink.copy(alpha = 0.5f)
                    checked -> onAccent
                    else -> ink
                }
                drawCircle(knobColour, radius = d / 2f, center = Offset(cx, size.height / 2f))
            }
        }
    }
}

/**
 * A slider: the theme's rail, the theme's knob, and its own range.
 *
 * The range is drawn, not implied. A slider with eight stops looks like a slider with eight stops,
 * because a control that cannot show its own range comes back as a fault: the user cannot tell
 * whether the next drag lands on 20% or on 23%.
 */
@Composable
fun ControlSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    enabled: Boolean = true,
) {
    // The slider is the app's own in every mode, plain or themed: its rail, its tick marks and its
    // bar knob are the look settings is judged against. Material 3's slider draws a thin rail with
    // no ticks, which is not what the page is supposed to be.
    val rail = controlRule(Control.SLIDER_RAIL)
    val knobRule = controlRule(Control.SLIDER_KNOB)
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val ground = MaterialTheme.colorScheme.surface
    val terminal = rail.surface == ControlRule.SURFACE_TERMINAL
    val height = maxOf(knobRule.heightDp, rail.heightDp, 24f).dp
    val start = valueRange.start
    val span = (valueRange.endInclusive - start).takeIf { it > 0f } ?: 1f
    var width by remember { mutableStateOf(1) }

    fun valueAt(fraction: Float): Float {
        val raw = start + fraction.coerceIn(0f, 1f) * span
        if (steps <= 0) return raw
        val step = span / (steps + 1)
        val snapped = start + Math.round((raw - start) / step) * step
        return snapped.coerceIn(valueRange.start, valueRange.endInclusive)
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .onSizeChanged { width = maxOf(1, it.width) }
            .then(
                if (enabled) {
                    Modifier
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                onValueChange(valueAt(offset.x / width))
                            }
                        }
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, _ ->
                                onValueChange(valueAt(change.position.x / width))
                            }
                        }
                } else {
                    Modifier
                },
            ),
    ) {
        val mid = size.height / 2f
        val fraction = ((value - start) / span).coerceIn(0f, 1f)
        val quiet = if (enabled) 1f else 0.4f
        if (terminal) {
            // a row of cells, the way a terminal draws a level
            val cells = 20
            val cellW = size.width / cells
            val filled = (fraction * cells).toInt()
            val h = rail.heightDp.dp.toPx()
            for (i in 0 until cells) {
                drawRect(
                    color = if (i < filled) ink.copy(alpha = quiet) else ink.copy(alpha = 0.35f * quiet),
                    topLeft = Offset(i * cellW + cellW * 0.15f, mid - h / 2f),
                    size = androidx.compose.ui.geometry.Size(cellW * 0.7f, h),
                )
            }
            return@Canvas
        }
        val railH = rail.heightDp.dp.toPx()
        val radius = if (rail.shape == ControlRule.SHAPE_CAPSULE) railH / 2f else 0f
        drawRoundRect(
            color = ground.copy(alpha = quiet),
            topLeft = Offset(0f, mid - railH / 2f),
            size = androidx.compose.ui.geometry.Size(size.width, railH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
        )
        drawRoundRect(
            color = accent.copy(alpha = 0.9f * quiet),
            topLeft = Offset(0f, mid - railH / 2f),
            size = androidx.compose.ui.geometry.Size(size.width * fraction, railH),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius),
        )
        // every stop the range has, so the granularity is visible before the drag
        if (steps in 1..24) {
            val tick = 2.dp.toPx()
            for (i in 0..steps + 1) {
                val x = size.width * i / (steps + 1f)
                drawRect(
                    color = ink.copy(alpha = 0.45f * quiet),
                    topLeft = Offset(x - tick / 2f, mid + railH),
                    size = androidx.compose.ui.geometry.Size(tick, 3.dp.toPx()),
                )
            }
        }
        val kd = knobRule.heightDp.dp.toPx()
        val kx = (size.width * fraction).coerceIn(kd / 2f, size.width - kd / 2f)
        drawCircle(ground.copy(alpha = quiet), radius = kd / 2f, center = Offset(kx, mid))
        drawCircle(ink.copy(alpha = 0.6f * quiet), radius = kd / 2f, center = Offset(kx, mid),
            style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.5.dp.toPx()))
    }
}

/**
 * Whether the shared controls draw the theme's own surfaces or plain Material 3.
 *
 * Settings is a list of settings, not a piece of the launcher: he asked for Material 3 there and
 * for the themesets to keep the home screen. Every control below asks this first, so a page turns
 * the theme off for itself with one provider and nothing in the page has to change.
 */
val LocalPlainMaterial = androidx.compose.runtime.compositionLocalOf { false }

/** A segmented chip in the theme's language: a capsule, a terminal cell or a printed block. */
@Composable
fun ControlChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalPlainMaterial.current) {
        androidx.compose.material3.FilterChip(
            selected = selected,
            onClick = onClick,
            label = { Text(label, maxLines = 1) },
            modifier = modifier,
        )
        return
    }
    val rule = controlRule(Control.SEGMENTED_CHIPS)
    val accent = MaterialTheme.colorScheme.primary
    val onAccent = MaterialTheme.colorScheme.onPrimary
    val ink = MaterialTheme.colorScheme.onSurface
    val terminal = rule.surface == ControlRule.SURFACE_TERMINAL
    ControlSurface(
        control = Control.SEGMENTED_CHIPS,
        modifier = modifier
            .then(if (rule.heightDp > 0f) Modifier.heightIn(min = rule.heightDp.dp) else Modifier)
            .clickable(onClick = onClick),
        contentPadding = rule.insetDp.dp,
        // The chosen chip is the chip itself, filled, not a bar behind its word.
        fill = when {
            !selected -> null
            terminal -> ink
            else -> accent
        },
    ) {
        Box(
            // The chip is as wide as its own label. It was fillMaxWidth, which inside a wrapping
            // row means every chip takes the whole row: four layouts became four stacked bars and
            // the page read as a form. A chip that fills the width is a button, not a chip.
            modifier = Modifier.wrapContentWidth(),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (terminal) label.uppercase() else label,
                style = controlTextStyle(Control.SEGMENTED_CHIPS),
                color = when {
                    !selected -> ink
                    terminal -> MaterialTheme.colorScheme.background
                    else -> onAccent
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/**
 * A transient message in the theme's language.
 *
 * The app used the platform Toast for these, which is a window the theme cannot reach: a theme
 * that covers 18 of 19 controls is the same failure as one that covers the home screen.
 */
@Composable
fun ControlSnackbar(
    message: String?,
    modifier: Modifier = Modifier,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    onDismiss: () -> Unit,
    durationMillis: Long = 4000L,
) {
    if (message == null) return
    LaunchedEffect(message) {
        delay(durationMillis)
        onDismiss()
    }
    Box(modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        ControlSurface(control = Control.TOAST, modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = message,
                    style = controlTextStyle(Control.TOAST),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (actionLabel != null && onAction != null) {
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = actionLabel.uppercase(),
                        style = controlTextStyle(Control.TOAST),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.clickable {
                            onAction()
                            onDismiss()
                        },
                    )
                }
            }
        }
    }
}

/**
 * A settings row: the theme's ground, the theme's edge, and the app's own content.
 *
 * This is the shape most of the app is made of. A Material `ListItem` inside a themed page is the
 * gap a person sees first - a themed switch sitting in a row that belongs to another design - so
 * the row is a control in the contract too, with a rule in every theme.
 */
@Composable
fun ControlRow(
    modifier: Modifier = Modifier,
    supporting: (@Composable () -> Unit)? = null,
    overline: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    headline: @Composable () -> Unit,
) {
    if (LocalPlainMaterial.current) {
        androidx.compose.foundation.layout.Column(modifier = modifier.fillMaxWidth()) {
            androidx.compose.material3.ListItem(
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
                overlineContent = overline,
                headlineContent = headline,
                supportingContent = supporting,
                leadingContent = leading,
                trailingContent = trailing,
            )
            // Every row closes on a hairline: a panel's rows are separated by rules, not by gaps
            // and never by cards.
            androidx.compose.material3.HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f),
            )
        }
        return
    }
    val control = if (supporting == null) Control.SETTINGS_HUB_ROW else Control.SETTINGS_ROW
    val rule = controlRule(control)
    ControlSurface(
        control = control,
        modifier = modifier
            .fillMaxWidth()
            .then(if (rule.heightDp > 0f) Modifier.heightIn(min = rule.heightDp.dp) else Modifier)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        contentPadding = rule.insetDp.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(12.dp))
            }
            Column(modifier = Modifier.weight(1f)) {
                if (overline != null) {
                    ProvideTextStyle(
                        MaterialTheme.typography.labelSmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f),
                        ),
                    ) { overline() }
                }
                ProvideTextStyle(controlTextStyle(control)) { headline() }
                if (supporting != null) {
                    Spacer(Modifier.height(2.dp))
                    ProvideTextStyle(
                        MaterialTheme.typography.bodySmall.copy(
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
                        ),
                    ) { supporting() }
                }
            }
            if (trailing != null) {
                Spacer(Modifier.width(12.dp))
                trailing()
            }
        }
    }
}

/**
 * An action inside a row: Allow, on a permission that is not granted yet.
 *
 * A row that can be tapped has to look like it can be tapped, and the action is a control of its
 * own in the contract, because how a button looks inside a row is a theme decision: a glass
 * capsule, a bracketed terminal cell, a printed block.
 */
@Composable
fun ControlRowAction(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalPlainMaterial.current) {
        androidx.compose.material3.Button(shape = MaterialTheme.shapes.small, onClick = onClick, modifier = modifier) {
            Text(label, maxLines = 1)
        }
        return
    }
    val rule = controlRule(Control.ROW_ACTION)
    val ink = MaterialTheme.colorScheme.onSurface
    val accent = MaterialTheme.colorScheme.primary
    val tinted = rule.tint == ControlRule.TINT_ACCENT
    ControlSurface(
        control = Control.ROW_ACTION,
        modifier = modifier
            .then(if (rule.heightDp > 0f) Modifier.heightIn(min = rule.heightDp.dp) else Modifier)
            .clickable(onClick = onClick),
        contentPadding = rule.insetDp.dp,
        // The accent is the button's own ground, not a bar behind its word.
        fill = if (tinted) accent else null,
    ) {
        Box(
            modifier = Modifier,
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = label,
                style = controlTextStyle(Control.ROW_ACTION),
                color = if (tinted) MaterialTheme.colorScheme.onPrimary else ink,
                maxLines = 1,
            )
        }
    }
}

/** A tick, drawn: a theme's face may not have the character, and a box is not a tick. */
@Composable
private fun CheckGlyph(colour: Color, size: Dp) {
    Canvas(Modifier.size(size)) {
        val stroke = 1.8.dp.toPx()
        drawLine(
            colour,
            Offset(this.size.width * 0.18f, this.size.height * 0.55f),
            Offset(this.size.width * 0.42f, this.size.height * 0.78f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
        drawLine(
            colour,
            Offset(this.size.width * 0.42f, this.size.height * 0.78f),
            Offset(this.size.width * 0.84f, this.size.height * 0.24f),
            strokeWidth = stroke,
            cap = StrokeCap.Round,
        )
    }
}

/**
 * A permission row: what it is, what its state is, and the action that asks for it.
 *
 * While it is not granted the row carries its action - an Allow, drawn with the row-action rule,
 * because a row that can be tapped has to look like it can be tapped. Once it is granted the
 * action goes and the state carries the accent and a tick: a state is not an action, and leaving
 * a button on a granted permission invites a second tap that does nothing.
 *
 * The state is set in its own type role, smaller than the row's title, and on the title's
 * baseline. Set at the title's size it reads as a second title, which is the fault it had.
 */
@Composable
fun ControlPermissionRow(
    title: String,
    note: String,
    granted: Boolean,
    grantedLabel: String,
    notGrantedLabel: String,
    actionLabel: String,
    onGrant: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (LocalPlainMaterial.current) {
        androidx.compose.material3.ListItem(
            modifier = modifier.fillMaxWidth(),
            headlineContent = { Text(title) },
            supportingContent = {
                Column {
                    Text(note, style = MaterialTheme.typography.bodySmall)
                    Text(
                        text = if (granted) grantedLabel else notGrantedLabel,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (granted) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                }
            },
            trailingContent = if (granted) {
                null
            } else {
                {
                    androidx.compose.material3.Button(shape = MaterialTheme.shapes.small, onClick = onGrant) { Text(actionLabel) }
                }
            },
        )
        return
    }
    val rule = controlRule(Control.PERMISSION_ROW)
    val accent = MaterialTheme.colorScheme.primary
    val ink = MaterialTheme.colorScheme.onSurface
    val terminal = rule.surface == ControlRule.SURFACE_TERMINAL
    val stateStyle = controlTextStyleFor("state")
    ControlSurface(
        control = Control.PERMISSION_ROW,
        modifier = modifier
            .fillMaxWidth()
            .then(if (rule.heightDp > 0f) Modifier.heightIn(min = rule.heightDp.dp) else Modifier)
            .clickable(onClick = onGrant),
        contentPadding = rule.insetDp.dp,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(modifier = Modifier.fillMaxWidth()) {
                ProvideTextStyle(controlTextStyle(Control.PERMISSION_ROW)) {
                    Text(
                        text = title,
                        modifier = Modifier
                            .weight(1f)
                            .alignByBaseline(),
                    )
                }
                if (granted) {
                    Spacer(Modifier.width(8.dp))
                    CheckGlyph(colour = accent, size = 14.dp)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = grantedLabel,
                        style = stateStyle,
                        color = accent,
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline(),
                    )
                } else {
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (terminal) "[ ${notGrantedLabel.uppercase()} ]" else notGrantedLabel,
                        style = stateStyle,
                        color = ink.copy(alpha = 0.65f),
                        maxLines = 1,
                        modifier = Modifier.alignByBaseline(),
                    )
                    Spacer(Modifier.width(8.dp))
                    ControlRowAction(
                        label = actionLabel,
                        onClick = onGrant,
                        modifier = Modifier.align(Alignment.CenterVertically),
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            ProvideTextStyle(
                MaterialTheme.typography.bodySmall.copy(color = ink.copy(alpha = 0.75f)),
            ) { Text(note) }
        }
    }
}

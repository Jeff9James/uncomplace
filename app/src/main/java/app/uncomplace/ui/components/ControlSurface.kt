package app.uncomplace.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.uncomplace.data.Control
import app.uncomplace.data.ControlRule
import app.uncomplace.data.Controls
import app.uncomplace.data.Themeset
import app.uncomplace.ui.theme.LocalThemeset

/**
 * The control contract, in the app.
 *
 * A theme is a material, a type and a control language, and this is where a control asks the theme
 * what it is made of instead of being a Material control with a colour swapped. Every component
 * that adopts [ControlSurface] draws its ground from its own rule: the glass material, a panel, a
 * terminal element or a printed block, with the edge, the shadow and the corner the theme names.
 *
 * A control the theme does not name still draws: it falls back to the theme's own default rule, so
 * a themeset written from a paragraph applies to controls it has never heard of.
 */
val LocalControls = staticCompositionLocalOf { Controls.EMPTY }

/** The rule in force for [control] under the theme on screen. */
@Composable
fun controlRule(control: Control): ControlRule {
    val themeset: Themeset = LocalThemeset.current
    return themeset.controls.of(control)
}

/** The shape a rule draws: a capsule, a rounded box, a square or a cut corner. */
fun ControlRule.asShape(): Shape = when (shape) {
    ControlRule.SHAPE_CAPSULE -> CircleShape
    ControlRule.SHAPE_SQUARE -> RoundedCornerShape(0.dp)
    ControlRule.SHAPE_CUT -> RoundedCornerShape(2.dp)
    else -> RoundedCornerShape(radiusDp.dp)
}

/**
 * A control's ground and edge, drawn from its rule.
 *
 * The content is the control itself: a row, a chip, a button's label. What surrounds it is the
 * theme's answer, so the same `SettingsRow` is a glass pod, a terminal line or a printed block
 * depending on the theme and not on the row.
 */
@Composable
fun ControlSurface(
    control: Control,
    modifier: Modifier = Modifier,
    contentPadding: Dp? = null,
    /**
     * A ground painted over the theme's own, inside the control's shape. A chosen chip is the
     * surface filled with the accent, not a coloured rectangle behind its label: the label box is
     * only as wide as the word, so a fill drawn there reads as a highlighter.
     */
    fill: Color? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    if (app.uncomplace.ui.components.LocalPlainMaterial.current) {
        // Plain Material 3: the surface is the page, and the control is whatever M3 component the
        // caller put inside it. No ground, no edge, no theme texture.
        androidx.compose.foundation.layout.Box(modifier = modifier, content = content)
        return
    }
    val rule = controlRule(control)
    val themeset = LocalThemeset.current
    val shape = rule.asShape()
    val pad = contentPadding ?: rule.insetDp.dp
    val ink = MaterialTheme.colorScheme.onSurface
    val ground = MaterialTheme.colorScheme.surface
    val paper = MaterialTheme.colorScheme.background

    val framed = modifier.then(
        when (rule.surface) {
            ControlRule.SURFACE_GLASS -> Modifier
            ControlRule.SURFACE_TERMINAL -> Modifier
                .drawBehind {
                    drawRect(paper)
                    if (rule.edge == ControlRule.EDGE_RULE) {
                        drawLine(
                            color = ink,
                            start = Offset(0f, size.height),
                            end = Offset(size.width, size.height),
                            strokeWidth = 1f,
                        )
                    }
                }
                .then(
                    if (rule.edge == ControlRule.EDGE_BRACKET) {
                        Modifier.border(1.dp, ink, RoundedCornerShape(0.dp))
                    } else {
                        Modifier
                    },
                )
            ControlRule.SURFACE_BLOCK -> Modifier
                .drawBehind {
                    if (rule.shadow == ControlRule.SHADOW_HARD) {
                        drawRect(
                            color = ink,
                            topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                            size = size,
                        )
                    }
                }
                .background(ground)
                .then(
                    if (rule.edge == ControlRule.EDGE_BORDER) {
                        Modifier.border(3.dp, ink, RoundedCornerShape(0.dp))
                    } else {
                        Modifier
                    },
                )
            ControlRule.SURFACE_PANEL -> Modifier
                // A panel carries every edge and both shadows, not only the hairline: a theme whose
                // language is a hard border on a flat panel separates a dialog from its page with
                // that border and its offset, and drawing neither is what makes a dialog the same
                // colour as the page behind it.
                .drawBehind {
                    when (rule.shadow) {
                        ControlRule.SHADOW_HARD -> drawRect(
                            color = ink.copy(alpha = 0.55f),
                            topLeft = Offset(4.dp.toPx(), 4.dp.toPx()),
                            size = size,
                        )
                        ControlRule.SHADOW_CONTACT -> drawRect(
                            color = Color.Black.copy(alpha = 0.22f),
                            topLeft = Offset(0f, 2.dp.toPx()),
                            size = size,
                        )
                    }
                }
                .background(ground, shape)
                .then(
                    when (rule.edge) {
                        ControlRule.EDGE_RULE -> Modifier.border(1.dp, ink.copy(alpha = 0.35f), shape)
                        ControlRule.EDGE_BORDER -> Modifier.border(3.dp, ink, shape)
                        ControlRule.EDGE_BRACKET -> Modifier.border(1.dp, ink, shape)
                        ControlRule.EDGE_RIM -> Modifier.border(1.dp, ink.copy(alpha = 0.55f), shape)
                        else -> Modifier
                    },
                )
            else -> Modifier
        },
    )

    val painted = if (fill == null) framed else framed.background(fill, shape)

    if (rule.surface == ControlRule.SURFACE_GLASS && themeset.glass.draws()) {
        LiquidGlassSurface(
            material = themeset.glass,
            // The control surfaces are the largest and emptiest shapes in the app, which is where a
            // lens actually reads: a dialog, a sheet, a row and a field all have width to bend
            // across, where a 152 px tile has a ring. They were never asked for the lens, which is
            // why every one of them logged fallback.
            lens = true,
            // Named so the log says which surface the numbers belong to: every surface now has its
            // own reach and its own thickness, and one line for all of them is a number nobody can
            // attribute to a surface.
            surface = control.id,
            modifier = painted,
            cornerRadius = rule.radiusDp.dp,
        ) {
            Box(
                modifier = Modifier.padding(horizontal = pad, vertical = pad * 0.5f),
                content = content,
            )
        }
        return
    }
    Box(
        modifier = painted.clip(shape).padding(horizontal = pad, vertical = pad * 0.5f),
        content = content,
    )
}

/**
 * The type a control's label is set in, from the theme's ramp rather than from the component.
 *
 * The ramp is declared in the theme, so a terminal sets its rows at 14 and a poster sets them at
 * 16, and the component asks for `row` rather than for a number.
 */
@Composable
fun controlTextStyleFor(role: String): TextStyle {
    val themeset = LocalThemeset.current
    val base = when (role) {
        "display" -> MaterialTheme.typography.displayMedium
        "title" -> MaterialTheme.typography.titleLarge
        "sheetTitle" -> MaterialTheme.typography.headlineSmall
        "search" -> MaterialTheme.typography.titleMedium
        "row" -> MaterialTheme.typography.bodyLarge
        "label" -> MaterialTheme.typography.labelLarge
        "caption" -> MaterialTheme.typography.labelSmall
        "section" -> MaterialTheme.typography.labelMedium
        "state" -> MaterialTheme.typography.labelLarge
        else -> MaterialTheme.typography.bodyMedium
    }
    val size = themeset.type.ramp[role]
    return if (size == null) base else base.copy(fontSize = (size * themeset.type.scale).sp)
}

@Composable
fun controlTextStyle(control: Control): TextStyle {
    val rule = controlRule(control)
    val themeset = LocalThemeset.current
    val base = when (rule.type) {
        "display" -> MaterialTheme.typography.displayMedium
        "title" -> MaterialTheme.typography.titleLarge
        "sheetTitle" -> MaterialTheme.typography.headlineSmall
        "search" -> MaterialTheme.typography.titleMedium
        "row" -> MaterialTheme.typography.bodyLarge
        "label" -> MaterialTheme.typography.labelLarge
        "caption" -> MaterialTheme.typography.labelSmall
        "section" -> MaterialTheme.typography.labelMedium
        else -> MaterialTheme.typography.bodyMedium
    }
    // A theme that declares the ramp sets the size itself; a theme that does not keeps the
    // launcher's own scale, which is why the fallback is the role's size rather than a constant.
    val size = themeset.type.ramp[rule.type]
    return if (size == null) base else base.copy(fontSize = (size * themeset.type.scale).sp)
}

/** One line of a control, set in the type its rule names. */
@Composable
fun ControlText(
    control: Control,
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
) {
    Text(text = text, style = controlTextStyle(control), color = color, modifier = modifier)
}

/** The colour a rule tints a control with: the palette, its accent, or its ink. */
@Composable
fun ControlRule.tintColor(): Color = when (tint) {
    ControlRule.TINT_ACCENT -> MaterialTheme.colorScheme.primary
    ControlRule.TINT_INK -> MaterialTheme.colorScheme.onSurface
    ControlRule.TINT_SURFACE -> MaterialTheme.colorScheme.surface
    else -> Color.Transparent
}

/** A hex string for a colour, for the places that draw through a native paint. */
internal fun Color.hex(): String = "#%08X".format(toArgb())

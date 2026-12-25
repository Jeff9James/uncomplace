package app.uncomplace.ui.settings

import android.Manifest
import android.content.pm.PackageManager
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.uncomplace.capsule.CapsuleAnimation
import app.uncomplace.capsule.CapsuleAnimations
import app.uncomplace.capsule.CapsuleBuiltInLayouts
import app.uncomplace.capsule.CapsuleCardWidth
import app.uncomplace.capsule.CapsuleCorners
import app.uncomplace.capsule.CapsuleDensity
import app.uncomplace.capsule.CapsuleFill
import app.uncomplace.capsule.CapsuleGround
import app.uncomplace.capsule.CapsuleHapticStrength
import app.uncomplace.capsule.CapsuleHaptics
import app.uncomplace.capsule.CapsuleLandscapeMode
import app.uncomplace.capsule.CapsuleLookSettings
import app.uncomplace.capsule.CapsuleMirror
import app.uncomplace.capsule.CapsuleMotionFamily
import app.uncomplace.capsule.CapsuleMotionStyle
import app.uncomplace.capsule.CapsuleOpening
import app.uncomplace.capsule.CapsulePaint
import app.uncomplace.capsule.CapsuleShape
import app.uncomplace.capsule.CapsuleSize
import app.uncomplace.capsule.CapsuleSettings
import app.uncomplace.capsule.systemPrefersReducedMotion
import app.uncomplace.ui.components.ControlChip
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.components.ControlSwitch
import kotlinx.coroutines.delay

/**
 * The capsule's look, as four sections on its own page: layout (row H2), animation (rows A10 and
 * H3), vibration (row H5) and the mirror (row H6).
 *
 * It lives in its own file so `CapsuleScreen.kt` gains one line rather than a second copy of the
 * page, and so the two stores stay apart: [CapsuleSettings] is the wiring, [CapsuleLookSettings]
 * is this.
 */
@Composable
fun CapsuleLookSections(settings: CapsuleSettings) {
    val context = LocalContext.current
    val look = remember { CapsuleLookSettings(context) }
    val haptics = remember { CapsuleHaptics(context) }
    val mirror = remember { CapsuleMirror(context) }
    var naming by remember { mutableStateOf(false) }
    // Tuning lives behind one row. The page used to open as six blocks of choice chips, which is a
    // form; the shape, the corners and the theme are what a person comes here to change.
    var advanced by remember { mutableStateOf(false) }

    LookHeader("Layout")
    Text(
        text = "Four layouts ship, and anything you set can be saved as one of your own. " +
            "The card's width and its landscape arrangement are here too.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
    LookChips(
        options = CapsuleBuiltInLayouts.all.map { it.first to it.first },
        selected = "",
        onSelect = { name ->
            CapsuleBuiltInLayouts.all.firstOrNull { it.first == name }?.let { (_, layout) ->
                look.applyLayout(layout)
            }
        },
    )
    LookChips(
        label = "Corners",
        options = CapsuleCorners.entries.map { it.id to it.label },
        selected = look.corners.id,
        onSelect = { look.updateCorners(CapsuleCorners.fromId(it)) },
    )
    LookChips(
        label = "Background",
        options = CapsuleGround.entries.map { it.id to it.label },
        selected = look.ground.id,
        onSelect = { look.updateGround(CapsuleGround.fromId(it)) },
    )
    if (look.ground == CapsuleGround.Tinted || look.ground == CapsuleGround.Translucent) {
        LookSlider(
            label = "Opacity",
            value = look.opacityPercent,
            range = CapsuleLookSettings.MIN_OPACITY.toFloat()..
                CapsuleLookSettings.MAX_OPACITY.toFloat(),
            steps = 5,
            valueText = "${look.opacityPercent}%",
            onChange = look::updateOpacityPercent,
        )
    }
    if (look.ground != CapsuleGround.Outline) {
        FillRow(look)
    }

    // The tuning a person rarely touches stays behind one row. What the page opens with is the
    // shape, the corners and the background: the three things a capsule is judged on.
    AdvancedRow(open = advanced, onToggle = { advanced = !advanced })
    if (advanced) {
        LookChips(
            label = "Card width",
            options = CapsuleCardWidth.entries.map { it.id to it.label },
            selected = look.cardWidth.id,
            onSelect = { look.updateCardWidth(CapsuleCardWidth.fromId(it)) },
        )
        LookChips(
            label = "Density",
            options = CapsuleDensity.entries.map { it.id to it.label },
            selected = look.density.id,
            onSelect = { look.updateDensity(CapsuleDensity.fromId(it)) },
        )
        LookSlider(
            label = "Room inside the pill",
            value = look.innerPaddingDp,
            range = CapsuleLookSettings.MIN_PADDING_DP.toFloat()..
                CapsuleLookSettings.MAX_PADDING_DP.toFloat(),
            steps = 11,
            valueText = "${look.innerPaddingDp} dp",
            onChange = look::updateInnerPaddingDp,
        )
        LookChips(
            label = "Landscape",
            options = CapsuleLandscapeMode.entries.map { it.id to it.label },
            selected = look.landscape.id,
            onSelect = { look.updateLandscape(CapsuleLandscapeMode.fromId(it)) },
        )
        Text(
            text = "On a phone on its side the cutout moves to the edge of the screen. " +
                "\"Beside the cutout\" puts the pill next to the camera and opens a wide card there.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
        )
        LookChips(
            label = "Opening",
            options = CapsuleOpening.entries.map { it.id to it.label },
            selected = look.opening.id,
            onSelect = { look.updateOpening(CapsuleOpening.fromId(it)) },
        )
        Text(
            text = if (look.opening == CapsuleOpening.Up) {
                "The card opens above the pill. Where there is not enough room above it, the card " +
                    "opens downward instead and says so in the log, because a card off the top of " +
                    "the screen is worse than a card in the wrong direction."
            } else {
                "The card opens below the pill."
            },
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
        )
    }

    ControlRow(
        supporting = {
            Text(
                text = "Saves the layout as it stands now, so it can be put back in one tap.",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailing = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = { naming = true }) { Text("Save") }
        },
    ) {
        Text("Save this layout", style = MaterialTheme.typography.bodyLarge)
    }
    look.presets.forEach { (name, _) ->
        ControlRow(
            supporting = {
                Text("Your layout", style = MaterialTheme.typography.bodySmall)
            },
            trailing = {
                Row {
                    TextButton(shape = MaterialTheme.shapes.small, onClick = {
                        look.presets.firstOrNull { it.first == name }
                            ?.let { look.applyLayout(it.second) }
                    }) { Text("Apply") }
                    TextButton(shape = MaterialTheme.shapes.small, onClick = { look.deletePreset(name) }) { Text("Delete") }
                }
            },
        ) {
            Text(name, style = MaterialTheme.typography.bodyLarge)
        }
    }

    LookHeader("Animation")
    Text(
        text = "${CapsuleAnimations.all.size} named animations, each one a different way for the " +
            "card to arrive or leave. Pick one for opening, one for closing, and one for a new " +
            "event taking over the card.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
    LookToggle(
        label = "Animate the card",
        note = "Off means the card appears and disappears at once.",
        checked = look.animationsOn,
        onChange = look::updateAnimationsOn,
    )
    LookChips(
        label = "Style",
        options = CapsuleMotionStyle.entries.map { it.id to it.label },
        selected = look.motionStyle.id,
        onSelect = { look.updateMotionStyle(CapsuleMotionStyle.fromId(it)) },
    )
    AnimationRow("Opening", look.entry) { look.updateEntry(it) }
    AnimationRow("Closing", look.exit) { look.updateExit(it) }
    AnimationRow("New event", look.event) { look.updateEvent(it) }
    LookSlider(
        label = "Speed",
        value = look.speedPercent,
        range = CapsuleLookSettings.MIN_SPEED.toFloat()..CapsuleLookSettings.MAX_SPEED.toFloat(),
        steps = 5,
        valueText = "${look.speedPercent}% · ${look.effectiveDurationMs()} ms",
        onChange = look::updateSpeedPercent,
    )
    LookToggle(
        label = "Follow reduced motion",
        note = "When the phone asks for less motion, the card only fades.",
        checked = look.followReducedMotion,
        onChange = look::updateFollowReducedMotion,
    )
    MotionPreview(look)

    LookHeader("Vibration")
    if (!haptics.available()) {
        Text(
            text = "This phone reports no vibration motor, so nothing here will be felt.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
    LookToggle(
        label = "Vibrate",
        note = "The capsule buzzes on a gesture, when it opens and when an action runs.",
        checked = look.hapticsOn,
        onChange = look::updateHapticsOn,
    )
    LookChips(
        label = "Strength",
        options = CapsuleHapticStrength.entries.map { it.id to it.label },
        selected = look.hapticStrength.id,
        onSelect = {
            look.updateHapticStrength(CapsuleHapticStrength.fromId(it))
            haptics.preview(CapsuleHapticStrength.fromId(it))
        },
    )
    TextButton(shape = MaterialTheme.shapes.small, onClick = { haptics.preview(look.hapticStrength) },
        modifier = Modifier.padding(start = 8.dp),
    ) { Text("Feel it") }
    LookToggle(
        label = "On a tap",
        checked = look.hapticOnTap,
        onChange = look::updateHapticOnTap,
    )
    LookToggle(
        label = "When the card opens or closes",
        checked = look.hapticOnOpen,
        onChange = look::updateHapticOnOpen,
    )
    LookToggle(
        label = "When an action runs",
        checked = look.hapticOnAction,
        onChange = look::updateHapticOnAction,
    )

    LookHeader("Quick mirror")
    Text(
        text = "A front-camera mirror opened from the capsule, so you can check yourself without " +
            "leaving the camera app open afterwards. Inferred from the vendor's 2.2.0 release " +
            "note, which names the feature and does not describe it.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
    )
    LookToggle(
        label = "Offer the mirror",
        note = if (mirror.available()) {
            "Shown as a button in the card, and as an action a gesture can run."
        } else if (context.checkSelfPermission(Manifest.permission.CAMERA) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            "The camera permission is not granted, so the mirror cannot open yet."
        } else {
            "This phone reports no front camera."
        },
        checked = look.mirrorEnabled,
        onChange = look::updateMirrorEnabled,
    )
    LookSlider(
        label = "Closes after",
        value = look.mirrorSeconds,
        range = CapsuleLookSettings.MIN_MIRROR_SECONDS.toFloat()..
            CapsuleLookSettings.MAX_MIRROR_SECONDS.toFloat(),
        steps = 10,
        valueText = "${look.mirrorSeconds} s",
        onChange = look::updateMirrorSeconds,
    )
    Spacer(Modifier.height(16.dp))
    HorizontalDivider()

    if (naming) {
        var name by remember { mutableStateOf("") }
        AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = { naming = false },
            title = { Text("Name this layout") },
            text = {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    singleLine = true,
                    label = { Text("Name") },
                )
            },
            confirmButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = {
                        look.savePreset(name)
                        naming = false
                    },
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(shape = MaterialTheme.shapes.small, onClick = { naming = false }) { Text("Cancel") }
            },
        )
    }

    // The shape and size chips are the ones on the page above; this only re-reads them so the
    // preview below the animation list reflects them without the page being reopened.
    val previewShape = settings.shape
    val previewSize = settings.size
    ShapePreview(look, previewShape, previewSize)
}

/** One animation, with the family it belongs to, chosen in a dialog rather than a 56-row list. */
@Composable
private fun AnimationRow(label: String, chosen: CapsuleAnimation, onPick: (CapsuleAnimation) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ControlRow(
        supporting = {
            Text(
                text = "${chosen.family.label} · ${chosen.label}",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailing = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = { open = true }) { Text("Change") }
        },
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
    if (!open) return
    AlertDialog(shape = MaterialTheme.shapes.small, onDismissRequest = { open = false },
        title = { Text(label) },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                CapsuleMotionFamily.entries.forEach { family ->
                    Text(
                        text = family.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 12.dp, bottom = 4.dp),
                    )
                    AnimationChips(
                        animations = CapsuleAnimations.inFamily(family),
                        selected = chosen.id,
                        onSelect = {
                            onPick(it)
                            open = false
                        },
                    )
                }
            }
        },
        confirmButton = {
            TextButton(shape = MaterialTheme.shapes.small, onClick = { open = false }) { Text("Done") }
        },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AnimationChips(
    animations: List<CapsuleAnimation>,
    selected: String,
    onSelect: (CapsuleAnimation) -> Unit,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        animations.forEach { animation ->
            ControlChip(
                selected = selected == animation.id,
                onClick = { onSelect(animation) },
                label = animation.label,
            )
        }
    }
}

/** The chosen animation, played on a card the size of the real one. */
@Composable
private fun MotionPreview(look: CapsuleLookSettings) {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(true) }
    val reduced = look.followReducedMotion && systemPrefersReducedMotion(context)

    LaunchedEffect(tick) {
        if (tick == 0) return@LaunchedEffect
        shown = false
        delay(160)
        shown = true
    }

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(132.dp),
            contentAlignment = Alignment.Center,
        ) {
            androidx.compose.animation.AnimatedVisibility(
                visible = shown,
                enter = if (look.animationsOn) {
                    look.entry.enter(look.motionStyle, reduced)
                } else {
                    androidx.compose.animation.EnterTransition.None
                },
                exit = if (look.animationsOn) {
                    look.exit.exit(look.motionStyle, reduced)
                } else {
                    androidx.compose.animation.ExitTransition.None
                },
            ) {
                Surface(
                    shape = RoundedCornerShape(CapsulePaint.cardCornerDp(look.corners).dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    tonalElevation = 3.dp,
                    shadowElevation = 8.dp,
                    modifier = Modifier.size(width = 240.dp, height = 96.dp),
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("New event", style = MaterialTheme.typography.titleSmall)
                        Text(
                            text = look.entry.label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Button(shape = MaterialTheme.shapes.small, onClick = { tick++ }) { Text("Play it") }
    }
}

/** The pill at the shape, size and corners the page is set to, so the layout numbers are visible. */
@Composable
private fun ShapePreview(
    look: CapsuleLookSettings,
    shape: CapsuleShape,
    size: CapsuleSize,
) {
    val (baseWidth, baseHeight) = app.uncomplace.capsule.CapsuleGeometry.collapsedBase(shape)
    val height = baseHeight * size.scale
    val width = baseWidth * size.scale
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = RoundedCornerShape(CapsulePaint.pillCornerDp(look.corners, shape, height).dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            tonalElevation = 3.dp,
            modifier = Modifier
                .size(width = width.dp, height = height.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Text(
                    text = "1:24",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = look.innerPaddingDp.dp),
                )
            }
        }
        Text(
            text = "${look.corners.label} · ${look.cardWidth.label} card",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun LookHeader(text: String) {
    Text(
        text = text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 8.dp),
    )
}

@Composable
private fun LookToggle(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit,
    note: String? = null,
) {
    ControlRow(
        supporting = if (note == null) {
            null
        } else {
            { Text(note, style = MaterialTheme.typography.bodySmall) }
        },
        trailing = { ControlSwitch(checked = checked, onCheckedChange = onChange) },
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LookSlider(
    label: String,
    value: Int,
    range: ClosedFloatingPointRange<Float>,
    steps: Int,
    valueText: String,
    onChange: (Int) -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Slider(
            value = value.toFloat(),
            onValueChange = { onChange(it.toInt()) },
            valueRange = range,
            steps = steps,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
/** One row that opens the tuning, closed until it is asked for. */
@Composable
private fun AdvancedRow(open: Boolean, onToggle: () -> Unit) {
    ControlRow(
        supporting = {
            Text(
                text = if (open) "Width, density, room inside the pill, landscape and opening."
                else "Width, density and the rest of the tuning.",
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailing = {
            Text(if (open) "Hide" else "Show", style = MaterialTheme.typography.labelLarge)
        },
        onClick = onToggle,
    ) {
        Text("Advanced", style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun LookChips(
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    label: String? = null,
) {
    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        if (label != null) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.padding(bottom = 6.dp),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            options.forEach { (id, text) ->
                ControlChip(
                    selected = selected == id,
                    onClick = { onSelect(id) },
                    label = text,
                )
            }
        }
    }
}

/**
 * The pill's fill: ten swatches and a hex field, plus "Theme" for no fill at all.
 *
 * A swatch is the colour itself, so the row is read rather than interpreted; the tick on the
 * chosen one is a border in the theme's outline colour, which reads on both a black and a white
 * swatch. The hex field saves only a complete six-digit colour: a half-typed one is left in the
 * field and not written to the store, so the capsule cannot end up with a fill nobody chose.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FillRow(look: CapsuleLookSettings) {
    var typed by remember { mutableStateOf(look.fillHex.orEmpty()) }

    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
        Text(
            text = "Fill",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.padding(bottom = 6.dp),
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Swatch(
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                label = "Theme",
                selected = look.fillHex == null,
                onClick = {
                    look.updateFill(null)
                    typed = ""
                },
            )
            CapsuleFill.palette.forEach { hex ->
                val color = CapsuleFill.color(hex) ?: return@forEach
                Swatch(
                    color = color,
                    label = hex,
                    selected = look.fillHex == hex,
                    onClick = {
                        look.updateFill(hex)
                        typed = hex
                    },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = typed,
            onValueChange = { text ->
                typed = text
                CapsuleFill.normalise(text)?.let { look.updateFill(it) }
            },
            singleLine = true,
            label = { Text("Or a hex colour") },
            supportingText = {
                Text(
                    text = if (typed.isNotEmpty() && CapsuleFill.normalise(typed) == null) {
                        "Six hex digits, like #1B1B1F. Nothing is saved until it is complete."
                    } else {
                        "The label turns black or white to stay readable on it."
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun Swatch(
    color: Color,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(CircleShape)
            .background(color)
            .border(
                width = if (selected) 3.dp else 1.dp,
                color = if (selected) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.outlineVariant
                },
                shape = CircleShape,
            )
            .clickable(onClick = onClick)
            .semanticsLabel(label),
    )
}

/** A swatch is a colour with no text, so it needs a name for a screen reader. */
private fun Modifier.semanticsLabel(label: String): Modifier = this.then(
    Modifier.semantics { contentDescription = label },
)

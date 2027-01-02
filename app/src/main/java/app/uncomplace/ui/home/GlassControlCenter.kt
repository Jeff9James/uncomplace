package app.uncomplace.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.lock.LockControls
import app.uncomplace.ui.components.LocalLiquidBackdrop
import app.uncomplace.ui.components.liquidGlass
import app.uncomplace.ui.theme.LocalThemeset

/**
 * Their Control Center: a glass sheet down from the top right, over the home it dims.
 *
 * Their launcher opens it that way and carries Settings as one of its tiles, which is where this
 * home's settings door lives now that the mark in the corner is gone.
 *
 * Every control here is wired to the phone: the two sliders read and write the system's own
 * brightness and media volume through [LockControls], and a tile that cannot work on this phone -
 * the torch with no flash, brightness without the write permission - says so by opening the screen
 * that grants it rather than pretending to toggle.
 */
@Composable
fun GlassControlCenter(
    onDismiss: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenFilter: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val glass = LocalThemeset.current.glass
    val backdrop = LocalLiquidBackdrop.current
    val controls = remember(context) { LockControls(context) }
    var brightness by remember { mutableStateOf(controls.brightness()) }
    var volume by remember { mutableStateOf(controls.volumeFraction()) }
    var torchOn by remember { mutableStateOf(controls.isTorchOn()) }
    val shape = RoundedCornerShape(32.dp)

    Box(modifier = modifier.fillMaxSize()) {
        // Their scrim: the page steps back into the dark so the sheet is the only lit thing.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.34f))
                .clickable(onClick = onDismiss),
        )
        Column(
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(top = 56.dp, end = 12.dp, start = 12.dp)
                .fillMaxWidth(0.94f)
                .liquidGlass(glass = glass, shape = shape, backdrop = backdrop, cornerRadius = 32.dp)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SliderRow(
                label = "Home brightness",
                value = brightness,
                valueLabel = "${(brightness * 100).toInt()}%",
                enabled = controls.canWriteBrightness(),
                onChange = {
                    brightness = it
                    if (controls.canWriteBrightness()) controls.setBrightness(it)
                },
                onBlocked = { controls.requestBrightnessPermission(context) },
            )
            SliderRow(
                label = "Media volume",
                value = volume,
                valueLabel = "${(volume * 100).toInt()}%",
                enabled = true,
                onChange = {
                    volume = it
                    controls.setVolumeFraction(it)
                },
                onBlocked = {},
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                ControlTile(
                    label = "Settings",
                    icon = R.drawable.ic_settings_cog,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenSettings()
                    },
                )
                ControlTile(
                    label = "Screen filter",
                    icon = R.drawable.ic_widgets,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        onDismiss()
                        onOpenFilter()
                    },
                )
                ControlTile(
                    label = if (torchOn) "Torch on" else "Torch",
                    icon = R.drawable.ic_one_handed,
                    modifier = Modifier.weight(1f),
                    onClick = {
                        controls.toggleTorch()
                        torchOn = controls.isTorchOn()
                    },
                )
            }
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    valueLabel: String,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onBlocked: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            Text(
                text = valueLabel,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (enabled) {
            Slider(value = value, onValueChange = onChange)
        } else {
            // A slider that cannot write the system setting is not drawn: the row offers the screen
            // that grants it instead, which is the same rule the settings pages follow.
            Text(
                text = "Tap to allow changing brightness",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.fillMaxWidth().clickable(onClick = onBlocked).padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun ControlTile(
    label: String,
    icon: Int,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val glass = LocalThemeset.current.glass
    val backdrop = LocalLiquidBackdrop.current
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .liquidGlass(glass = glass, shape = CircleShape, backdrop = backdrop)
                .clickable(onClick = onClick),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(icon),
                contentDescription = label,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(24.dp),
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 6.dp),
        )
    }
}

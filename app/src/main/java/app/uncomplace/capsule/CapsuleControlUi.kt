package app.uncomplace.capsule

import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.media.MediaMetadata
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import android.os.Build
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * The controls the capsule carries: the position of whatever is playing, then brightness, media
 * volume, the flashlight's strength and the network speed, one in front at a time.
 *
 * Every control writes to the phone while the finger is still down. A slider in an overlay that
 * only applies when the finger lifts is a slider nobody trusts twice.
 */
@Composable
fun CapsuleControlsCard(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember { CapsuleControlsStore(context) }

    Column(modifier = modifier.fillMaxWidth()) {
        SeekRow()
        ControlPicker(control = store.control, onSelect = { store.updateControl(it) })
        Spacer(Modifier.height(4.dp))
        when (store.control) {
            CapsuleControl.Brightness -> BrightnessControl()
            CapsuleControl.Volume -> VolumeControl()
            CapsuleControl.Torch -> TorchControl(store)
            CapsuleControl.Speed -> SpeedControl()
            CapsuleControl.Toggles -> TogglesControl()
        }
    }
}

/**
 * Seeking, but only when there is a track to seek in. The position is read from the session every
 * half second and held still while a finger is on the slider, so the thumb never jumps back
 * underneath the person dragging it.
 */
@Composable
private fun SeekRow() {
    var duration by remember { mutableLongStateOf(0L) }
    var position by remember { mutableLongStateOf(0L) }
    var title by remember { mutableStateOf("") }
    var hasSession by remember { mutableStateOf(false) }
    var dragging by remember { mutableStateOf(false) }
    var draggedFraction by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        while (true) {
            val controller = CapsuleRuntime.mediaController()
            val metadata = controller?.metadata
            hasSession = controller != null
            duration = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0L
            title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()
            if (!dragging) {
                position = controller?.playbackState?.position ?: 0L
            }
            delay(500)
        }
    }

    if (!hasSession || duration <= 0L) return

    val fraction = if (dragging) {
        draggedFraction
    } else {
        CapsuleControlMath.seekFraction(position, duration)
    }
    val shown = if (dragging) {
        CapsuleControlMath.seekPositionMs(draggedFraction, duration)
    } else {
        position.coerceIn(0L, duration)
    }

    Text(
        text = title.ifBlank { "Playing" },
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
    )
    Slider(
        value = fraction,
        onValueChange = { wanted ->
            dragging = true
            draggedFraction = wanted
        },
        onValueChangeFinished = {
            val target = CapsuleControlMath.seekPositionMs(draggedFraction, duration)
            runCatching { CapsuleRuntime.mediaController()?.transportControls?.seekTo(target) }
            dragging = false
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(
            text = CapsuleClock.text(shown),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = CapsuleClock.text(duration),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun ControlPicker(control: CapsuleControl, onSelect: (CapsuleControl) -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth(),
    ) {
        CapsuleControl.entries.forEach { entry ->
            FilterChip(
                selected = control == entry,
                onClick = { onSelect(entry) },
                label = { Text(entry.label) },
            )
        }
    }
}

/**
 * Brightness. Writing the level needs the modify-system-settings grant, which is made on a system
 * screen, so an ungranted control says so and offers the screen instead of moving nothing.
 *
 * The first drag also puts the panel in manual mode: on a phone in adaptive brightness a level
 * written underneath it would not move the screen, and a slider that does nothing is worse than
 * one that admits it needs a grant.
 */
@Composable
private fun BrightnessControl() {
    val context = LocalContext.current
    var granted by remember { mutableStateOf(Settings.System.canWrite(context)) }
    var level by remember { mutableIntStateOf(readBrightness(context)) }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            granted = Settings.System.canWrite(context)
        }
    }

    if (!granted) {
        ListItem(
            headlineContent = { Text("Brightness needs the modify system settings permission") },
            trailingContent = {
                TextButton(onClick = { openWriteSettings(context) }) { Text("Allow") }
            },
        )
        return
    }

    Slider(
        value = CapsuleControlMath.brightnessFraction(level),
        onValueChange = { fraction ->
            val next = CapsuleControlMath.brightnessLevel(fraction)
            level = next
            writeBrightness(context, next)
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = "Brightness", style = MaterialTheme.typography.labelSmall)
        Text(
            text = "${level * 100 / CapsuleControlMath.BRIGHTNESS_MAX}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** Media volume. The stream is read again while the card is open, because a volume key changes it. */
@Composable
private fun VolumeControl() {
    val context = LocalContext.current
    val audio = remember { context.getSystemService(AudioManager::class.java) }
    val maxIndex = remember { audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 0 }
    var index by remember {
        mutableIntStateOf(audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0)
    }

    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            index = audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: index
        }
    }

    if (maxIndex <= 0) {
        Text(
            text = "This phone reports no media volume stream.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }

    Slider(
        value = CapsuleControlMath.volumeFraction(index, maxIndex),
        onValueChange = { fraction ->
            val next = CapsuleControlMath.volumeIndex(fraction, maxIndex)
            index = next
            runCatching { audio?.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0) }
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Row(
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Text(text = "Media volume", style = MaterialTheme.typography.labelSmall)
        Text(
            text = "${index * 100 / maxIndex}%",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The flashlight as a state and a strength. The switch follows the flash itself rather than what
 * this card last asked for, so a torch turned on by the gesture action shows as on here too.
 */
@Composable
private fun TorchControl(store: CapsuleControlsStore) {
    val context = LocalContext.current
    val torch = remember { CapsuleTorch(context, store) }
    var cameraGranted by remember { mutableStateOf(CapsuleActions.canUseTorch(context)) }

    DisposableEffect(torch) {
        torch.start()
        onDispose { torch.stop() }
    }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            cameraGranted = CapsuleActions.canUseTorch(context)
        }
    }

    ListItem(
        headlineContent = { Text("Flashlight") },
        trailingContent = {
            Switch(
                checked = torch.on,
                onCheckedChange = { wanted -> torch.setTorch(wanted) },
                enabled = torch.available,
            )
        },
    )

    when {
        !cameraGranted -> {
            Text(
                text = "The flashlight needs the camera permission.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { openAppSettings(context) }) { Text("Open app settings") }
        }
        !torch.available -> Text(
            text = "This phone reports no flashlight.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        torch.maxLevel <= 1 -> Text(
            text = "This phone's flashlight has one strength.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        else -> {
            Slider(
                value = CapsuleControlMath.clampTorchLevel(torch.level, torch.maxLevel).toFloat(),
                onValueChange = { wanted -> torch.setStrength(wanted.roundToInt()) },
                valueRange = 1f..torch.maxLevel.toFloat(),
                steps = (torch.maxLevel - 2).coerceAtLeast(0),
                modifier = Modifier.fillMaxWidth(),
            )
            Row(
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(text = "Strength", style = MaterialTheme.typography.labelSmall)
                Text(
                    text = "${torch.level} of ${torch.maxLevel}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * The network speed: what the phone is moving right now, and a test that measures the connection
 * itself. The live figure is the device's own counters; the test is one download, timed.
 */
@Composable
private fun SpeedControl() {
    val sampler = remember { LiveNetworkSpeed() }
    val scope = rememberCoroutineScope()
    var live by remember { mutableLongStateOf(0L) }
    var testing by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        sampler.sample()
        while (true) {
            delay(1000)
            live = sampler.sample()
        }
    }

    ListItem(
        headlineContent = { Text("Right now") },
        trailingContent = { Text(CapsuleControlMath.formatSpeed(live)) },
    )

    FilledTonalButton(
        onClick = {
            if (!testing) {
                testing = true
                result = null
                scope.launch {
                    val sample = runCatching { CapsuleSpeedTest.download() }.getOrNull()
                    result = if (sample == null) {
                        "The test could not reach the network."
                    } else {
                        CapsuleControlMath.formatMbps(sample.mbps)
                    }
                    testing = false
                }
            }
        },
        enabled = !testing,
    ) {
        Text(if (testing) "Testing..." else "Test download")
    }

    val measured = result
    if (measured != null) {
        Text(
            text = measured,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun readBrightness(context: Context): Int = runCatching {
    Settings.System.getInt(
        context.contentResolver,
        Settings.System.SCREEN_BRIGHTNESS,
        DEFAULT_BRIGHTNESS,
    )
}.getOrDefault(DEFAULT_BRIGHTNESS)

private fun writeBrightness(context: Context, level: Int) {
    runCatching {
        val resolver = context.contentResolver
        Settings.System.putInt(
            resolver,
            Settings.System.SCREEN_BRIGHTNESS_MODE,
            Settings.System.SCREEN_BRIGHTNESS_MODE_MANUAL,
        )
        Settings.System.putInt(resolver, Settings.System.SCREEN_BRIGHTNESS, level)
    }
}

/** The grant lives on a system screen, and this runs inside a service, so the intent needs a task. */
private fun openWriteSettings(context: Context) {
    val intent = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private fun openAppSettings(context: Context) {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:${context.packageName}")
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    runCatching { context.startActivity(intent) }
}

private const val DEFAULT_BRIGHTNESS = 128

/**
 * The three system switches a person reaches for while something else is on screen. Wi-Fi and
 * Bluetooth cannot be flipped by an app since Android 10 and 12, so those two rows open the
 * system's own panel over the capsule rather than pretending; Do Not Disturb can be flipped, and
 * is, once the notification policy grant the app already asks for is held.
 */
@Composable
private fun TogglesControl() {
    val context = LocalContext.current
    val manager = remember { context.getSystemService(android.app.NotificationManager::class.java) }
    var quiet by remember {
        mutableStateOf(
            manager != null &&
                manager.isNotificationPolicyAccessGranted &&
                manager.currentInterruptionFilter != android.app.NotificationManager.INTERRUPTION_FILTER_ALL,
        )
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        ToggleLine(
            label = "Wi-Fi",
            value = "Open",
            onClick = {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    Intent(android.provider.Settings.Panel.ACTION_WIFI)
                } else {
                    Intent(android.provider.Settings.ACTION_WIFI_SETTINGS)
                }
                runCatching {
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
        )
        ToggleLine(
            label = "Bluetooth",
            value = "Open",
            onClick = {
                val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    Intent(android.provider.Settings.Panel.ACTION_BLUETOOTH)
                } else {
                    Intent(android.provider.Settings.ACTION_BLUETOOTH_SETTINGS)
                }
                runCatching {
                    context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                }
            },
        )
        ToggleLine(
            label = "Do Not Disturb",
            value = if (quiet) "On" else "Off",
            onClick = {
                if (manager == null || !manager.isNotificationPolicyAccessGranted) {
                    runCatching {
                        context.startActivity(
                            Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                        )
                    }
                } else {
                    quiet = !quiet
                    runCatching {
                        manager.setInterruptionFilter(
                            if (quiet) {
                                android.app.NotificationManager.INTERRUPTION_FILTER_PRIORITY
                            } else {
                                android.app.NotificationManager.INTERRUPTION_FILTER_ALL
                            },
                        )
                    }
                }
            },
        )
    }
}

@Composable
private fun ToggleLine(label: String, value: String, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onClick) { Text(value) }
    }
}

package app.uncomplace.capsule

import androidx.compose.ui.platform.LocalContext
import app.uncomplace.capsule.eq.EqualizerRuntime
import app.uncomplace.capsule.eq.EqualizerDisplay
import app.uncomplace.capsule.cards.CardStrip
import app.uncomplace.capsule.general.GeneralNotificationCard

import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp

/**
 * The expanded card.
 *
 * Split out of `CapsuleUi.kt` when the card gained two jobs it did not have before: a landscape
 * arrangement (row A8) and a body that swaps with the chosen animation when the activity changes
 * (row A10). The pill, the gestures and the theme stay in `CapsuleUi.kt`; this file is only what
 * the card draws.
 *
 * Landscape is not a stretched portrait card. On a phone on its side the screen is wide and short,
 * so a card here puts the thing and its controls beside each other instead of stacking them: the
 * track on the left and its transport on the right, the download's name and percentage on one line
 * with the bar under both. That is the whole of what "landscape layout" means in row A8.
 */
@Composable
fun CapsuleCard(
    activity: CapsuleActivity?,
    /** The next live thing after [activity], shown as one compact line under it. */
    second: CapsuleActivity? = null,
    now: Long,
    look: CapsuleLookSettings,
    landscape: Boolean,
    mirrorOpen: Boolean,
    mirror: CapsuleMirror,
    onAction: (CapsuleAction) -> Unit,
    onCollapse: () -> Unit,
    onReply: (String, String) -> Unit,
    onReplyFocus: (Boolean) -> Unit,
    onOpenMirror: () -> Unit,
    onCloseMirror: () -> Unit,
    reduced: Boolean = false,
    /** The island's mini-event notice, drawn in the card the way it always has been. */
    miniEvents: @Composable () -> Unit = {},
    /** The most width the window can offer, from the screen the overlay is on. */
    maxWidthDp: Float = CapsuleGeometry.EXPANDED_WIDTH_DP,
    /** The pill's drawn height. The card starts at its middle and pads its content past it. */
    overlapDp: Float = 0f,
    modifier: Modifier = Modifier,
) {
    val padding = (CARD_PADDING_DP * look.density.scale).dp
    val corner = CapsulePaint.cardCornerDp(look.corners)
    val shape = RoundedCornerShape(corner.dp)
    val ground = cardGround(look)
    val key = if (mirrorOpen) "mirror" else activity?.key ?: "empty"
    // Landscape asks for a wider card than portrait, because the screen has the room sideways and
    // none downwards. Either way the window's own limit wins.
    // Asked once per card: opening the camera manager on every recomposition would be a cost for
    // a button that only changes when the permission does.
    val mirrorReady = remember(mirror) { mirror.available() }
    val wantedDp = if (landscape) maxOf(look.cardWidth.dp, CARD_WIDE_WIDTH_DP) else look.cardWidth.dp
    val widthDp = wantedDp.coerceAtMost(maxWidthDp).coerceAtLeast(1f)

    Surface(
        shape = shape,
        color = ground,
        contentColor = capsuleContent(look),
        tonalElevation = if (look.ground == CapsuleGround.Surface) 3.dp else 0.dp,
        shadowElevation = if (look.ground == CapsuleGround.Outline) 0.dp else 10.dp,
        modifier = modifier
            // Up by half the pill, so the card's top edge is the pill's middle and the two read
            // as one shape. Nothing is drawn above the card's own bounds, so nothing clips.
            .offset(y = (-(overlapDp / 2f)).dp)
            .width(widthDp.dp)
            .then(
                if (look.ground == CapsuleGround.Outline) {
                    Modifier.border(1.dp, MaterialTheme.colorScheme.outline, shape)
                } else {
                    Modifier
                },
            ),
    ) {
        // The top padding clears the half of the pill that now sits over the card.
        Column(
            modifier = Modifier
                .padding(
                    start = padding,
                    end = padding,
                    bottom = padding,
                    top = padding + (overlapDp / 2f).dp,
                )
                .onGloballyPositioned { box ->
                    android.util.Log.i(
                        "CapsuleCard",
                        "content=${box.boundsInRoot()} overlap=$overlapDp pad=$padding",
                    )
                },
        ) {
            // The card's body, once. It used to be wrapped in an AnimatedContent, which measured
            // itself to the first line of its content (69 x 36 px on the emulator) and clipped the
            // rest: that is the cut first row he photographed, and it was not an animation that
            // had not finished, it was a box that never had the right size. The card's own entry
            // animation is what reveals it; two nested animations over one reveal was one too many.
            if (key == "mirror") {
                MirrorBody(mirror, look, onCloseMirror)
            } else {
                ActivityBody(
                    activity = activity,
                    now = now,
                    wide = landscape,
                    onAction = onAction,
                    onReply = onReply,
                    onReplyFocus = onReplyFocus,
                )
            }
            if (second != null) {
                SecondActivityLine(second = second, now = now)
            }
            // The live app's own shortcuts, when it publishes any. Nothing is drawn for an app
            // that publishes none, so this cannot look like a broken section.
            val shortcutPackage = activity?.packageNameOrNull()
            if (shortcutPackage != null) {
                ShortcutStrip(packageName = shortcutPackage)
            }
            miniEvents()
            // The controls ride in the card too: seek, brightness, volume, the torch and the
            // network speed are the things a person reaches for while something is playing.
            CapsuleControlsCard(modifier = Modifier.padding(top = 12.dp))
            Spacer(Modifier.height(if (landscape) 8.dp else 12.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                if (look.mirrorEnabled && !mirrorOpen && mirrorReady) {
                    TextButton(onClick = onOpenMirror) { Text("Mirror") }
                }
                FilledTonalButton(onClick = onCollapse) { Text("Close") }
            }
        }
    }
}

@Composable
private fun ActivityBody(
    activity: CapsuleActivity?,
    now: Long,
    wide: Boolean,
    onAction: (CapsuleAction) -> Unit,
    onReply: (String, String) -> Unit,
    onReplyFocus: (Boolean) -> Unit,
) {
    when (activity) {
        is CapsuleActivity.Music -> MusicBody(activity, wide, onAction)
        is CapsuleActivity.Timer -> TimerBody(activity, now, wide)
        is CapsuleActivity.Download -> DownloadBody(activity, wide)
        is CapsuleActivity.Message -> MessageBody(activity, wide, onReply, onReplyFocus)
        is CapsuleActivity.Call -> CallBody(activity, wide)
        is CapsuleActivity.Charging -> ChargingBody(activity, wide)
        is CapsuleActivity.Notification -> GeneralNotificationCard(activity)
        // Nothing live: the capsule shows the person's own cards. This is the seam the cards
        // branch brought with it; without it the card strip is built and never drawn.
        null -> CardStrip()
    }
}

/** The track on the left, its transport on the right when the screen is wide. */
@Composable
private fun MusicBody(
    activity: CapsuleActivity.Music,
    wide: Boolean,
    onAction: (CapsuleAction) -> Unit,
) {
    val context = LocalContext.current
    val title: @Composable () -> Unit = {
        Column {
            Text(
                text = activity.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (activity.artist.isNotBlank()) {
                Text(
                    text = activity.artist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
    val transport: @Composable () -> Unit = {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilledTonalButton(onClick = { onAction(CapsuleAction.Previous) }) { Text("Prev") }
            FilledTonalButton(onClick = { onAction(CapsuleAction.PlayPause) }) {
                Text(if (activity.playing) "Pause" else "Play")
            }
            FilledTonalButton(onClick = { onAction(CapsuleAction.Next) }) { Text("Next") }
        }
    }
    if (wide) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box(modifier = Modifier.weight(1f)) { title() }
            Spacer(Modifier.width(16.dp))
            transport()
        }
    } else {
        title()
        Spacer(Modifier.height(12.dp))
        transport()
    }
    // The equalizer sits under the track, in the card, because that is where the music is. It
    // draws flat bars and says which grant is missing until the audio permission is allowed.
    Spacer(Modifier.height(12.dp))
    EqualizerDisplay(style = EqualizerRuntime.settings(context).style, playing = activity.playing)
}

@Composable
private fun TimerBody(activity: CapsuleActivity.Timer, now: Long, wide: Boolean) {
    val text = if (activity.countingUp) {
        CapsuleClock.text(activity.elapsedMillis(now))
    } else {
        CapsuleClock.text(activity.remainingMillis(now))
    }
    if (wide) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(text = text, style = MaterialTheme.typography.headlineMedium)
            if (activity.label.isNotBlank()) {
                Text(
                    text = activity.label,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    } else {
        Text(text = text, style = MaterialTheme.typography.headlineMedium)
        if (activity.label.isNotBlank()) {
            Text(
                text = activity.label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DownloadBody(activity: CapsuleActivity.Download, wide: Boolean) {
    if (wide) {
        Row(
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = activity.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            Spacer(Modifier.width(12.dp))
            Text(
                text = "${activity.percent}%",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Text(
            text = activity.title,
            style = MaterialTheme.typography.titleSmall,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(8.dp))
    }
    if (!wide) Spacer(Modifier.height(2.dp))
    LinearProgressIndicator(
        progress = { activity.percent / 100f },
        modifier = Modifier.fillMaxWidth(),
    )
    if (!wide) {
        Spacer(Modifier.height(6.dp))
        Text(
            text = "${activity.percent}%",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MessageBody(
    activity: CapsuleActivity.Message,
    wide: Boolean,
    onReply: (String, String) -> Unit,
    onReplyFocus: (Boolean) -> Unit,
) {
    Text(
        text = activity.appLabel,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Text(
        text = activity.title,
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    if (activity.text.isNotBlank()) {
        Text(
            text = activity.text,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (wide) 2 else 3,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (!CapsuleReplies.canReply(activity.key)) return
    var replying by remember(activity.key) { mutableStateOf(false) }
    var draft by remember(activity.key) { mutableStateOf("") }
    Spacer(Modifier.height(8.dp))
    if (!replying) {
        FilledTonalButton(
            onClick = {
                replying = true
                onReplyFocus(true)
            },
        ) { Text("Reply") }
    } else {
        OutlinedTextField(
            value = draft,
            onValueChange = { draft = it },
            placeholder = { Text("Reply to ${activity.appLabel}") },
            singleLine = false,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
            TextButton(
                onClick = {
                    replying = false
                    draft = ""
                    onReplyFocus(false)
                },
            ) { Text("Cancel") }
            FilledTonalButton(
                onClick = {
                    onReply(activity.key, draft)
                    replying = false
                    draft = ""
                    onReplyFocus(false)
                },
            ) { Text("Send") }
        }
    }
}

@Composable
private fun CallBody(activity: CapsuleActivity.Call, wide: Boolean) {
    if (wide) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = activity.appLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Text(
                text = activity.title,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    } else {
        Text(
            text = activity.appLabel,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = activity.title,
            style = MaterialTheme.typography.titleMedium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (activity.text.isNotBlank()) {
        Text(text = activity.text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ChargingBody(activity: CapsuleActivity.Charging, wide: Boolean) {
    if (wide) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                text = "${activity.percent}%",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.onGloballyPositioned { box ->
                    android.util.Log.i("CapsuleCard", "percent=${box.boundsInRoot()}")
                },
            )
            Text(
                text = "Charging",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    } else {
        Text(text = "${activity.percent}%", style = MaterialTheme.typography.headlineMedium)
        Text(
            text = "Charging",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyBody() {
    Text(
        text = "Nothing is live right now.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

/** Row H6 in the card: the front camera, mirrored, with the reason when it cannot be. */
@Composable
private fun MirrorBody(mirror: CapsuleMirror, look: CapsuleLookSettings, onClose: () -> Unit) {
    Column {
        Text(
            text = "Mirror",
            style = MaterialTheme.typography.titleSmall,
        )
        Spacer(Modifier.height(8.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(MIRROR_HEIGHT_DP.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLowest),
            contentAlignment = Alignment.Center,
        ) {
            if (mirror.state == CapsuleMirrorState.Unavailable) {
                Text(
                    text = mirror.problem ?: "The camera is not available.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            } else {
                mirror.Preview(modifier = Modifier.fillMaxSize())
                if (mirror.state == CapsuleMirrorState.Opening) {
                    Text(
                        text = "Opening the camera…",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Closes by itself after ${look.mirrorSeconds} seconds.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/**
 * The card's fill: the person's chosen colour if they chose one, at full alpha, and otherwise the
 * opaque surface for its ground.
 *
 * The opacity setting is the pill's, a small thing on the edge that can afford to show what is
 * behind it. The card is a panel with text on it, so app content reading through the words is not
 * a style, it is unreadable: the card never takes the opacity.
 */
@Composable
private fun cardGround(look: CapsuleLookSettings): Color {
    val chosen = CapsuleFill.color(look.fillHex)
    return when (look.ground) {
        CapsuleGround.Surface -> chosen ?: MaterialTheme.colorScheme.surfaceContainerHigh
        CapsuleGround.Tinted -> chosen ?: MaterialTheme.colorScheme.secondaryContainer
        CapsuleGround.Translucent -> chosen ?: MaterialTheme.colorScheme.surfaceContainerHigh
        CapsuleGround.Outline -> chosen ?: MaterialTheme.colorScheme.surfaceContainerHigh
    }
}

/**
 * The pill's fill for each ground, with the chosen colour when there is one and the person's
 * opacity applied to the see-through grounds. The card does not use this: a panel with text on it
 * is not a window, so [cardGround] keeps it opaque.
 */
@Composable
internal fun capsuleSurface(look: CapsuleLookSettings): Color {
    val alpha = look.opacityPercent.coerceIn(0, 100) / 100f
    val chosen = CapsuleFill.color(look.fillHex)
    return when (look.ground) {
        CapsuleGround.Outline -> Color.Transparent
        CapsuleGround.Surface -> chosen ?: MaterialTheme.colorScheme.surfaceContainerHigh
        CapsuleGround.Tinted -> (chosen ?: MaterialTheme.colorScheme.secondaryContainer)
            .copy(alpha = alpha)
        CapsuleGround.Translucent -> (chosen ?: MaterialTheme.colorScheme.surface)
            .copy(alpha = alpha)
    }
}

/**
 * What reads on that fill. A chosen fill is a colour the theme knows nothing about, so the label
 * comes from the fill's own luminance; without one the theme's `onSurface` is right by definition.
 */
@Composable
internal fun capsuleContent(look: CapsuleLookSettings): Color {
    val chosen = CapsuleFill.color(look.fillHex)
    if (chosen != null && look.ground != CapsuleGround.Outline) return CapsuleFill.contentOn(chosen)
    return MaterialTheme.colorScheme.onSurface
}

private const val CARD_PADDING_DP = 16f
private const val CARD_WIDE_WIDTH_DP = 420f
private const val MIRROR_HEIGHT_DP = 150f

/**
 * The second live thing, one line: what it is and the number that matters about it. It is
 * deliberately smaller than the card's own body, because the person is looking at the first one.
 */
@Composable
private fun SecondActivityLine(second: CapsuleActivity, now: Long) {
    val (label, value) = when (second) {
        is CapsuleActivity.Music -> second.title to (if (second.playing) "Playing" else "Paused")
        is CapsuleActivity.Timer -> second.label.ifBlank { "Timer" } to if (second.countingUp) {
            CapsuleClock.text(second.elapsedMillis(now))
        } else {
            CapsuleClock.text(second.remainingMillis(now))
        }
        is CapsuleActivity.Download -> second.title to "${second.percent}%"
        is CapsuleActivity.Message -> second.appLabel to second.title
        is CapsuleActivity.Call -> second.appLabel to second.title
        is CapsuleActivity.Charging -> "Charging" to "${second.percent}%"
        is CapsuleActivity.Notification -> second.appLabel to second.title
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f, fill = false),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelMedium,
            maxLines = 1,
        )
    }
}

/**
 * Up to four shortcuts the live app publishes, as buttons. An app that publishes none draws
 * nothing at all: no header, no spinner, no empty row.
 */
@Composable
private fun ShortcutStrip(packageName: String) {
    val context = LocalContext.current
    val source = remember { CapsuleShortcuts(context) }
    val shortcuts = remember(packageName) { source.forPackage(packageName) }
    if (shortcuts.isEmpty()) return
    Column(modifier = Modifier.padding(top = 8.dp)) {
        shortcuts.take(4).forEach { shortcut ->
            TextButton(
                onClick = { source.start(shortcut) },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    text = shortcut.label,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

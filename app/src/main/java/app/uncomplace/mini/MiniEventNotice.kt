package app.uncomplace.mini

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.theme.Motion
import kotlinx.coroutines.delay

/**
 * A mini event, drawn.
 *
 * The surface is the capsule's own card surface (the same colour role, elevation and shadow its
 * live activities use), so a notice dropped into the capsule looks like it belongs there instead
 * of like a widget on top of it. Material owns the component; the timing comes from [Motion], and
 * nothing here moves a value that changes constantly.
 *
 * The notice is not tappable on purpose: a mini event goes away by itself, and a tap in the
 * capsule belongs to the capsule's own gestures.
 */
@Composable
fun MiniEventNotice(event: MiniEvent, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(CORNER_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = modifier,
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                text = event.title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (event.detail.isNotBlank()) {
                Text(
                    text = event.detail,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            val progress = event.progress
            if (progress != null) {
                Spacer(Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { progress.coerceIn(0, 100) / 100f },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * The notice, following whatever the sources last posted, and taking it away when its time is up.
 *
 * One host, wherever the capsule decides to draw it. The expiry is read from the event, so a
 * host that mounts late does not restart a notice's life, and [MiniEventCenter.dismiss] is given
 * the id, so a host that was showing an older notice cannot clear a newer one.
 */
@Composable
fun MiniEventHost(modifier: Modifier = Modifier) {
    val event = MiniEventCenter.current
    var last by remember { mutableStateOf<MiniEvent?>(null) }

    LaunchedEffect(event?.id) {
        val shown = event ?: return@LaunchedEffect
        last = shown
        val remaining = shown.expiresAtMillis() - System.currentTimeMillis()
        if (remaining > 0) delay(remaining)
        MiniEventCenter.dismiss(shown.id)
    }

    // While the event is going away, `last` is what the exit animation is about.
    val shown = event ?: last

    AnimatedVisibility(
        visible = event != null,
        enter = fadeIn(animationSpec = Motion.enterSpec()) +
            slideInVertically(animationSpec = Motion.enterSpec()) { height -> -height / 4 },
        exit = fadeOut(animationSpec = Motion.enterSpec()),
        modifier = modifier,
    ) {
        shown?.let { MiniEventNotice(it) }
    }
}

/** Matches the capsule's expanded card corner, so the two read as one surface. */
private const val CORNER_DP = 20

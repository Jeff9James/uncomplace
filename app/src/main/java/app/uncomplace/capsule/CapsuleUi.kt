package app.uncomplace.capsule

import android.os.Build
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.Surface
import app.uncomplace.mini.MiniEventHost
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.isSystemInDarkTheme
import app.uncomplace.ui.theme.Motion
import kotlinx.coroutines.delay

/**
 * Material You colours for the overlay, taken from the wallpaper the way the two apps this copies
 * do, and the plain scheme on anything older than Android 12.
 */
@Composable
fun CapsuleTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}

/**
 * The capsule: a pill around the camera cutout that opens into a card. [onAction] runs whatever a
 * gesture is mapped to; opening and closing is this composable's own business.
 */
@Composable
fun CapsuleOverlay(
    controller: CapsuleController,
    settings: CapsuleSettings,
    menu: CapsuleMenuStore,
    notes: QuickNotesStore,
    onAction: (CapsuleAction) -> Unit,
    onReply: (String, String) -> Unit,
    onReplyFocus: (Boolean) -> Unit,
    onLaunch: (String) -> Unit,
) {
    var expanded by remember { mutableStateOf(false) }
    var dialing by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    val foreground = CapsuleRuntime.foreground
    val rule = remember(foreground) { CapsuleRuntime.appRules?.ruleFor(foreground) }
    val visible = if (CapsuleRules.visible(rule)) {
        controller.activities.filter(settings::shows)
    } else {
        emptyList()
    }
    val top = CapsuleActivities.top(visible)
    val now = rememberClock(ticking = top is CapsuleActivity.Timer || expanded)

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.animateContentSize(
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioLowBouncy,
                stiffness = Spring.StiffnessMediumLow,
            ),
        ),
    ) {
        // The menu is a mode: while it is open the pill's tap closes it and the other gestures
        // wait, so a swipe cannot run an action behind a panel the finger cannot see through.
        val gestureModifier = Modifier.capsuleGestures { gesture ->
            val action = CapsuleRules.actionFor(gesture, rule, settings.actionFor(gesture))
            when {
                // The notch menu, the card and the dialer are three surfaces of one capsule: only
                // one of them is open at a time.
                action == CapsuleAction.OpenMenu -> {
                    menuOpen = !menuOpen
                    expanded = false
                    dialing = false
                }
                // While the menu is open it is a mode: the pill's tap closes it and the other
                // gestures wait, so a swipe cannot run an action behind the panel.
                menuOpen -> if (gesture == CapsuleGesture.Tap) menuOpen = false
                action == CapsuleAction.Expand -> {
                    dialing = false
                    expanded = !expanded
                    menuOpen = false
                }
                // The dialer is a card of the capsule's own, not an action the service can run,
                // and it needs the keyboard, so the window is told to take focus while it is open.
                action == CapsuleAction.Dialer -> {
                    dialing = !dialing
                    expanded = false
                    menuOpen = false
                    CapsuleRuntime.requestWindowFocus?.invoke(dialing)
                }
                else -> onAction(action)
            }
        }
        MiniCapsule(top, settings, now, gestureModifier)
        AnimatedVisibility(
            visible = dialing,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            DialCard(
                onClose = {
                    dialing = false
                    CapsuleRuntime.requestWindowFocus?.invoke(false)
                },
            )
        }
        AnimatedVisibility(
            visible = expanded && !dialing,
            enter = fadeIn() + expandVertically(
                animationSpec = spring(dampingRatio = Spring.DampingRatioLowBouncy),
            ),
            exit = fadeOut() + shrinkVertically(),
        ) {
            ExpandedCard(
                activity = top,
                now = now,
                onAction = onAction,
                onCollapse = { expanded = false },
                onReply = onReply,
                onReplyFocus = onReplyFocus,
            )
        }
        // The panel slides down from the pill on the sheet curve, the way the drawer does, and it
        // is one surface: a folder opens inside it rather than replacing it.
        AnimatedVisibility(
            visible = menuOpen,
            enter = fadeIn(tween(Motion.SMALL_MS)) + expandVertically(
                animationSpec = tween(Motion.MEDIUM_MS, easing = Motion.EaseSheet),
            ),
            exit = fadeOut(tween(Motion.SMALL_MS)) + shrinkVertically(
                animationSpec = tween(Motion.SMALL_MS, easing = Motion.EaseSheet),
            ),
        ) {
            NotchMenuPanel(
                menu = menu,
                notes = notes,
                onLaunch = onLaunch,
                onFocusChange = onReplyFocus,
                onClose = { menuOpen = false },
            )
        }
    }
}

/**
 * A number pad that hands the call to the phone's own dialer. It does not place the call itself:
 * ACTION_DIAL opens the dialer with the number in it, so the person presses the green button and
 * nothing is placed without them.
 */
@Composable
private fun DialCard(onClose: () -> Unit) {
    val context = LocalContext.current
    var number by remember { mutableStateOf("") }
    Surface(
        shape = RoundedCornerShape(CapsuleGeometry.EXPANDED_CORNER_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .padding(top = 8.dp)
            .width(CapsuleGeometry.EXPANDED_WIDTH_DP.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = "Dial a number", style = MaterialTheme.typography.titleSmall)
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(
                value = number,
                onValueChange = { typed -> number = typed.filter { it.isDigit() || it in "+*#" } },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.End,
                modifier = Modifier.fillMaxWidth(),
            ) {
                TextButton(onClick = onClose) { Text("Close") }
                FilledTonalButton(
                    enabled = number.isNotBlank(),
                    onClick = {
                        val intent = Intent(
                            Intent.ACTION_DIAL,
                            Uri.parse("tel:" + Uri.encode(number)),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        runCatching { context.startActivity(intent) }
                        onClose()
                    },
                ) { Text("Dial") }
            }
        }
    }
}

@Composable
private fun MiniCapsule(
    activity: CapsuleActivity?,
    settings: CapsuleSettings,
    now: Long,
    modifier: Modifier,
) {
    val (baseWidthDp, baseHeightDp) = CapsuleGeometry.collapsedBase(settings.shape)
    val heightDp = baseHeightDp * settings.size.scale
    val widthDp = baseWidthDp * settings.size.scale
    val corner = CapsuleGeometry.collapsedCornerDp(settings.shape, heightDp).dp

    Surface(
        shape = RoundedCornerShape(corner),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 6.dp,
        modifier = modifier
            .width(widthDp.dp)
            .height(heightDp.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
            modifier = Modifier.fillMaxWidth(),
        ) {
            val summary = summaryOf(activity, now)
            if (summary.isEmpty()) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .background(MaterialTheme.colorScheme.onSurfaceVariant, CircleShape),
                )
            } else {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(horizontal = 10.dp),
                )
            }
        }
    }
}

@Composable
private fun ExpandedCard(
    activity: CapsuleActivity?,
    now: Long,
    onAction: (CapsuleAction) -> Unit,
    onCollapse: () -> Unit,
    onReply: (String, String) -> Unit,
    onReplyFocus: (Boolean) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(CapsuleGeometry.EXPANDED_CORNER_DP.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = 3.dp,
        shadowElevation = 10.dp,
        modifier = Modifier
            .padding(top = 8.dp)
            .width(CapsuleGeometry.EXPANDED_WIDTH_DP.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            when (activity) {
                is CapsuleActivity.Music -> MusicCard(activity, onAction)
                is CapsuleActivity.Timer -> TimerCard(activity, now)
                is CapsuleActivity.Download -> DownloadCard(activity)
                is CapsuleActivity.Message -> MessageCard(activity, onReply, onReplyFocus)
                is CapsuleActivity.Call -> CallCard(activity)
                is CapsuleActivity.Charging -> ChargingCard(activity)
                null -> EmptyCard()
            }
            // The mini events ride in the same card rather than in a second one: one notice at a
            // time, in the place the capsule already is, and it disappears by itself.
            MiniEventHost()
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                FilledTonalButton(onClick = onCollapse) { Text("Close") }
            }
        }
    }
}

@Composable
private fun MusicCard(activity: CapsuleActivity.Music, onAction: (CapsuleAction) -> Unit) {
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
    Spacer(Modifier.height(12.dp))
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FilledTonalButton(onClick = { onAction(CapsuleAction.Previous) }) { Text("Prev") }
        FilledTonalButton(onClick = { onAction(CapsuleAction.PlayPause) }) {
            Text(if (activity.playing) "Pause" else "Play")
        }
        FilledTonalButton(onClick = { onAction(CapsuleAction.Next) }) { Text("Next") }
    }
}

@Composable
private fun TimerCard(activity: CapsuleActivity.Timer, now: Long) {
    val text = if (activity.countingUp) {
        CapsuleClock.text(activity.elapsedMillis(now))
    } else {
        CapsuleClock.text(activity.remainingMillis(now))
    }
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

@Composable
private fun DownloadCard(activity: CapsuleActivity.Download) {
    Text(
        text = activity.title,
        style = MaterialTheme.typography.titleSmall,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
    Spacer(Modifier.height(8.dp))
    LinearProgressIndicator(
        progress = { activity.percent / 100f },
        modifier = Modifier.fillMaxWidth(),
    )
    Spacer(Modifier.height(6.dp))
    Text(
        text = "${activity.percent}%",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun MessageCard(
    activity: CapsuleActivity.Message,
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
            maxLines = 3,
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
private fun CallCard(activity: CapsuleActivity.Call) {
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
    if (activity.text.isNotBlank()) {
        Text(text = activity.text, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun ChargingCard(activity: CapsuleActivity.Charging) {
    Text(text = "${activity.percent}%", style = MaterialTheme.typography.headlineMedium)
    Text(
        text = "Charging",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun EmptyCard() {
    Text(
        text = "Nothing is live right now.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

private fun summaryOf(activity: CapsuleActivity?, now: Long): String = when (activity) {
    null -> ""
    is CapsuleActivity.Music -> (if (activity.playing) "\u25B6 " else "\u23F8 ") + activity.title
    is CapsuleActivity.Timer -> if (activity.countingUp) {
        CapsuleClock.text(activity.elapsedMillis(now))
    } else {
        CapsuleClock.text(activity.remainingMillis(now))
    }
    is CapsuleActivity.Download -> "${activity.percent}%"
    is CapsuleActivity.Message -> activity.title.ifBlank { activity.appLabel }
    is CapsuleActivity.Call -> activity.title.ifBlank { activity.appLabel }
    is CapsuleActivity.Charging -> "${activity.percent}%"
}

/** A clock that only ticks while something on screen needs the time. */
@Composable
private fun rememberClock(ticking: Boolean): Long {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(ticking) {
        while (ticking) {
            now = System.currentTimeMillis()
            delay(1000)
        }
    }
    return now
}

/**
 * One touch, read once. The rules themselves live in [CapsuleGestures] so they can be tested
 * without a device; this only measures the touch.
 */
private fun Modifier.capsuleGestures(onGesture: (CapsuleGesture) -> Unit): Modifier =
    this
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = { onGesture(CapsuleGesture.Tap) },
                onDoubleTap = { onGesture(CapsuleGesture.DoubleTap) },
                onLongPress = { onGesture(CapsuleGesture.LongPress) },
            )
        }
        .pointerInput(Unit) {
            var dragged = 0f
            detectHorizontalDragGestures(
                onDragStart = { dragged = 0f },
                onDragEnd = {
                    val slop = viewConfiguration.touchSlop * 1.5f
                    if (kotlin.math.abs(dragged) >= slop) {
                        onGesture(
                            CapsuleGestures.classify(dragged, 0f, 120L, slop),
                        )
                    }
                },
                onHorizontalDrag = { change, dragAmount ->
                    dragged += dragAmount
                    change.consume()
                },
            )
        }
        .pointerInput(Unit) {
            var dragged = 0f
            detectVerticalDragGestures(
                onDragStart = { dragged = 0f },
                onDragEnd = {
                    val slop = viewConfiguration.touchSlop * 1.5f
                    if (kotlin.math.abs(dragged) >= slop) {
                        onGesture(
                            CapsuleGestures.classify(0f, dragged, 120L, slop),
                        )
                    }
                },
                onVerticalDrag = { change, dragAmount ->
                    dragged += dragAmount
                    change.consume()
                },
            )
        }

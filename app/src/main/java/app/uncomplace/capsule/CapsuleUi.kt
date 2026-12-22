package app.uncomplace.capsule

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.util.Log
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.zIndex
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.mini.MiniEventHost
import app.uncomplace.ui.theme.Motion
import androidx.compose.foundation.isSystemInDarkTheme
import app.uncomplace.capsule.cards.CardStrip
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.roundToInt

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
 * The capsule: a pill around the camera cutout that opens into a card.
 *
 * The composition is one place because the capsule is one surface with four modes — the card, the
 * dialer, the notch menu, and the mirror — and only one of them may be open at a time. What each
 * mode looks like and how it moves comes from [CapsuleLookSettings]; what a gesture runs comes
 * from the per-app rule in front of it, falling through to [CapsuleSettings].
 *
 * The card's body is `CapsuleCard`, the dialer is [DialCard], the menu is [NotchMenuPanel] and the
 * mirror lives in the card, because the mirror is a thing the card shows rather than a fifth mode.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CapsuleOverlay(
    controller: CapsuleController,
    settings: CapsuleSettings,
    look: CapsuleLookSettings,
    landscape: Boolean,
    menu: CapsuleMenuStore,
    notes: QuickNotesStore,
    onAction: (CapsuleAction) -> Unit,
    onReply: (String, String) -> Unit,
    onReplyFocus: (Boolean) -> Unit,
    onLaunch: (String) -> Unit,
) {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    val haptics = remember { CapsuleHaptics(context) }
    val mirror = remember { CapsuleMirror(context) }

    var expanded by remember { mutableStateOf(false) }
    var dialing by remember { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var mirrorOpen by remember { mutableStateOf(false) }
    val callTargets = remember { CapsuleTargets(context) }
    var cardHeightPx by remember { mutableIntStateOf(0) }
    // Where the finger has taken the island so far, in dp, on top of the saved offset. The saved
    // value is only written on release, so a drag does not hit the settings file on every frame.
    var dragYDp by remember { mutableFloatStateOf(0f) }
    val gapPx = with(LocalDensity.current) { 8.dp.roundToPx() }

    val foreground = CapsuleRuntime.foreground
    val rule = remember(foreground) { CapsuleRuntime.appRules?.ruleFor(foreground) }
    val visible = if (CapsuleRules.visible(rule)) {
        controller.activities.filter(settings::shows)
    } else {
        emptyList()
    }
    // The halo is part of the island, so its reading is taken here and handed to the pill rather
    // than drawn by a second window of its own.
    val charging = controller.activities.filterIsInstance<CapsuleActivity.Charging>().firstOrNull()
    val haloPercent = if (charging != null && settings.showHalo) charging.percent else null
    // A live activity is the other thing that brings the island up, and it takes it down again
    // when the activity ends. A notification raises it on its own and it expires.
    LaunchedEffect(visible.isNotEmpty()) {
        if (visible.isNotEmpty()) {
            CapsuleRuntime.showIsland(CapsuleRuntime.IslandReason.ACTIVITY, holdMs = 0)
        } else if (CapsuleRuntime.islandReason == CapsuleRuntime.IslandReason.ACTIVITY) {
            CapsuleRuntime.hideIsland()
        }
    }
    if (!CapsuleRuntime.islandShown) {
        // Idle: the cutout is a plain hole. One invisible tap target is all that is left, and it
        // sits over the punch hole because the window itself is placed there.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) { CapsuleRuntime.showIsland(CapsuleRuntime.IslandReason.TAP) },
        )
        return
    }
    val (top, second) = CapsuleActivities.topTwo(visible)
    val now = rememberClock(ticking = top is CapsuleActivity.Timer || expanded)
    val reduced = look.followReducedMotion && systemPrefersReducedMotion(context)
    // Up is a real arrangement, not a rotation of the card: the window rises by the card's own
    // height so the card has somewhere to be. If there is no room above the pill it opens down.
    val opensUp = expanded && CapsuleOpening.opensUpward(
        requested = look.opening,
        riseRoomPx = CapsuleRuntime.riseRoomPx,
        cardHeightPx = cardHeightPx,
    )
    SideEffect {
        val wanted = if (opensUp) cardHeightPx + gapPx else 0
        if (wanted != CapsuleRuntime.risePx) {
            CapsuleRuntime.risePx = wanted
            CapsuleRuntime.layoutRefresh?.invoke()
        }
    }
    LaunchedEffect(expanded, opensUp) {
        if (expanded && look.opening == CapsuleOpening.Up && !opensUp) {
            Log.w(
                TAG,
                "Opening upward was asked for, but only ${CapsuleRuntime.riseRoomPx} px is above " +
                    "the pill and the card is $cardHeightPx px; opening downward instead.",
            )
        }
    }

    fun setExpanded(value: Boolean) {
        if (expanded == value) return
        expanded = value
        haptics.play(if (value) CapsuleHapticEvent.Open else CapsuleHapticEvent.Close, look)
    }

    fun setDialing(value: Boolean) {
        if (dialing == value) return
        dialing = value
        haptics.play(if (value) CapsuleHapticEvent.Open else CapsuleHapticEvent.Close, look)
    }

    // A camera left running is the one thing a quick check must not do, so the mirror closes
    // itself after the time the person set, and it closes with the card.
    LaunchedEffect(mirrorOpen) {
        if (mirrorOpen) {
            delay(look.mirrorSeconds * 1000L)
            mirrorOpen = false
        } else {
            mirror.close()
        }
    }
    LaunchedEffect(expanded, dialing) { if (!expanded || dialing) mirrorOpen = false }
    DisposableEffect(Unit) { onDispose { mirror.close() } }

    val cardEnter: EnterTransition = if (look.animationsOn) {
        look.entry.enter(look.motionStyle, reduced)
    } else {
        EnterTransition.None
    }
    val cardExit: ExitTransition = if (look.animationsOn) {
        look.exit.exit(look.motionStyle, reduced)
    } else {
        ExitTransition.None
    }

    // No animateContentSize here. It animated the column's size and the content reflowed into it
    // on every frame, so mid-open the card's content was laid out for a box the shape had not
    // reached yet: that is the hard horizontal edge inside the card and the half-drawn Close
    // button he photographed. The card is laid out once at its final size and the look layer's own
    // entry animation reveals it.
    // The pill's drawn height, so the card can start at its middle and pad its content past it.
    val pillHeightDp = CapsuleGeometry.collapsed(
        density = LocalDensity.current.density,
        shape = settings.shape,
        size = settings.size,
        screenWidthPx = (configuration.screenWidthDp * LocalDensity.current.density).toInt(),
        cutout = CapsuleRuntime.cutout,
        offsetXDp = settings.offsetXDp,
        offsetYDp = settings.offsetYDp,
    ).heightPx / LocalDensity.current.density

    // Where the phone says the camera ends. WindowInsets.displayCutout is the cutout in this
    // window's own coordinates, which is the only placement that cannot drift from the hardware;
    // the display's own cutout rect is the fallback for a window the system reports no insets to.
    val insetDensity = LocalDensity.current
    val insetTopPx = if (CapsuleRuntime.placeByInsets) {
        val reported = WindowInsets.displayCutout.getTop(insetDensity)
        if (reported > 0) reported else CapsuleRuntime.cutout.bottom
    } else {
        0
    }
    // The display cutout inset is where the cutout ends, not where it starts. The island's top edge
    // is where it starts, so the island sits on the cutout line and grows down over the camera
    // instead of standing off beneath it, which is what left room for a second shape on the screen.
    val cutoutHeightPx = CapsuleRuntime.cutout.heightPx
    val cutoutLinePx = if (insetTopPx > 0 && cutoutHeightPx > 0) {
        (insetTopPx - cutoutHeightPx).coerceAtLeast(0)
    } else {
        insetTopPx
    }
    // The window starts at the cutout's top edge, which is the top of the display on a phone whose
    // camera sits on that edge. The pill's own Position offset is applied inside the island, so the
    // ring stays on the camera while the pill moves under it.
    val closedTopDp = (cutoutLinePx / insetDensity.density).dp

    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.padding(top = closedTopDp),
    ) {
        // The menu is a mode: while it is open the pill's tap closes it and the other gestures
        // wait, so a swipe cannot run an action behind a panel the finger cannot see through.
        val gestureModifier = Modifier.capsuleGestures(
            onHold = { haptics.play(CapsuleHapticEvent.Tap, look) },
            onMove = { dyPx ->
                val room = CapsuleSettings.MAX_OFFSET_DP.toFloat()
                dragYDp = (dragYDp + dyPx / insetDensity.density)
                    .coerceIn(-room - settings.offsetYDp, room - settings.offsetYDp)
            },
            onMoveEnd = {
                if (dragYDp != 0f) {
                    settings.updateOffsetYDp((settings.offsetYDp + dragYDp).roundToInt())
                    dragYDp = 0f
                    CapsuleRuntime.layoutRefresh?.invoke()
                }
            },
        ) { gesture ->
            haptics.play(CapsuleHapticEvent.Tap, look)
            val action = CapsuleRules.actionFor(gesture, rule, settings.actionFor(gesture))
            when {
                // The notch menu, the card, the dialer and the mirror are surfaces of one capsule:
                // only one of them is open at a time.
                action == CapsuleAction.OpenMenu -> {
                    menuOpen = !menuOpen
                    setExpanded(false)
                    setDialing(false)
                }
                menuOpen -> if (gesture == CapsuleGesture.Tap) menuOpen = false
                action == CapsuleAction.Expand -> {
                    setDialing(false)
                    menuOpen = false
                    setExpanded(!expanded)
                }
                // The mirror is drawn by the card, so the card has to be open for it.
                action == CapsuleAction.Mirror -> {
                    if (look.mirrorEnabled && mirror.available()) {
                        menuOpen = false
                        setDialing(false)
                        mirrorOpen = true
                        setExpanded(true)
                    }
                    haptics.play(CapsuleHapticEvent.Action, look)
                }
                // Call is one action with two paths. A contact or number kept in settings dials
                // straight away; with nothing kept, the keypad opens, which is the typed-number
                // path and the only one that needs the keyboard, so the window takes focus.
                action == CapsuleAction.Call -> {
                    setExpanded(false)
                    menuOpen = false
                    if (callTargets.targetFor(CapsuleAction.Call).isSet) {
                        setDialing(false)
                        haptics.play(CapsuleHapticEvent.Action, look)
                        onAction(action)
                    } else {
                        setDialing(!dialing)
                        CapsuleRuntime.requestWindowFocus?.invoke(dialing)
                    }
                }
                else -> {
                    haptics.play(CapsuleHapticEvent.Action, look)
                    onAction(action)
                }
            }
        }

        val pill: @Composable () -> Unit = {
            // Drawn over the card: the card's top edge is the pill's middle when it opens down,
            // so without this the card would cover the pill's lower half. The touch target is the
            // whole island, ring included, because the ring and the pill are one composable.
            Island(
                activity = top,
                settings = settings,
                look = look,
                now = now,
                haloPercent = haloPercent,
                offsetYDp = settings.offsetYDp + dragYDp,
                modifier = gestureModifier.then(Modifier.zIndex(1f)),
            )
        }
        val card: @Composable () -> Unit = {
            AnimatedVisibility(visible = dialing, enter = cardEnter, exit = cardExit) {
                DialCard(
                    look = look,
                    landscape = landscape,
                    maxWidthDp = (configuration.screenWidthDp - 32).toFloat(),
                    onClose = {
                        setDialing(false)
                        CapsuleRuntime.requestWindowFocus?.invoke(false)
                    },
                )
            }
            AnimatedVisibility(visible = expanded && !dialing, enter = cardEnter, exit = cardExit) {
                CapsuleCard(
                    activity = top,
                    second = second,
                    now = now,
                    look = look,
                    landscape = landscape,
                    mirrorOpen = mirrorOpen,
                    mirror = mirror,
                    onAction = { action ->
                        haptics.play(CapsuleHapticEvent.Action, look)
                        onAction(action)
                    },
                    onCollapse = { setExpanded(false) },
                    onReply = onReply,
                    onReplyFocus = onReplyFocus,
                    onOpenMirror = {
                        mirrorOpen = true
                        haptics.play(CapsuleHapticEvent.Action, look)
                    },
                    onCloseMirror = { mirrorOpen = false },
                    reduced = reduced,
                    maxWidthDp = (configuration.screenWidthDp - 32).toFloat(),
                    miniEvents = { MiniEventHost() },
                    // The card starts at the pill's middle when it opens down: one shape rather
                    // than two with a gap. Opening up, it sits above the pill and the window
                    // rise does the rest.
                    overlapDp = if (opensUp) 0f else pillHeightDp,
                    modifier = Modifier.onSizeChanged { cardHeightPx = it.height },
                )
            }
        }

        if (opensUp) {
            card()
            pill()
        } else {
            pill()
            card()
        }

        // The panel slides down from the pill on the sheet curve, the way the drawer does, and it
        // is one surface: a folder opens inside it rather than replacing it. It keeps that curve
        // rather than the card's chosen animation, because it is a sheet and not the card.
        AnimatedVisibility(
            visible = menuOpen,
            enter = if (look.animationsOn) {
                fadeIn(tween(Motion.SMALL_MS)) + expandVertically(
                    animationSpec = tween(Motion.MEDIUM_MS, easing = Motion.EaseSheet),
                )
            } else {
                EnterTransition.None
            },
            exit = if (look.animationsOn) {
                fadeOut(tween(Motion.SMALL_MS)) + shrinkVertically(
                    animationSpec = tween(Motion.SMALL_MS, easing = Motion.EaseSheet),
                )
            } else {
                ExitTransition.None
            },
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

/** The tag the capsule logs under when a setting cannot be honoured on this screen. */
private const val TAG = "Capsule"

/**
 * A number pad that hands the call to the phone's own dialer. It does not place the call itself:
 * ACTION_DIAL opens the dialer with the number in it, so the person presses the green button and
 * nothing is placed without them.
 */
@Composable
private fun DialCard(
    look: CapsuleLookSettings,
    landscape: Boolean,
    maxWidthDp: Float,
    onClose: () -> Unit,
) {
    val context = LocalContext.current
    var number by remember { mutableStateOf("") }
    val shape = RoundedCornerShape(CapsulePaint.cardCornerDp(look.corners).dp)
    val wantedDp = if (landscape) maxOf(look.cardWidth.dp, 420f) else look.cardWidth.dp
    Surface(
        shape = shape,
        color = capsuleSurface(look),
        contentColor = capsuleContent(look),
        tonalElevation = if (look.ground == CapsuleGround.Surface) 3.dp else 0.dp,
        shadowElevation = if (look.ground == CapsuleGround.Outline) 0.dp else 10.dp,
        border = if (look.ground == CapsuleGround.Outline) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        } else {
            null
        },
        modifier = Modifier
            .padding(top = 8.dp)
            .width(wantedDp.coerceAtMost(maxWidthDp).coerceAtLeast(1f).dp),
    ) {
        Column(modifier = Modifier.padding((16f * look.density.scale).dp)) {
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
    look: CapsuleLookSettings,
    now: Long,
    modifier: Modifier,
) {
    // The same numbers the window was laid out with: the cutout is the floor, so the pill covers
    // the camera and its top edge is the cutout's top edge. The corner still comes from the look
    // layer, which owns how round the capsule is drawn.
    val density = LocalDensity.current.density
    val metrics = CapsuleGeometry.collapsed(
        density = density,
        shape = settings.shape,
        size = settings.size,
        screenWidthPx = (LocalConfiguration.current.screenWidthDp * density).toInt(),
        cutout = CapsuleRuntime.cutout,
        offsetXDp = settings.offsetXDp,
        offsetYDp = settings.offsetYDp,
    )
    val heightDp = metrics.heightPx / density
    val widthDp = metrics.widthPx / density
    val cornerDp = CapsulePaint.pillCornerDp(look.corners, settings.shape, heightDp)
    val shape = RoundedCornerShape(cornerDp.dp)

    Surface(
        shape = shape,
        color = capsuleSurface(look),
        contentColor = capsuleContent(look),
        tonalElevation = if (look.ground == CapsuleGround.Surface) 3.dp else 0.dp,
        shadowElevation = if (look.ground == CapsuleGround.Outline) 0.dp else 6.dp,
        border = if (look.ground == CapsuleGround.Outline) {
            BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
        } else {
            null
        },
        modifier = modifier
            .width(widthDp.dp)
            .height(heightDp.dp),
    ) {
        // The closed capsule carries no content: no now-playing line, no label, no dot. Everything
        // it has to say belongs to the opened card, and a shape the size of the camera is not a
        // place to read from.
        Box(Modifier.fillMaxSize())
    }
}

/**
 * The island: the ring that circles the camera and the pill that hangs off the bottom of it, drawn
 * as one thing. One composable, one window, one touch target, and the camera is visible through the
 * ring because the ring is an outline and the pill starts at the cutout's bottom edge.
 *
 * The ring's top edge is the top of the display, because on this class of phone the camera sits on
 * that edge and there is no pixel above it to draw on. Everything else of the ring is on the
 * screen, and the part of it that passes under the pill is covered by the pill, so what shows is a
 * ring that runs into the pill at both sides rather than an arc that stops in mid-air.
 */
@Composable
private fun Island(
    activity: CapsuleActivity?,
    settings: CapsuleSettings,
    look: CapsuleLookSettings,
    now: Long,
    haloPercent: Int?,
    offsetYDp: Float,
    modifier: Modifier,
) {
    val density = LocalDensity.current.density
    val cutout = CapsuleRuntime.cutout
    val metrics = CapsuleGeometry.collapsed(
        density = density,
        shape = settings.shape,
        size = settings.size,
        screenWidthPx = (LocalConfiguration.current.screenWidthDp * density).toInt(),
        cutout = cutout,
        offsetXDp = settings.offsetXDp,
        offsetYDp = 0,
    )
    val strokePx = CapsuleHalo.STROKE_DP * density
    val gapPx = CapsuleHalo.GAP_DP * density
    val cutoutBottomPx = if (cutout.isEmpty) 0 else cutout.bottom
    // The ring's outer edge is the cutout plus the gap and the stroke, and it starts at the top of
    // the display rather than above it.
    val ringHalfWidthPx = (if (cutout.isEmpty) metrics.widthPx / 2f else cutout.widthPx / 2f) +
        gapPx + strokePx
    val ringHeightPx = cutoutBottomPx + gapPx + strokePx
    // The pill hangs off the cutout's bottom edge. Position moves it down from there, never up, so
    // it cannot climb over the camera.
    val pillTopPx = (cutoutBottomPx + offsetYDp * density).coerceAtLeast(cutoutBottomPx.toFloat())
    val boxWidthPx = maxOf(ringHalfWidthPx * 2f, metrics.widthPx.toFloat())
    val boxHeightPx = pillTopPx + metrics.heightPx
    Box(modifier = modifier.size((boxWidthPx / density).dp, (boxHeightPx / density).dp)) {
        if (haloPercent != null && cutoutBottomPx > 0) {
            ChargingHalo(
                percent = haloPercent,
                cornerPx = ringHeightPx / 2f,
                modifier = Modifier
                    .size((ringHalfWidthPx * 2f / density).dp, (ringHeightPx / density).dp)
                    .align(Alignment.TopCenter),
            )
        }
        MiniCapsule(
            activity = activity,
            settings = settings,
            look = look,
            now = now,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(y = (pillTopPx / density).dp),
        )
    }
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
private fun Modifier.capsuleGestures(
    onHold: () -> Unit = {},
    onMove: (Float) -> Unit = {},
    onMoveEnd: () -> Unit = {},
    onGesture: (CapsuleGesture) -> Unit,
): Modifier =
    this
        // A hold that turns into a drag moves the island, so this runs ahead of the tap detector and
        // takes the touch the moment the hold lands. That is what stops the long-press action from
        // firing when the finger was really starting a move, and the swipe detectors never see the
        // drag either, because the changes are consumed here.
        .pointerInput(Unit) {
            val holdMs = viewConfiguration.longPressTimeoutMillis
            val slop = viewConfiguration.touchSlop
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val startX = down.position.x
                val startY = down.position.y
                var lastY = startY
                var moved = false
                var early = false
                var cancelled = false
                // Before the hold lands this is a tap or a swipe: leave it to the detectors below.
                withTimeoutOrNull(holdMs) {
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == down.id }
                        if (change == null) {
                            early = true
                            break
                        }
                        if (!change.pressed) {
                            early = true
                            break
                        }
                        if (kotlin.math.abs(change.position.x - startX) > slop ||
                            kotlin.math.abs(change.position.y - startY) > slop
                        ) {
                            early = true
                            break
                        }
                        lastY = change.position.y
                    }
                }
                if (early) return@awaitEachGesture
                onHold()
                while (true) {
                    // The Initial pass runs from the outside in, so taking the touch here is what
                    // keeps the tap and swipe detectors below from acting on the same finger.
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val change = event.changes.firstOrNull { it.id == down.id }
                    if (change == null) {
                        cancelled = true
                        break
                    }
                    val dy = change.position.y - lastY
                    lastY = change.position.y
                    if (!moved &&
                        (kotlin.math.abs(change.position.x - startX) > slop ||
                            kotlin.math.abs(change.position.y - startY) > slop)
                    ) {
                        moved = true
                    }
                    change.consume()
                    if (!change.pressed) break
                    if (moved) onMove(dy)
                }
                // Held and let go without moving is still the long press it always was.
                if (moved) onMoveEnd() else if (!cancelled) onGesture(CapsuleGesture.LongPress)
            }
        }
        .pointerInput(Unit) {
            detectTapGestures(
                onTap = { onGesture(CapsuleGesture.Tap) },
                onDoubleTap = { onGesture(CapsuleGesture.DoubleTap) },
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

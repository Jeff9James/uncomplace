package app.uncomplace.capsule

import kotlin.math.abs
import kotlin.math.hypot

/** The gestures a capsule answers to. */
enum class CapsuleGesture(val id: String, val label: String) {
    Tap("tap", "Tap"),
    DoubleTap("double", "Double tap"),
    LongPress("long", "Long press"),
    SwipeLeft("left", "Swipe left"),
    SwipeRight("right", "Swipe right"),
    SwipeUp("up", "Swipe up"),
    SwipeDown("down", "Swipe down"),
    ;

    companion object {
        fun fromId(id: String?): CapsuleGesture? = entries.firstOrNull { it.id == id }
    }
}

/**
 * What a gesture can run. [needs] names the permission or system capability the action leans on,
 * so settings can say why an action is not available instead of failing silently when it is used.
 */
enum class CapsuleAction(
    val id: String,
    val label: String,
    val needs: CapsuleActionNeed = CapsuleActionNeed.Nothing,
) {
    Nothing("nothing", "Nothing", CapsuleActionNeed.Nothing),
    Expand("expand", "Open the capsule", CapsuleActionNeed.Nothing),
    OpenMenu("menu", "Open the notch menu", CapsuleActionNeed.Nothing),
    PlayPause("play", "Play or pause", CapsuleActionNeed.Nothing),
    Next("next", "Next track", CapsuleActionNeed.Nothing),
    Previous("previous", "Previous track", CapsuleActionNeed.Nothing),
    Stop("stop", "Stop playing", CapsuleActionNeed.Nothing),
    FastForward("ffwd", "Forward", CapsuleActionNeed.Nothing),
    Rewind("rewind", "Rewind", CapsuleActionNeed.Nothing),
    Flashlight("torch", "Flashlight", CapsuleActionNeed.Nothing),
    /** Row H6: the front camera, shown mirrored, opened from the capsule. */
    Mirror("mirror", "Quick mirror", CapsuleActionNeed.Camera),
    VolumeUp("volup", "Volume up", CapsuleActionNeed.Nothing),
    VolumeDown("voldown", "Volume down", CapsuleActionNeed.Nothing),
    BrightnessUp("brup", "Brightness up", CapsuleActionNeed.WriteSettings),
    BrightnessDown("brdown", "Brightness down", CapsuleActionNeed.WriteSettings),
    OpenNotifications("shade", "Open the notification shade", CapsuleActionNeed.Accessibility),
    Screenshot("shot", "Take a screenshot", CapsuleActionNeed.Accessibility),
    LockScreen("lock", "Lock the screen", CapsuleActionNeed.Accessibility),
    /**
     * One action, two paths: a contact or number kept in settings dials straight away, and with
     * nothing kept the capsule's own keypad opens for a typed number. The id stays "dial" so a
     * gesture already mapped to the old dialer still means the same thing.
     */
    Call("dial", "Call", CapsuleActionNeed.Nothing),
    Back("back", "Back", CapsuleActionNeed.Accessibility),
    Home("home", "Home", CapsuleActionNeed.Nothing),
    Recents("recents", "Recent apps", CapsuleActionNeed.Accessibility),
    OpenApp("app", "Open an app", CapsuleActionNeed.Nothing),
    OpenWebsite("url", "Open a website", CapsuleActionNeed.Nothing),
    RotateToggle("rotate", "Auto-rotate on or off", CapsuleActionNeed.WriteSettings),
    DndToggle("dnd", "Do Not Disturb on or off", CapsuleActionNeed.NotificationPolicy),
    QuickSettings("qs", "Open quick settings", CapsuleActionNeed.Accessibility),
    ScrollDown("scrolldown", "Scroll down", CapsuleActionNeed.Accessibility),
    ScrollUp("scrollup", "Scroll up", CapsuleActionNeed.Accessibility),
    ;

    companion object {
        fun fromId(id: String?): CapsuleAction = entries.firstOrNull { it.id == id } ?: Nothing

        /** What a gesture does before anyone changes it. */
        fun defaultFor(gesture: CapsuleGesture): CapsuleAction = when (gesture) {
            CapsuleGesture.Tap -> Expand
            CapsuleGesture.DoubleTap -> PlayPause
            CapsuleGesture.LongPress -> Flashlight
            CapsuleGesture.SwipeLeft -> Next
            CapsuleGesture.SwipeRight -> Previous
            CapsuleGesture.SwipeUp -> BrightnessUp
            // Swiping down from the cutout pulls the menu down, which is what the notch apps do
            // with that gesture; brightness down moves to the list for anyone who wants it back.
            CapsuleGesture.SwipeDown -> OpenMenu
        }
    }
}

enum class CapsuleActionNeed(val label: String) {
    Nothing(""),
    Camera("Needs the camera permission"),
    WriteSettings("Needs the modify system settings permission"),
    Accessibility("Needs an accessibility service"),
    DeviceAdmin("Needs device admin"),
    NotificationPolicy("Needs notification policy access"),
}

/**
 * One touch, read once, decided in one place. Pure on purpose: the gesture rules are the part of
 * the capsule that is easiest to get subtly wrong, so they are tested without a device.
 */
object CapsuleGestures {

    /** Long press is 400 ms: Android's own default, and what the two apps this copies use. */
    const val LONG_PRESS_MS = 400L

    /** Two taps closer together than this are one double tap. */
    const val DOUBLE_TAP_MS = 280L

    /**
     * The gesture a drag of [dx], [dy] over [durationMs] is, with [slopPx] as the distance that
     * separates a tap from a swipe.
     */
    fun classify(dx: Float, dy: Float, durationMs: Long, slopPx: Float): CapsuleGesture {
        val distance = hypot(dx, dy)
        if (distance >= slopPx) {
            return if (abs(dx) >= abs(dy)) {
                if (dx < 0) CapsuleGesture.SwipeLeft else CapsuleGesture.SwipeRight
            } else {
                if (dy < 0) CapsuleGesture.SwipeUp else CapsuleGesture.SwipeDown
            }
        }
        return if (durationMs >= LONG_PRESS_MS) CapsuleGesture.LongPress else CapsuleGesture.Tap
    }

    /** Whether a second tap that landed [gapMs] after the first is a double tap. */
    fun isDoubleTap(gapMs: Long): Boolean = gapMs in 0..DOUBLE_TAP_MS
}

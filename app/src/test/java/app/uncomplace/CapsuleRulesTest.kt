package app.uncomplace

import app.uncomplace.capsule.CapsuleAction
import app.uncomplace.capsule.CapsuleAppRule
import app.uncomplace.capsule.CapsuleGesture
import app.uncomplace.capsule.CapsuleRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Per-app rules: the resolution that decides what a gesture does and whether the capsule shows. */
class CapsuleRulesTest {

    @Test
    fun `an app with no rule falls through to the global action`() {
        assertEquals(
            CapsuleAction.Flashlight,
            CapsuleRules.actionFor(CapsuleGesture.LongPress, null, CapsuleAction.Flashlight),
        )
    }

    @Test
    fun `an app's own action wins over the global one`() {
        val rule = CapsuleAppRule(
            packageName = "com.example.reader",
            gestures = mapOf(CapsuleGesture.Tap to CapsuleAction.PlayPause),
        )
        assertEquals(
            CapsuleAction.PlayPause,
            CapsuleRules.actionFor(CapsuleGesture.Tap, rule, CapsuleAction.Expand),
        )
    }

    @Test
    fun `a gesture the app did not set still uses the global action`() {
        val rule = CapsuleAppRule(
            packageName = "com.example.reader",
            gestures = mapOf(CapsuleGesture.Tap to CapsuleAction.PlayPause),
        )
        assertEquals(
            CapsuleAction.Next,
            CapsuleRules.actionFor(CapsuleGesture.SwipeLeft, rule, CapsuleAction.Next),
        )
    }

    @Test
    fun `an app with no rule is not hidden`() {
        assertTrue(CapsuleRules.visible(null))
    }

    @Test
    fun `a hidden app hides the capsule even when an action is set`() {
        val rule = CapsuleAppRule(
            packageName = "com.example.game",
            hidden = true,
            gestures = mapOf(CapsuleGesture.Tap to CapsuleAction.Expand),
        )
        assertFalse(CapsuleRules.visible(rule))
    }

    @Test
    fun `a foreground event inside the window is believed`() {
        val now = 1_000_000_000L
        assertTrue(CapsuleRules.isFresh(now - 60_000L, now))
    }

    @Test
    fun `a foreground event older than the window is not believed`() {
        val now = 100_000_000_000L
        val stale = now - CapsuleRules.FOREGROUND_WINDOW_MS - 1L
        assertFalse(CapsuleRules.isFresh(stale, now))
    }

    @Test
    fun `an event with no time is not believed`() {
        assertFalse(CapsuleRules.isFresh(0L, 1_000_000L))
    }
}

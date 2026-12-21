package app.uncomplace

import app.uncomplace.capsule.CapsuleAction
import app.uncomplace.capsule.CapsuleActionNeed
import app.uncomplace.capsule.CapsuleGesture
import app.uncomplace.capsule.CapsuleSystem
import app.uncomplace.capsule.CapsuleTargets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parts of the six new actions that are pure: a link as a browser needs it, a number as the
 * dialer needs it, the rotation flip, and the gesture map knowing every action it can be given.
 * No device, no Android.
 */
class CapsuleActionTest {

    @Test
    fun `a link without a scheme gets https`() {
        assertEquals("https://example.com", CapsuleTargets.normaliseUrl("example.com"))
        assertEquals("https://example.com/a/b", CapsuleTargets.normaliseUrl("example.com/a/b"))
    }

    @Test
    fun `a link with a scheme keeps it, and is trimmed`() {
        assertEquals("http://example.com", CapsuleTargets.normaliseUrl("  http://example.com  "))
        assertEquals("https://a.example/x?y=1", CapsuleTargets.normaliseUrl("https://a.example/x?y=1"))
    }

    @Test
    fun `what a browser cannot open is nothing`() {
        assertNull(CapsuleTargets.normaliseUrl(""))
        assertNull(CapsuleTargets.normaliseUrl("   "))
        assertNull(CapsuleTargets.normaliseUrl("not a url"))
        assertNull(CapsuleTargets.normaliseUrl("example"))
    }

    @Test
    fun `a number keeps its digits and one plus`() {
        assertEquals("+919819552985", CapsuleTargets.cleanNumber("+91 98195 52985"))
        assertEquals("9819552985", CapsuleTargets.cleanNumber("(981) 955-2985"))
        assertNull(CapsuleTargets.cleanNumber(""))
        assertNull(CapsuleTargets.cleanNumber("12"))
    }

    @Test
    fun `the rotation flip is a flip`() {
        assertEquals(0, CapsuleSystem.nextRotation(1))
        assertEquals(1, CapsuleSystem.nextRotation(0))
        assertEquals(1, CapsuleSystem.nextRotation(7))
    }

    @Test
    fun `every action that takes a target says so, and the six rows are all there`() {
        val ids = CapsuleAction.entries.map { it.id }
        listOf("back", "home", "recents", "lock", "app", "dial", "url", "rotate", "dnd", "qs", "scrolldown", "scrollup")
            .forEach { assertTrue("$it is missing", ids.contains(it)) }
        // The two the platform will not give a third-party app stay refused, not quietly mapped.
        assertEquals(CapsuleActionNeed.Accessibility, CapsuleAction.OpenNotifications.needs)
        assertEquals(CapsuleActionNeed.Accessibility, CapsuleAction.Screenshot.needs)
        // Every action a gesture can be given round-trips through its id.
        CapsuleAction.entries.forEach { assertEquals(it, CapsuleAction.fromId(it.id)) }
        CapsuleGesture.entries.forEach { assertFalse(it.id.isBlank()) }
    }
}

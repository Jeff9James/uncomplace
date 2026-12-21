package app.uncomplace

import app.uncomplace.capsule.CapsuleActivities
import app.uncomplace.capsule.CapsuleActivity
import app.uncomplace.capsule.CapsuleClock
import app.uncomplace.capsule.CapsuleGeometry
import app.uncomplace.capsule.CapsuleGesture
import app.uncomplace.capsule.CapsuleGestures
import app.uncomplace.capsule.CapsuleShape
import app.uncomplace.capsule.CapsuleSize
import app.uncomplace.capsule.NotificationReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.roundToInt

/** The capsule's own maths, without a device. */
class CapsuleTest {

    @Test
    fun `round shape is square before the size scale`() {
        val (width, height) = CapsuleGeometry.collapsedBase(CapsuleShape.Round)
        assertEquals(width, height, 0.001f)
    }

    @Test
    fun `collapsed capsule sits under the cutout and centred`() {
        val metrics = CapsuleGeometry.collapsed(
            density = 2.75f,
            shape = CapsuleShape.Pill,
            size = CapsuleSize.Medium,
            screenWidthPx = 1080,
            cutoutTopPx = 96,
            offsetXDp = 0,
            offsetYDp = 6,
        )
        assertEquals(540, metrics.centerXPx)
        assertEquals((96 + 6 * 2.75f).roundToInt(), metrics.topPx)
        assertEquals((116 * 2.75f).roundToInt(), metrics.widthPx)
        assertEquals((30 * 2.75f).roundToInt(), metrics.heightPx)
        // A pill's corner radius is half its height, so the ends are true semicircles.
        assertEquals(metrics.heightPx / 2, metrics.cornerPx)
    }

    @Test
    fun `a negative offset never puts the capsule above the screen`() {
        val metrics = CapsuleGeometry.collapsed(
            density = 3f,
            shape = CapsuleShape.Pill,
            size = CapsuleSize.Small,
            screenWidthPx = 1080,
            cutoutTopPx = 0,
            offsetXDp = 0,
            offsetYDp = -40,
        )
        assertEquals(0, metrics.topPx)
    }

    @Test
    fun `expanded card never reaches the screen edge`() {
        val metrics = CapsuleGeometry.expanded(
            density = 3f,
            screenWidthPx = 720,
            cutoutTopPx = 0,
            offsetXDp = 0,
            offsetYDp = 0,
        )
        assertTrue(metrics.widthPx <= 720 - 2 * (CapsuleGeometry.SCREEN_MARGIN_DP * 3).roundToInt())
    }

    @Test
    fun `a short still touch is a tap`() {
        assertEquals(
            CapsuleGesture.Tap,
            CapsuleGestures.classify(dx = 2f, dy = 1f, durationMs = 80L, slopPx = 24f),
        )
    }

    @Test
    fun `a still touch held past the long press threshold is a long press`() {
        assertEquals(
            CapsuleGesture.LongPress,
            CapsuleGestures.classify(dx = 1f, dy = 0f, durationMs = 600L, slopPx = 24f),
        )
    }

    @Test
    fun `the dominant axis decides the swipe`() {
        assertEquals(
            CapsuleGesture.SwipeLeft,
            CapsuleGestures.classify(dx = -90f, dy = 12f, durationMs = 160L, slopPx = 24f),
        )
        assertEquals(
            CapsuleGesture.SwipeDown,
            CapsuleGestures.classify(dx = 10f, dy = 80f, durationMs = 160L, slopPx = 24f),
        )
    }

    @Test
    fun `two taps inside the window are a double tap`() {
        assertTrue(CapsuleGestures.isDoubleTap(120L))
        assertTrue(!CapsuleGestures.isDoubleTap(900L))
    }

    @Test
    fun `the highest ranked activity wins`() {
        val music = CapsuleActivity.Music("Song", "Artist", true, "app.music")
        val call = CapsuleActivity.Call("Phone", "Sam", "Incoming", "app.phone")
        val charging = CapsuleActivity.Charging(80, true)
        assertEquals(call, CapsuleActivities.top(listOf(charging, music, call)))
        assertEquals(music, CapsuleActivities.top(listOf(charging, music)))
        assertNull(CapsuleActivities.top(emptyList()))
    }

    @Test
    fun `an update replaces the activity with the same key`() {
        val first = CapsuleActivity.Download("file", 10, 100, "app.browser", "key-1")
        val second = first.copy(progress = 60)
        val list = CapsuleActivities.upsert(listOf(first), second)
        assertEquals(1, list.size)
        assertEquals(60, (list.first() as CapsuleActivity.Download).progress)
    }

    @Test
    fun `a progress notification is a download only when it has a real maximum`() {
        assertEquals(50, NotificationReading.downloadPercent(5, 10, false))
        assertNull(NotificationReading.downloadPercent(5, 0, false))
        assertNull(NotificationReading.downloadPercent(5, 10, true))
        assertNull(NotificationReading.downloadPercent(-1, 10, false))
    }

    @Test
    fun `timer text grows an hour field only when there is an hour`() {
        assertEquals("0:09", CapsuleClock.text(9_000))
        assertEquals("1:00", CapsuleClock.text(60_000))
        assertEquals("1:01:01", CapsuleClock.text(3_661_000))
    }

    @Test
    fun `a countdown counts down and a stopwatch counts up`() {
        val countdown = CapsuleActivity.Timer("Tea", 10_000, false, 0, "app.clock")
        assertEquals(4_000, countdown.remainingMillis(6_000))
        assertEquals(0, countdown.remainingMillis(11_000))
        val stopwatch = CapsuleActivity.Timer("Lap", 0, true, 5_000, "app.clock")
        assertEquals(3_000, stopwatch.elapsedMillis(8_000))
    }
}

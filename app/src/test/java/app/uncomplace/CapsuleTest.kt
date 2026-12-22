package app.uncomplace

import app.uncomplace.capsule.CapsuleActivities
import app.uncomplace.capsule.CapsuleActivity
import app.uncomplace.capsule.CapsuleClock
import app.uncomplace.capsule.CapsuleCutout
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
    fun `the closed capsule is the cutout plus a hair, directly beneath it`() {
        // A punch-hole 80 px wide and 66 px tall, 96 px from the top of the display.
        val cutout = CapsuleCutout(left = 500, top = 96, right = 580, bottom = 162)
        val metrics = CapsuleGeometry.collapsed(
            density = 2.75f,
            shape = CapsuleShape.Pill,
            size = CapsuleSize.Medium,
            screenWidthPx = 1080,
            cutout = cutout,
            offsetXDp = 0,
            offsetYDp = 0,
        )
        // Position 0: its top edge is the cutout's bottom edge plus the small gap, not the top of
        // the screen and not a status-bar guess.
        val gap = (CapsuleGeometry.CLOSED_GAP_DP * 2.75f).roundToInt()
        assertEquals(162 + gap, metrics.topPx)
        assertEquals(540, metrics.centerXPx)
        // Barely bigger than the camera: the cutout plus the margin on each side.
        val marginX = (CapsuleGeometry.CLOSED_MARGIN_X_DP * 2.75f).roundToInt()
        val marginY = (CapsuleGeometry.CLOSED_MARGIN_Y_DP * 2.75f).roundToInt()
        assertEquals(80 + 2 * marginX, metrics.widthPx)
        assertEquals(66 + 2 * marginY, metrics.heightPx)
        // A pill's corner radius is half its height, so the ends are true semicircles.
        assertEquals(metrics.heightPx / 2, metrics.cornerPx)
    }

    @Test
    fun `a shape smaller than the cutout grows to cover it`() {
        val cutout = CapsuleCutout(left = 0, top = 40, right = 200, bottom = 160)
        val metrics = CapsuleGeometry.collapsed(
            density = 1f,
            shape = CapsuleShape.Round,
            size = CapsuleSize.Small,
            screenWidthPx = 1080,
            cutout = cutout,
            offsetXDp = 0,
            offsetYDp = 0,
        )
        assertTrue(metrics.widthPx >= 200)
        assertTrue(metrics.heightPx >= 120)
    }

    @Test
    fun `the notch bar is the cutout's width and sits under it`() {
        val cutout = CapsuleCutout(left = 440, top = 30, right = 640, bottom = 110)
        val metrics = CapsuleGeometry.collapsed(
            density = 1f,
            shape = CapsuleShape.Notch,
            size = CapsuleSize.Medium,
            screenWidthPx = 1080,
            cutout = cutout,
            offsetXDp = 0,
            offsetYDp = 0,
        )
        assertEquals(200 + 2 * CapsuleGeometry.CLOSED_MARGIN_X_DP.roundToInt(), metrics.widthPx)
        assertEquals(110 + CapsuleGeometry.CLOSED_GAP_DP.roundToInt(), metrics.topPx)
    }

    @Test
    fun `position moves the capsule from the cutout, not from zero`() {
        val cutout = CapsuleCutout(left = 0, top = 100, right = 80, bottom = 160)
        val metrics = CapsuleGeometry.collapsed(
            density = 2f,
            shape = CapsuleShape.Pill,
            size = CapsuleSize.Medium,
            screenWidthPx = 1080,
            cutout = cutout,
            offsetXDp = 0,
            offsetYDp = 6,
        )
        assertEquals(
            (160 + CapsuleGeometry.CLOSED_GAP_DP * 2f + 6 * 2f).roundToInt(),
            metrics.topPx,
        )
    }

    @Test
    fun `with no cutout the capsule keeps its own size and is centred`() {
        val metrics = CapsuleGeometry.collapsed(
            density = 2f,
            shape = CapsuleShape.Pill,
            size = CapsuleSize.Medium,
            screenWidthPx = 1080,
            cutout = CapsuleCutout(),
            offsetXDp = 0,
            offsetYDp = 0,
        )
        assertEquals((30 * 2f).roundToInt(), metrics.heightPx)
        assertEquals(540, metrics.centerXPx)
    }

    @Test
    fun `a negative offset never puts the capsule above the screen`() {
        val metrics = CapsuleGeometry.collapsed(
            density = 3f,
            shape = CapsuleShape.Pill,
            size = CapsuleSize.Small,
            screenWidthPx = 1080,
            cutout = CapsuleCutout(),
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
            cutout = CapsuleCutout(),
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

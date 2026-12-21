package app.uncomplace

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipe
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import app.uncomplace.ui.pie.HANDLE_TAG
import app.uncomplace.ui.pie.RING_TAG
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Where the handle actually is, and whether a finger that lands on it opens the ring.
 *
 * This runs on the emulator, not in a JVM harness, because the question is about layout on a
 * device: his report was that the handle is not at the edge and that the ring does not open. A
 * screenshot cannot answer either, and two identical screenshots prove nothing.
 *
 * The first test fails loudly when the handle is not within two dp of the edge, so "where is the
 * handle" becomes a fact in CI rather than something to squint at.
 */
@RunWith(AndroidJUnit4::class)
class HandleEdgeTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun theHandleIsAtTheEdge() {
        composeRule.waitForIdle()
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val handle = composeRule.onNodeWithTag(HANDLE_TAG).fetchSemanticsNode().boundsInRoot
        val density = composeRule.activity.resources.displayMetrics.density
        val tolerancePx = 2.dp.value * density

        val fromRight = root.right - handle.right
        val fromLeft = handle.left - root.left
        val nearest = minOf(fromRight, fromLeft)
        assertTrue(
            "the handle is $nearest px from the nearest edge; its bounds are $handle in a root of " +
                "$root. It has to sit on an edge: a handle floating inward is a handle a finger " +
                "misses.",
            nearest <= tolerancePx,
        )
    }

    /**
     * The same gesture, injected through the real input pipeline instead of Compose's test
     * harness.
     *
     * This is the question that decides whether the handle is usable on his phone: does a drag
     * that starts inside the target reach the handle, or does the home pager take it? An adb
     * swipe on the emulator paged the home screen, while a Compose-injected swipe on the mark
     * opened the ring, and the two differ only in how the events arrive. This sends MotionEvents
     * through UiAutomation, which is the same path adb uses, at the coordinates of the mark.
     */
    @Test
    fun aDragInjectedThroughTheInputSystemReachesTheHandle() {
        composeRule.waitForIdle()
        val handle = composeRule.onNodeWithTag(HANDLE_TAG).fetchSemanticsNode().boundsInRoot
        val start = Offset(handle.center.x, handle.center.y)
        val end = start - Offset(160.dp.value * composeRule.activity.resources.displayMetrics.density, 0f)
        swipeThroughInputSystem(start, end)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RING_TAG).assertExists()
    }

    private fun swipeThroughInputSystem(start: Offset, end: Offset) {
        val ui = androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().uiAutomation
        val downTime = android.os.SystemClock.uptimeMillis()
        var time = downTime
        ui.injectInputEvent(motion(downTime, time, android.view.MotionEvent.ACTION_DOWN, start), true)
        val steps = 24
        for (step in 1..steps) {
            time = downTime + step * 16L
            val fraction = step.toFloat() / steps
            val point = Offset(
                start.x + (end.x - start.x) * fraction,
                start.y + (end.y - start.y) * fraction,
            )
            ui.injectInputEvent(motion(downTime, time, android.view.MotionEvent.ACTION_MOVE, point), true)
        }
        ui.injectInputEvent(
            motion(downTime, time + 16L, android.view.MotionEvent.ACTION_UP, end),
            true,
        )
    }

    private fun motion(
        downTime: Long,
        eventTime: Long,
        action: Int,
        point: Offset,
    ): android.view.MotionEvent = android.view.MotionEvent.obtain(
        downTime,
        eventTime,
        action,
        point.x,
        point.y,
        0,
    )

    @Test
    fun aFingerThatLandsOnTheMarkOpensTheRing() {
        composeRule.waitForIdle()
        val root = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
        val handle = composeRule.onNodeWithTag(HANDLE_TAG).fetchSemanticsNode().boundsInRoot
        // The middle of the mark, wherever the layout has put it.
        val start = Offset(handle.center.x, handle.center.y)
        composeRule.onRoot().performTouchInput {
            swipe(start = start, end = start - Offset(160.dp.toPx(), 0f), durationMillis = 600)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag(RING_TAG).assertExists()

        // The evidence, from inside the same test that made the assertion: a screenshot taken by
        // adb can differ for reasons that have nothing to do with the ring, and it did.
        val image = composeRule.onRoot().captureToImage().asAndroidBitmap()
        val dir = composeRule.activity.getExternalFilesDir(null) ?: error("no external files dir")
        java.io.File(dir, "pie-open.png").outputStream().use {
            image.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it)
        }
        assertTrue(root.width > 0f)
    }
}

package app.uncomplace

import android.content.Context
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.ui.widgets.WidgetHoldHost
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * A hosted widget keeps the presses inside it, which is why the launcher's gesture lives in a view
 * above it instead of in Compose. These tests send real MotionEvents through that view with a
 * child that consumes touches, the way a widget does, and check the three things that matter:
 * a tap still reaches the widget, a hold opens the widget's menu, and a hold that moves is a drag.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetHoldHostTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aTapGoesToTheWidgetAndNotToTheLauncher() {
        val child = ConsumingChild(context)
        val host = host(child)
        var menu = 0
        host.onMenu = { menu++ }

        host.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, 10f))
        host.dispatchTouchEvent(event(MotionEvent.ACTION_UP, 10f))

        assertEquals(1, child.ups)
        assertEquals(0, menu)
    }

    @Test
    fun aHoldWithoutMovementOpensTheMenuAndCancelsTheWidget() {
        val child = ConsumingChild(context)
        val host = host(child)
        var lifted = false
        var menu = 0
        host.onLift = { lifted = true }
        host.onMenu = { menu++ }

        host.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, 10f))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(LONG_PRESS_MS))
        // A finger on a touchscreen always moves a little; the first event after the hold is what
        // the interceptor takes the gesture on, and two pixels is still a hold, not a drag.
        host.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, 12f))
        host.dispatchTouchEvent(event(MotionEvent.ACTION_UP, 12f))

        assertTrue(lifted)
        assertEquals(1, menu)
        // The widget never sees a click: the press became the launcher's menu, not its own tap.
        assertEquals(0, child.ups)
    }

    @Test
    fun aHoldThatMovesIsADragAndNotAMenu() {
        val child = ConsumingChild(context)
        val host = host(child)
        var dropped = 0f
        var menu = 0
        host.onDrop = { dy -> dropped = dy }
        host.onMenu = { menu++ }

        host.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, 10f))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(LONG_PRESS_MS))
        host.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, 210f))
        host.dispatchTouchEvent(event(MotionEvent.ACTION_UP, 210f))

        assertEquals(200f, dropped, 1f)
        assertEquals(0, menu)
    }

    @Test
    fun aSwipeBeforeTheTimeoutStaysWithTheWidget() {
        val child = ConsumingChild(context)
        val host = host(child)
        var lifted = false
        host.onLift = { lifted = true }

        host.dispatchTouchEvent(event(MotionEvent.ACTION_DOWN, 10f))
        host.dispatchTouchEvent(event(MotionEvent.ACTION_MOVE, 300f))
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(LONG_PRESS_MS))
        host.dispatchTouchEvent(event(MotionEvent.ACTION_UP, 300f))

        assertFalse(lifted)
        assertEquals(1, child.ups)
    }

    /**
     * The host lives in a real window, because that is where it lives on a phone: a view that has
     * never been attached does not receive a touch stream the way an attached one does.
     */
    private fun host(child: View): WidgetHoldHost {
        val activity = Robolectric.buildActivity(android.app.Activity::class.java).setup().get()
        return WidgetHoldHost(activity).apply {
            addView(child, FrameLayout.LayoutParams(320, 320))
            activity.setContentView(this)
            // A real layout pass, because a child with no bounds receives no touches.
            measure(
                View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(320, View.MeasureSpec.EXACTLY),
            )
            layout(0, 0, 320, 320)
        }
    }

    private fun event(action: Int, y: Float): MotionEvent {
        val now = SystemClock.uptimeMillis()
        return MotionEvent.obtain(now, now, action, 100f, y, 0)
    }

    /** A stand-in for a widget's view: it takes every touch, as a real widget can. */
    private class ConsumingChild(context: Context) : View(context) {
        var ups = 0
        var cancels = 0

        override fun onTouchEvent(event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_UP -> ups++
                MotionEvent.ACTION_CANCEL -> cancels++
            }
            return true
        }
    }

    private companion object {
        /** Past the platform's long-press timeout, whatever it is on this machine. */
        const val LONG_PRESS_MS = 900L
    }
}

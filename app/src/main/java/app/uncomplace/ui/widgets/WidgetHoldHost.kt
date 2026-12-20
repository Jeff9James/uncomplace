package app.uncomplace.ui.widgets

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * The layer between a hosted widget and the launcher's own gestures.
 *
 * A widget's view belongs to the widget's app, and it keeps the presses that land inside it. That
 * is right for the widget: its own buttons have to work. It is wrong for the launcher, which needs
 * the same press to mean "pick this widget up". This host resolves it the way a launcher does:
 * taps go through untouched, and only a press that has been held for the platform's long-press
 * timeout is taken away from the widget, at which point the launcher owns the rest of that gesture.
 *
 * The child is sent ACTION_CANCEL when the gesture is taken, so a widget cannot be left thinking a
 * press is still in progress. A hold that ends without moving asks for the widget's menu; a hold
 * that moves is a drag.
 */
class WidgetHoldHost(context: Context) : FrameLayout(context) {

    /** The press has been held long enough to belong to the launcher. */
    var onLift: (() -> Unit)? = null

    /** The finger has moved [dy] pixels since it went down. */
    var onMove: ((dy: Float) -> Unit)? = null

    /** The gesture ended after moving: this is the final distance. */
    var onDrop: ((dy: Float) -> Unit)? = null

    /** The gesture ended without moving: the widget's menu. */
    var onMenu: (() -> Unit)? = null

    private val longPressTimeout = ViewConfiguration.getLongPressTimeout().toLong()
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    // A handler rather than View.postDelayed: the hold has to run whether or not this view has
    // been attached to a window yet, and a view's own post queue waits for attachment.
    private val handler = Handler(Looper.getMainLooper())

    private var holding = false
    private var downY = 0f
    private var travelled = 0f

    private val lift = Runnable {
        holding = true
        onLift?.invoke()
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                holding = false
                travelled = 0f
                downY = ev.rawY
                handler.postDelayed(lift, longPressTimeout)
            }

            MotionEvent.ACTION_MOVE -> {
                // Moving before the timeout means this is a scroll or a tap that slipped, not a
                // hold, so the launcher keeps out of it.
                if (!holding && abs(ev.rawY - downY) > touchSlop) handler.removeCallbacks(lift)
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> handler.removeCallbacks(lift)
        }
        return holding
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        // Before the hold completes nothing here is ours: the widget keeps every tap.
        if (!holding) return false
        when (ev.actionMasked) {
            MotionEvent.ACTION_MOVE -> {
                // Distance is measured from where the finger went down, not summed event by
                // event: a move the widget still consumed cannot then be lost from the total.
                travelled = ev.rawY - downY
                onMove?.invoke(travelled)
            }

            MotionEvent.ACTION_UP -> {
                travelled = ev.rawY - downY
                if (abs(travelled) > touchSlop) onDrop?.invoke(travelled) else onMenu?.invoke()
                finish()
            }

            MotionEvent.ACTION_CANCEL -> {
                onDrop?.invoke(travelled)
                finish()
            }
        }
        return true
    }

    private fun finish() {
        holding = false
        travelled = 0f
        handler.removeCallbacks(lift)
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacks(lift)
        super.onDetachedFromWindow()
    }
}

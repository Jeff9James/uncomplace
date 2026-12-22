package app.uncomplace.filter

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import kotlin.math.abs
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * The black screen: a full-screen window over everything that swallows touches until it is
 * deliberately lifted, with the time and date on it and, when the config asks, the device lock in
 * front of the way out. It also owns the floating button, which is the one-tap way in.
 *
 * The way out is two gestures, as Screen Veil has it: a tap reveals the unlock line, and a swipe
 * up lifts the veil outright. The clock is drawn on a tap for a few seconds rather than
 * continuously, because a clock that never moves on an OLED panel is a burn-in mark.
 */
class VeilController(
    private val context: Context,
    private val windowManager: WindowManager,
    private val onVeilChanged: (Boolean) -> Unit,
) {

    private val handler = Handler(Looper.getMainLooper())
    private var veilView: FrameLayout? = null
    private var clockView: TextView? = null
    private var clockGroup: LinearLayout? = null
    private var unlockButton: TextView? = null
    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var timerEndsAt: Long? = null

    private val clockTick = object : Runnable {
        override fun run() {
            clockView?.text = TIME_FORMAT.format(Date())
            handler.postDelayed(this, CLOCK_TICK_MS)
        }
    }

    /** A peeked clock goes away again on its own; that is what keeps it off the pixels. */
    private val hideClock = Runnable { clockGroup?.visibility = View.GONE }

    private val sleepTimer = Runnable {
        timerEndsAt = null
        show(FilterStore.read(context).veil, dim = false)
    }

    val isShowing: Boolean get() = veilView != null

    fun show(veil: VeilConfig, dim: Boolean) {
        if (veilView != null) return
        val root = object : FrameLayout(context) {
            private var downY = 0f
            private var downX = 0f
            private var swiping = false

            override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
                when (event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        downY = event.rawY
                        downX = event.rawX
                        swiping = false
                    }

                    MotionEvent.ACTION_MOVE -> {
                        if (!veil.swipeToUnlock) return false
                        val rise = downY - event.rawY
                        val sideways = abs(event.rawX - downX)
                        if (rise > swipeDistance() && rise > sideways) {
                            swiping = true
                            return true
                        }
                    }

                    else -> Unit
                }
                return false
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (event.actionMasked == MotionEvent.ACTION_UP && swiping) {
                    swiping = false
                    leave(veil)
                }
                return true
            }
        }.apply {
            // Pure black on an OLED panel switches the pixels off; dim leaves a low glow so the
            // screen can still be glanced at.
            setBackgroundColor(if (dim) DIM_SCRIM else Color.BLACK)
            isClickable = true
            isFocusable = true
            // Back has nowhere to go while the veil is up, so it is swallowed rather than
            // reaching the app underneath.
            setOnKeyListener { _, _, _ -> true }
        }

        val column = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        if (veil.clock != VeilClock.OFF) {
            val clockGroup = LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                visibility = if (veil.clock == VeilClock.ALWAYS) View.VISIBLE else View.GONE
            }
            val clock = TextView(context).apply {
                setTextColor(if (dim) Color.WHITE else CLOCK_COLOR)
                setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 56f)
                text = TIME_FORMAT.format(Date())
            }
            clockView = clock
            clockGroup.addView(clock)
            clockGroup.addView(
                TextView(context).apply {
                    setTextColor(if (dim) Color.WHITE else DATE_COLOR)
                    setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 16f)
                    text = DATE_FORMAT.format(Date())
                },
            )
            this.clockGroup = clockGroup
            column.addView(clockGroup)
            if (veil.clock == VeilClock.ALWAYS) handler.postDelayed(clockTick, CLOCK_TICK_MS)
        }

        val unlock = TextView(context).apply {
            text = context.getString(app.uncomplace.R.string.filter_veil_tap)
            setTextColor(if (dim) Color.WHITE else CLOCK_COLOR)
            setTextSize(android.util.TypedValue.COMPLEX_UNIT_SP, 15f)
            setPadding(0, dp(28), 0, dp(28))
            visibility = View.GONE
            setOnClickListener { leave(veil) }
        }
        unlockButton = unlock
        column.addView(unlock)

        root.addView(
            column,
            FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER,
            ),
        )

        // The first touch only offers the way out and shows the clock for a moment; taking it is
        // a second, deliberate touch. That is what makes the veil safe in a pocket.
        root.setOnClickListener {
            unlock.visibility = View.VISIBLE
            if (veil.clock == VeilClock.TAP) peekClock()
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            if (dim) PixelFormat.TRANSLUCENT else PixelFormat.OPAQUE,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val added = runCatching { windowManager.addView(root, params) }.isSuccess
        if (!added) return
        veilView = root
        onVeilChanged(true)
    }

    fun hide() {
        veilView?.let { runCatching { windowManager.removeView(it) } }
        veilView = null
        clockView = null
        clockGroup = null
        unlockButton = null
        handler.removeCallbacks(clockTick)
        handler.removeCallbacks(hideClock)
        onVeilChanged(false)
    }

    /** Show the clock for a few seconds, then put those pixels back to black. */
    private fun peekClock() {
        val group = clockGroup ?: return
        group.visibility = View.VISIBLE
        clockView?.text = TIME_FORMAT.format(Date())
        handler.removeCallbacks(hideClock)
        handler.postDelayed(hideClock, CLOCK_PEEK_MS)
    }

    private fun swipeDistance(): Float = dp(SWIPE_DP).toFloat()

    private fun leave(veil: VeilConfig) {
        if (!veil.requireUnlock) {
            hide()
            return
        }
        // The lock is a screen of its own, so the veil comes down before it is shown; otherwise
        // the overlay would sit over the prompt asking for the way past it.
        hide()
        runCatching {
            context.startActivity(
                Intent(context, VeilUnlockActivity::class.java)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        }
    }

    /** The floating button: drag it out of the way, tap it to go dark. */
    fun showBubble(visible: Boolean) {
        if (!visible) {
            bubbleView?.let { runCatching { windowManager.removeView(it) } }
            bubbleView = null
            bubbleParams = null
            return
        }
        if (bubbleView != null) return

        val size = dp(44)
        val dot = View(context).apply {
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(BUBBLE_COLOR)
                setStroke(dp(2), BUBBLE_RING)
            }
        }
        val screen = screenSize()
        val remembered = BubbleStore.read(context)
        val (startX, startY) = BubbleSnap.restore(remembered, size, screen.first, screen.second)
        val params = WindowManager.LayoutParams(
            size,
            size,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = startX
            y = startY
        }

        var downX = 0f
        var downY = 0f
        var startX0 = 0
        var startY0 = 0
        var dragging = false

        dot.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX
                    downY = event.rawY
                    startX0 = params.x
                    startY0 = params.y
                    dragging = false
                    true
                }

                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - downX).toInt()
                    val dy = (event.rawY - downY).toInt()
                    if (abs(dx) > TOUCH_SLOP || abs(dy) > TOUCH_SLOP) dragging = true
                    params.x = startX0 + dx
                    params.y = startY0 + dy
                    runCatching { windowManager.updateViewLayout(dot, params) }
                    true
                }

                MotionEvent.ACTION_UP -> {
                    if (dragging) {
                        // A released button parks itself against the nearest side and stays
                        // there, so it is never left floating over the middle of the screen and
                        // never comes back half off it.
                        val screenNow = screenSize()
                        val (snappedX, snappedY) = BubbleSnap.snap(
                            x = params.x,
                            y = params.y,
                            size = size,
                            screenWidth = screenNow.first,
                            screenHeight = screenNow.second,
                        )
                        params.x = snappedX
                        params.y = snappedY
                        runCatching { windowManager.updateViewLayout(dot, params) }
                        BubbleStore.write(
                            context,
                            BubbleSnap.placement(
                                x = snappedX,
                                y = snappedY,
                                size = size,
                                screenWidth = screenNow.first,
                                screenHeight = screenNow.second,
                            ),
                        )
                    } else {
                        val veil = FilterStore.read(context).veil
                        if (isShowing) hide() else show(veil, dim = false)
                    }
                    true
                }

                else -> false
            }
        }

        val added = runCatching { windowManager.addView(dot, params) }.isSuccess
        if (!added) return
        bubbleView = dot
        bubbleParams = params
    }

    /** Minutes until the veil comes on by itself, counted from now. */
    fun startSleepTimer(minutes: Int) {
        cancelSleepTimer()
        if (minutes <= 0) return
        timerEndsAt = System.currentTimeMillis() + minutes * 60_000L
        handler.postDelayed(sleepTimer, minutes * 60_000L)
    }

    fun cancelSleepTimer() {
        handler.removeCallbacks(sleepTimer)
        timerEndsAt = null
    }

    fun sleepTimerEndsAt(): Long? = timerEndsAt

    fun release() {
        cancelSleepTimer()
        hide()
        showBubble(false)
    }

    /** The display the overlay is drawn on, for the button's snapping and its remembered spot. */
    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.currentWindowMetrics.bounds
            if (bounds.width() > 0 && bounds.height() > 0) {
                return bounds.width() to bounds.height()
            }
        }
        val metrics = context.resources.displayMetrics
        return metrics.widthPixels to metrics.heightPixels
    }

    private fun dp(value: Int): Int =
        (value * context.resources.displayMetrics.density).toInt().coerceAtLeast(1)

    private companion object {
        const val CLOCK_TICK_MS = 1000L
        const val CLOCK_PEEK_MS = 5000L
        const val SWIPE_DP = 96
        const val TOUCH_SLOP = 8
        const val DIM_SCRIM = 0xE6000000.toInt()
        const val CLOCK_COLOR = 0x66FFFFFF
        const val DATE_COLOR = 0x40FFFFFF
        const val BUBBLE_COLOR = 0xCC000000.toInt()
        const val BUBBLE_RING = 0x66FFFFFF
        val TIME_FORMAT = SimpleDateFormat("HH:mm", Locale.getDefault())
        val DATE_FORMAT = SimpleDateFormat("EEE d MMM", Locale.getDefault())
    }
}

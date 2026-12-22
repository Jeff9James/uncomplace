package app.uncomplace.filter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.view.View
import android.view.WindowManager

/**
 * The part of the screen a normal overlay cannot reach: the status bar, the notification shade,
 * the keyboard and the navigation bar.
 *
 * A window added as `TYPE_APPLICATION_OVERLAY` is drawn under the shade, so the shade stays at
 * full brightness whatever the filter does. The one window type that is drawn above it is an
 * accessibility overlay, and this app already holds an accessibility service for Flow. So when
 * the person asks for the shade to be dimmed as well, the same service paints the filter, and
 * the ordinary overlay stands down so the screen is not dimmed twice.
 */
object ShadeDim {

    /** The accessibility service, while it is connected and able to draw. */
    private var painter: Painter? = null

    /** True when the shade can be reached at all, which is what the settings row says. */
    val isAttached: Boolean get() = painter != null

    fun attach(next: Painter) {
        painter = next
    }

    fun detach(next: Painter) {
        if (painter === next) painter = null
    }

    /** Draws the filter at these values, or takes it down when [active] is false. */
    fun publish(active: Boolean, dimPercent: Int, tintColor: Int, tintAlpha: Int) {
        val target = painter ?: return
        if (active) target.paint(dimPercent, tintColor, tintAlpha) else target.clear()
    }

    fun clear() {
        painter?.clear()
    }

    interface Painter {
        fun paint(dimPercent: Int, tintColor: Int, tintAlpha: Int)
        fun clear()
    }
}

/**
 * The window the accessibility service draws for the filter: full screen, above the shade, and
 * never touched, so every press reaches the app underneath exactly as it would without it.
 */
class ShadeDimOverlay(private val context: Context) : ShadeDim.Painter {

    private val windowManager: WindowManager = context.getSystemService(WindowManager::class.java)
    private var view: View? = null
    private var params: WindowManager.LayoutParams? = null
    private var dim = 0
    private var color = Color.BLACK
    private var tint = 0

    fun attach() {
        ShadeDim.attach(this)
    }

    fun detach() {
        clear()
        ShadeDim.detach(this)
    }

    override fun paint(dimPercent: Int, tintColor: Int, tintAlpha: Int) {
        dim = (dimPercent.coerceIn(0, 100) / 100.0 * 255.0).toInt()
        color = tintColor
        tint = tintAlpha.coerceIn(0, 255)
        if (view == null) add()
        view?.invalidate()
    }

    override fun clear() {
        view?.let { runCatching { windowManager.removeView(it) } }
        view = null
        params = null
    }

    private fun add() {
        val drawn = object : View(context) {
            override fun onDraw(canvas: Canvas) {
                if (dim > 0) canvas.drawColor(Color.argb(dim, 0, 0, 0))
                if (tint > 0) {
                    canvas.drawColor(
                        Color.argb(
                            tint,
                            Color.red(color),
                            Color.green(color),
                            Color.blue(color),
                        ),
                    )
                }
            }
        }
        val layout = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
            PixelFormat.TRANSLUCENT,
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val added = runCatching { windowManager.addView(drawn, layout) }.isSuccess
        if (!added) return
        view = drawn
        params = layout
    }
}

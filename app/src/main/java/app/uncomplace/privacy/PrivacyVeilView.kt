package app.uncomplace.privacy

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Shader
import android.view.View

/**
 * The stripes themselves.
 *
 * They are a tiled bitmap rather than a loop of drawn rectangles: the window covers the whole
 * screen and a per-frame loop of a few thousand lines is a cost the phone pays for as long as the
 * veil is up. One tile, repeated by the shader, is the same picture for a fixed cost.
 */
class PrivacyVeilView(context: Context) : View(context) {

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private var config = PrivacyVeilConfig()

    init {
        // Nothing here is interactive: the window is not touchable, and this says so again for
        // anything that asks the view rather than the window.
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun render(next: PrivacyVeilConfig) {
        config = next
        rebuildShader()
        invalidate()
    }

    private fun rebuildShader() {
        val density = resources.displayMetrics.density
        val pitch = (config.pitchDp * density).coerceAtLeast(2f).toInt()
        val black = (pitch * config.opacity).coerceIn(0f, pitch.toFloat()).toInt()
        if (pitch <= 0) return
        val tile = Bitmap.createBitmap(1, pitch, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(tile)
        canvas.drawColor(Color.TRANSPARENT)
        if (black > 0) {
            canvas.drawRect(0f, 0f, 1f, black.toFloat(), Paint().apply { color = Color.BLACK })
        }
        paint.shader = BitmapShader(tile, Shader.TileMode.REPEAT, Shader.TileMode.REPEAT)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        rebuildShader()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (paint.shader == null) return
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    }
}

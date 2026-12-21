package app.uncomplace.filter

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.view.View

/**
 * The dimming layer itself. It draws the config's layers straight onto the window, which is
 * translucent, so the app underneath keeps running and stays visible through it.
 */
class FilterOverlayView(context: Context) : View(context) {

    private var layers: List<OverlayLayer> = emptyList()

    fun render(config: FilterConfig) {
        layers = ColorTemperature.layers(config)
        invalidate()
    }

    /** The alphas actually on screen, for the settings page and the tests. */
    fun renderedLayers(): List<OverlayLayer> = layers

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        layers.forEach { layer ->
            canvas.drawColor(
                Color.argb(
                    layer.alpha,
                    Color.red(layer.color),
                    Color.green(layer.color),
                    Color.blue(layer.color),
                ),
            )
        }
    }
}

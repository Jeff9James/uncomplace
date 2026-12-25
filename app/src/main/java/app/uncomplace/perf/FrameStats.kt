package app.uncomplace.perf

import android.view.Choreographer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * Rolling frame timing for the home screen. Samples every frame the display actually draws and
 * keeps the last [WINDOW] frame intervals, so the number on the Perf sheet is the recent past,
 * not the whole session.
 */
class FrameStats {

    var frames: Long = 0L
        private set
    var jankyFrames: Long = 0L
        private set
    var lastFrameMs: Double = 0.0
        private set
    var averageFrameMs: Double by mutableStateOf(0.0)
        private set
    var p95FrameMs: Double by mutableStateOf(0.0)
        private set
    var jankPercent: Double by mutableStateOf(0.0)
        private set
    var refreshHz: Int = 60
        private set

    /**
     * The recent frame times in milliseconds, oldest first, for anything that draws them. The
     * plot on the instrument panel is this: the launcher's own measured frames, not a decorative
     * waveform.
     */
    var recentFrameMs: List<Double> by mutableStateOf(emptyList())
        private set

    /**
     * Samples for a preview or a test, which have no Choreographer to measure. The panel draws the
     * same bands from them that it draws from real frames, so the proof shows the real thing.
     */
    fun seedSamples(samples: List<Double>) {
        recentFrameMs = samples
    }

    private val window = LongArray(WINDOW)
    private var windowCount = 0
    private var windowIndex = 0
    private var lastFrameNanos = 0L
    private var running = false

    private val callback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            if (lastFrameNanos != 0L) {
                val deltaNanos = frameTimeNanos - lastFrameNanos
                val deltaMs = deltaNanos / 1_000_000.0
                lastFrameMs = deltaMs
                frames++
                if (deltaMs > 1000.0 / refreshHz * JANK_FACTOR) jankyFrames++
                window[windowIndex] = deltaNanos
                windowIndex = (windowIndex + 1) % WINDOW
                if (windowCount < WINDOW) windowCount++
                publish()
            }
            lastFrameNanos = frameTimeNanos
            if (running) Choreographer.getInstance().postFrameCallback(this)
        }
    }

    fun start(refreshRateHz: Float) {
        if (running) return
        refreshHz = if (refreshRateHz > 1f) refreshRateHz.toInt() else 60
        running = true
        lastFrameNanos = 0L
        Choreographer.getInstance().postFrameCallback(callback)
    }

    fun stop() {
        running = false
        Choreographer.getInstance().removeFrameCallback(callback)
    }

    fun reset() {
        frames = 0L
        jankyFrames = 0L
        windowCount = 0
        windowIndex = 0
        averageFrameMs = 0.0
        p95FrameMs = 0.0
        jankPercent = 0.0
    }

    private fun publish() {
        if (windowCount == 0) return
        val copy = LongArray(windowCount) { window[it] }
        copy.sort()
        var total = 0L
        for (value in copy) total += value
        averageFrameMs = total.toDouble() / copy.size / 1_000_000.0
        p95FrameMs = copy[((copy.size - 1) * 0.95).toInt()] / 1_000_000.0
        jankPercent = if (frames == 0L) 0.0 else jankyFrames * 100.0 / frames
        recentFrameMs = List(windowCount) { index ->
            val slot = (windowIndex - windowCount + index + WINDOW) % WINDOW
            window[slot] / 1_000_000.0
        }
    }

    private companion object {
        const val WINDOW = 180
        const val JANK_FACTOR = 1.5
    }
}

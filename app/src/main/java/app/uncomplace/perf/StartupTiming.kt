package app.uncomplace.perf

import android.os.Process
import android.os.SystemClock
import android.view.View

/**
 * Cold start, measured the way the user feels it: from the moment the process started to the
 * first frame the home screen actually drew.
 */
object StartupTiming {

    var processStartUptimeMs: Long = 0L
        private set
    var firstFrameMs: Double = -1.0
        private set

    fun markProcessStart() {
        processStartUptimeMs = runCatching { Process.getStartUptimeMillis() }
            .getOrDefault(SystemClock.uptimeMillis())
    }

    /** Call once the home screen's root view exists. */
    fun awaitFirstFrame(view: View) {
        if (firstFrameMs >= 0.0) return
        view.viewTreeObserver.addOnDrawListener(object : android.view.ViewTreeObserver.OnDrawListener {
            override fun onDraw() {
                if (firstFrameMs >= 0.0) return
                firstFrameMs = (SystemClock.uptimeMillis() - processStartUptimeMs).toDouble()
                view.post { view.viewTreeObserver.removeOnDrawListener(this) }
            }
        })
    }
}

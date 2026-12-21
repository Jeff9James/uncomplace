package app.uncomplace.capsule.eq

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.Visualizer

/**
 * The live waveform behind the equalizer.
 *
 * It reads session 0, the phone's whole output mix, because that is the only session a third-party
 * app can attach to: the session id of another app's player is not exposed to anyone. Session 0
 * needs MODIFY_AUDIO_SETTINGS, and the capture needs RECORD_AUDIO, so both are asked for on the
 * settings page and neither is taken at install. Without them the display stays idle and says why
 * rather than drawing a made-up animation.
 */
class VisualizerFeed(private val onBands: (FloatArray) -> Unit) {

    private var visualizer: Visualizer? = null

    private val listener = object : Visualizer.OnDataCaptureListener {
        override fun onWaveFormDataCapture(
            visualizer: Visualizer?,
            waveform: ByteArray?,
            samplingRate: Int,
        ) {
            if (waveform != null && waveform.isNotEmpty()) onBands(EqualizerLevels.bands(waveform))
        }

        override fun onFftDataCapture(
            visualizer: Visualizer?,
            fft: ByteArray?,
            samplingRate: Int,
        ) = Unit
    }

    /** Open the feed. Null when it is running, otherwise the reason it is not. */
    fun start(): String? {
        if (visualizer != null) return null
        val range = runCatching { Visualizer.getCaptureSizeRange() }.getOrNull()
            ?: return "This phone will not report a visualizer size"
        val size = CAPTURE_SIZE.coerceIn(range[0], range[1])
        val opened = runCatching {
            Visualizer(0).apply {
                captureSize = size
                setDataCaptureListener(
                    listener,
                    Visualizer.getMaxCaptureRate() / 4,
                    true,
                    false,
                )
                enabled = true
            }
        }.getOrNull()
        if (opened == null) {
            return "The phone would not open its output mix for the equalizer"
        }
        visualizer = opened
        return null
    }

    fun stop() {
        val current = visualizer ?: return
        visualizer = null
        runCatching {
            current.enabled = false
            current.release()
        }
    }

    companion object {
        /** Within the range every phone reports, and a power of two, which the API requires. */
        const val CAPTURE_SIZE = 512

        /** Whether the capture permission is held; without it no visualizer can be opened. */
        fun canCapture(context: Context): Boolean =
            context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
    }
}

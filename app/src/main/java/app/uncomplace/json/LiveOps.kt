package app.uncomplace.json

import android.content.Context
import android.content.Intent
import android.media.MediaRecorder
import android.os.Build
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

/**
 * The verbs that stay live: recording audio, listening for speech, and anything else that holds
 * the phone open after the tap that started it.
 *
 * A live verb is the one thing a pasted document could do that the person cannot see. So the app
 * page draws what is live at the top of the page, with a Stop beside it, and this object is the one
 * place that knows: [active] is that state, and [stop] ends whatever it names.
 */
object LiveOps {

    data class Live(val verb: String, val label: String, val stop: () -> Unit)

    var active by mutableStateOf<Live?>(null)
        private set

    private var recorder: MediaRecorder? = null
    private var recognizer: SpeechRecognizer? = null

    /** Start recording to a file in the app's own cache, and say so on the page. */
    fun record(context: Context, onDone: (File?) -> Unit): Boolean {
        if (active != null) return false
        val file = runCatching {
            File(context.cacheDir, "json-recording").apply { mkdirs() }
                .let { File.createTempFile("note-", ".m4a", it) }
        }.getOrNull() ?: return false
        val media = runCatching {
            if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()
        }.getOrNull() ?: return false
        val started = runCatching {
            media.setAudioSource(MediaRecorder.AudioSource.MIC)
            media.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            media.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            media.setOutputFile(file.absolutePath)
            media.prepare()
            media.start()
        }.isSuccess
        if (!started) {
            runCatching { media.release() }
            return false
        }
        recorder = media
        active = Live("microphone.record", "Recording") {
            stopRecording()
            onDone(file.takeIf { it.length() > 0 })
        }
        return true
    }

    private fun stopRecording() {
        runCatching { recorder?.stop() }
        runCatching { recorder?.release() }
        recorder = null
    }

    /** Listen once, and put what was heard into the document's own state. */
    fun listen(context: Context, onHeard: (String) -> Unit): Boolean {
        if (active != null) return false
        if (!SpeechRecognizer.isRecognitionAvailable(context)) return false
        val engine = runCatching { SpeechRecognizer.createSpeechRecognizer(context) }.getOrNull()
            ?: return false
        engine.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: android.os.Bundle?) = Unit
            override fun onBeginningOfSpeech() = Unit
            override fun onRmsChanged(rmsdB: Float) = Unit
            override fun onBufferReceived(buffer: ByteArray?) = Unit
            override fun onEndOfSpeech() = Unit
            override fun onPartialResults(partialResults: android.os.Bundle?) = Unit
            override fun onEvent(eventType: Int, params: android.os.Bundle?) = Unit
            override fun onError(error: Int) = finish()
            override fun onResults(results: android.os.Bundle?) {
                val heard = results
                    ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
                    ?.firstOrNull()
                    .orEmpty()
                finish()
                if (heard.isNotBlank()) onHeard(heard)
            }

            private fun finish() {
                runCatching { engine.stopListening() }
                runCatching { engine.destroy() }
                recognizer = null
                active = null
            }
        })
        recognizer = engine
        active = Live("speech.listen", "Listening") {
            runCatching { engine.cancel() }
            runCatching { engine.destroy() }
            recognizer = null
        }
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
        runCatching { engine.startListening(intent) }.onFailure {
            active = null
            recognizer = null
            return false
        }
        return true
    }

    /**
     * A location subscription: updates while the strip is showing, and only then.
     *
     * The manager hands fixes to the callback as they arrive; Stop, or leaving the page, ends the
     * subscription, which is what keeps a pasted document from following the phone around.
     */
    fun watchLocation(context: Context, onFix: (android.location.Location) -> Unit): Boolean {
        if (active != null) return false
        val manager = context.getSystemService(android.location.LocationManager::class.java)
            ?: return false
        val granted = androidx.core.content.ContextCompat.checkSelfPermission(
            context,
            android.Manifest.permission.ACCESS_FINE_LOCATION,
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED ||
            androidx.core.content.ContextCompat.checkSelfPermission(
                context,
                android.Manifest.permission.ACCESS_COARSE_LOCATION,
            ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!granted) return false
        val listener = object : android.location.LocationListener {
            override fun onLocationChanged(location: android.location.Location) = onFix(location)
            override fun onProviderEnabled(provider: String) = Unit
            override fun onProviderDisabled(provider: String) = Unit
            @Deprecated("the old signature")
            override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) =
                Unit
        }
        val started = runCatching {
            manager.requestLocationUpdates(
                android.location.LocationManager.NETWORK_PROVIDER,
                30_000L,
                50f,
                listener,
                android.os.Looper.getMainLooper(),
            )
        }.isSuccess
        if (!started) return false
        active = Live("location.watch", "Watching location") {
            runCatching { manager.removeUpdates(listener) }
        }
        return true
    }

    /**
     * A camera preview, alive only while the strip says it is.
     *
     * The session is opened when the person taps the node and closed by Stop or by leaving the
     * page, so a widget that is not on screen never holds the camera. Every step is wrapped: a
     * phone that refuses the session leaves the node blank rather than taking the launcher down.
     */
    fun preview(context: Context, view: android.view.TextureView): Boolean {
        if (active != null) return false
        val manager = context.getSystemService(android.hardware.camera2.CameraManager::class.java)
            ?: return false
        val id = runCatching {
            manager.cameraIdList.firstOrNull { candidate ->
                manager.getCameraCharacteristics(candidate).get(
                    android.hardware.camera2.CameraCharacteristics.LENS_FACING,
                ) == android.hardware.camera2.CameraCharacteristics.LENS_FACING_BACK
            } ?: manager.cameraIdList.firstOrNull()
        }.getOrNull() ?: return false
        var device: android.hardware.camera2.CameraDevice? = null
        var session: android.hardware.camera2.CameraCaptureSession? = null
        val start = {
            runCatching {
                val surfaceTexture = view.surfaceTexture
                if (surfaceTexture == null) {
                    false
                } else {
                    surfaceTexture.setDefaultBufferSize(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1))
                    val surface = android.view.Surface(surfaceTexture)
                    val request = device!!.createCaptureRequest(
                        android.hardware.camera2.CameraDevice.TEMPLATE_PREVIEW,
                    )
                    request.addTarget(surface)
                    device!!.createCaptureSession(
                        listOf(surface),
                        object : android.hardware.camera2.CameraCaptureSession.StateCallback() {
                            override fun onConfigured(configured: android.hardware.camera2.CameraCaptureSession) {
                                session = configured
                                runCatching {
                                    configured.setRepeatingRequest(request.build(), null, null)
                                }
                            }

                            override fun onConfigureFailed(failed: android.hardware.camera2.CameraCaptureSession) =
                                Unit
                        },
                        null,
                    )
                    true
                }
            }.getOrDefault(false)
        }
        val opened = runCatching {
            manager.openCamera(
                id,
                object : android.hardware.camera2.CameraDevice.StateCallback() {
                    override fun onOpened(camera: android.hardware.camera2.CameraDevice) {
                        device = camera
                        start()
                    }

                    override fun onDisconnected(camera: android.hardware.camera2.CameraDevice) {
                        runCatching { camera.close() }
                        device = null
                        active = null
                    }

                    override fun onError(camera: android.hardware.camera2.CameraDevice, error: Int) {
                        runCatching { camera.close() }
                        device = null
                        active = null
                    }
                },
                null,
            )
            true
        }.getOrDefault(false)
        if (!opened) return false
        active = Live("camera.preview", "Camera") {
            runCatching { session?.close() }
            runCatching { device?.close() }
            session = null
            device = null
        }
        return true
    }

    /** The stop control, and what the page's strip calls. */
    fun stop() {
        active?.stop?.invoke()
        active = null
    }

    fun clear() {
        active = null
    }
}

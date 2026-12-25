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

    /** The stop control, and what the page's strip calls. */
    fun stop() {
        active?.stop?.invoke()
        active = null
    }

    fun clear() {
        active = null
    }
}

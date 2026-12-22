package app.uncomplace.onehanded

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import app.uncomplace.data.OneHandedSound
import java.util.concurrent.Executors
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/**
 * The ring's cues, synthesised rather than shipped.
 *
 * Three short sounds, generated as PCM the first time each one is asked for and kept in memory:
 * no audio files, no licence, nothing in the APK. They are deliberately plain — a soft note, a
 * click, a wooden knock — because a launcher's cue is a confirmation, not a sound effect.
 *
 * Played on one thread of its own, so a cue never blocks the ring's own opening and two cues never
 * fight over the audio device.
 */
object OneHandedSounds {

    private const val SAMPLE_RATE = 44_100
    private const val SIXTEEN_BIT = 2

    private val player = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "one-handed-cue").apply { isDaemon = true }
    }

    /** The cues, generated once each: set and moment decide the buffer, so there are nine. */
    private val cache = HashMap<String, ShortArray>()

    /**
     * One cue at one of the ring's three moments. [level] is the same 1/2/3 the haptics use, and
     * it moves the pitch up a little each time, so the ring opening, passing a slice and choosing
     * one sound like three steps rather than the same tick three times.
     */
    fun play(set: OneHandedSound, level: Int, volume: Float = 0.5f) {
        val samples = synchronized(cache) {
            cache.getOrPut("${set.id}:$level") { render(set, level) }
        }
        val gain = volume.coerceIn(0f, 1f)
        player.execute {
            runCatching {
                val bytes = ByteArray(samples.size * SIXTEEN_BIT)
                samples.forEachIndexed { index, sample ->
                    val scaled = (sample * gain).toInt().coerceIn(-32768, 32767)
                    bytes[index * 2] = (scaled and 0xFF).toByte()
                    bytes[index * 2 + 1] = ((scaled shr 8) and 0xFF).toByte()
                }
                val track = AudioTrack.Builder()
                    .setAudioAttributes(
                        AudioAttributes.Builder()
                            .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                            .build(),
                    )
                    .setAudioFormat(
                        AudioFormat.Builder()
                            .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                            .setSampleRate(SAMPLE_RATE)
                            .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                            .build(),
                    )
                    .setTransferMode(AudioTrack.MODE_STATIC)
                    .setBufferSizeInBytes(bytes.size)
                    .build()
                track.write(bytes, 0, bytes.size)
                track.play()
                // The buffer's own length is the wait: the track is released once it has played,
                // which is what keeps a static track from being freed mid-cue.
                Thread.sleep((samples.size * 1000L / SAMPLE_RATE) + 40L)
                track.release()
            }
        }
    }

    /** The samples for one set at one moment, as signed 16-bit. */
    internal fun render(set: OneHandedSound, level: Int): ShortArray = when (set) {
        OneHandedSound.SOFT -> tone(frequency = 520f * pitch(level), millis = 90, decay = 26f, overtone = 0.18f)
        OneHandedSound.CLICK -> tone(frequency = 1450f * pitch(level), millis = 28, decay = 120f, overtone = 0f)
        OneHandedSound.WOOD -> tone(frequency = 240f * pitch(level), millis = 70, decay = 46f, overtone = 0.55f)
    }

    /** A third up for each step: 1 is the open, 3 is the choice. */
    private fun pitch(level: Int): Float = when (level) {
        1 -> 1f
        2 -> 1.12f
        3 -> 1.26f
        else -> 1f
    }

    /**
     * A sine with an exponential decay, and one harmonic for the two sets that want a body rather
     * than a beep. The first and last few milliseconds are faded so a cue never starts or stops
     * with a click of its own.
     */
    private fun tone(frequency: Float, millis: Int, decay: Float, overtone: Float): ShortArray {
        val count = SAMPLE_RATE * millis / 1000
        val samples = ShortArray(count)
        val fade = (SAMPLE_RATE * 4 / 1000).coerceAtLeast(1)
        for (index in 0 until count) {
            val t = index.toFloat() / SAMPLE_RATE
            val envelope = exp(-decay * t)
            val edge = when {
                index < fade -> index.toFloat() / fade
                index > count - fade -> (count - index).toFloat() / fade
                else -> 1f
            }
            val wave = sin(2.0 * PI * frequency * t).toFloat() +
                overtone * sin(2.0 * PI * frequency * 2.0 * t).toFloat()
            samples[index] = (wave * envelope * edge * 9000f).toInt().coerceIn(-32768, 32767).toShort()
        }
        return samples
    }
}

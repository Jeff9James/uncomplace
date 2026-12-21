package app.uncomplace.capsule

import android.net.TrafficStats
import android.os.SystemClock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL

/**
 * What the phone is moving right now, from the counters Android keeps for the whole device.
 *
 * [sample] is called on a timer and answers bytes per second since the call before it, so the
 * first call after a gap reports 0 rather than a spike: a counter with nothing to compare to is
 * not a speed.
 */
class LiveNetworkSpeed {

    private var lastTotal = TrafficStats.UNSUPPORTED.toLong()
    private var lastAtMillis = 0L

    fun sample(): Long {
        val total = TrafficStats.getTotalRxBytes()
        val at = SystemClock.elapsedRealtime()
        val delta = CapsuleControlMath.bytesPerSecond(total - lastTotal, at - lastAtMillis)
        val usable = total != TrafficStats.UNSUPPORTED.toLong() &&
            lastTotal != TrafficStats.UNSUPPORTED.toLong()
        lastTotal = total
        lastAtMillis = at
        return if (usable) delta else 0L
    }
}

/** One measured download: how many bytes, over how long. The maths lives in the math object. */
data class SpeedSample(val bytes: Long, val nanos: Long) {

    val mbps: Double get() = CapsuleControlMath.mbps(bytes, nanos)
}

/**
 * The network speed test. One fixed download, counted as it arrives, from a public endpoint that
 * needs no key and no account. It is deliberately small: the test is a reading of the connection
 * the phone is on, not a data bill.
 *
 * The endpoint is Cloudflare's own speed-test download route. It is reached over HTTPS, the
 * connection is closed in a finally block, and nothing about the result leaves the device.
 */
object CapsuleSpeedTest {

    /** 4 MB is long enough to fill a slow connection's first second and short enough to wait for. */
    const val BYTES = 4_000_000

    const val ENDPOINT = "https://speed.cloudflare.com/__down"

    private const val CONNECT_TIMEOUT_MS = 10_000
    private const val READ_TIMEOUT_MS = 20_000
    private const val BUFFER_BYTES = 64 * 1024

    fun url(bytes: Int = BYTES): String = "$ENDPOINT?bytes=$bytes"

    /** Download [limitBytes] and time it. Timing starts once the connection is up. */
    suspend fun download(limitBytes: Int = BYTES): SpeedSample = withContext(Dispatchers.IO) {
        val connection = (URL(url(limitBytes)).openConnection() as HttpURLConnection).apply {
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            requestMethod = "GET"
            useCaches = false
            setRequestProperty("Accept-Encoding", "identity")
        }
        try {
            connection.connect()
            val buffer = ByteArray(BUFFER_BYTES)
            var total = 0L
            val startedAt = System.nanoTime()
            connection.inputStream.use { input ->
                while (total < limitBytes) {
                    val read = input.read(buffer)
                    if (read <= 0) break
                    total += read
                }
            }
            SpeedSample(bytes = total, nanos = System.nanoTime() - startedAt)
        } finally {
            runCatching { connection.disconnect() }
        }
    }
}

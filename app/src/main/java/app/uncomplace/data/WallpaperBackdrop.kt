package app.uncomplace.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * The wallpaper, captured once and cached, so the drawer can sit on it.
 *
 * Why a cached bitmap and not a live blur: a `RenderEffect` over a wallpaper that is redrawn as
 * the list scrolls re-runs the blur every frame, which is exactly where the frame budget dies.
 * Here the capture, the scale and the blur all happen once, on a background thread, and the
 * drawer then draws one bitmap per frame, which costs the same as drawing a solid colour.
 *
 * The sharp capture is kept too, so switching the blur off does not read the wallpaper again.
 * Both are dropped when the wallpaper changes.
 */
object WallpaperBackdrop {

    /** Fraction of the screen width the capture is scaled to. 1f is screen resolution. */
    private const val CAPTURE_SCALE = 1f

    /** The blur runs at a sixth of the captured size, which is what keeps it cheap. */
    private const val BLUR_SCALE = 6

    /** Box radius at that size: about 48px of blur at full resolution, twice over. */
    private const val BLUR_RADIUS = 8

    @Volatile
    private var sharp: Bitmap? = null

    @Volatile
    private var blurred: Bitmap? = null

    @Volatile
    private var captureWidth = 0

    /** How long the one-time capture and blur took, for the performance page. */
    @Volatile
    var lastBuildMs: Long = -1L
        private set

    /**
     * Test-only: put a known wallpaper into the cache, so a render can show the drawer on one
     * without a device. The production path never calls this.
     */
    @androidx.annotation.VisibleForTesting
    fun seedForTest(wallpaper: Bitmap) {
        synchronized(this) {
            sharp = wallpaper
            blurred = null
            captureWidth = wallpaper.width
        }
    }

    /** The wallpaper changed, or the screen did: throw both copies away. */
    fun invalidate() {
        sharp = null
        blurred = null
        captureWidth = 0
    }

    /**
     * The backdrop for a drawer [widthPx] wide, blurred or not. Returns null when the wallpaper
     * cannot be read, and the caller then falls back to its own surface colour.
     */
    suspend fun get(context: Context, widthPx: Int, blurred_: Boolean): Bitmap? =
        withContext(Dispatchers.Default) {
            val targetWidth = (widthPx * CAPTURE_SCALE).toInt().coerceAtLeast(1)
            synchronized(this@WallpaperBackdrop) {
                if (sharp == null || captureWidth != targetWidth) {
                    val started = SystemClock.elapsedRealtimeNanos()
                    sharp = capture(context, targetWidth)
                    blurred = null
                    captureWidth = targetWidth
                    lastBuildMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
                }
                val sharpBitmap = sharp ?: return@synchronized null
                if (!blurred_) return@synchronized sharpBitmap
                blurred ?: run {
                    val started = SystemClock.elapsedRealtimeNanos()
                    val result = blur(sharpBitmap)
                    lastBuildMs = (SystemClock.elapsedRealtimeNanos() - started) / 1_000_000
                    blurred = result
                    result
                }
            }
        }

    private fun capture(context: Context, targetWidth: Int): Bitmap? = runCatching {
        val manager = android.app.WallpaperManager.getInstance(context)
        val drawable = manager.drawable ?: return@runCatching null
        val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: targetWidth
        val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: targetWidth
        val scale = targetWidth.toFloat() / width
        val targetHeight = (height * scale).toInt().coerceAtLeast(1)
        val bitmap = Bitmap.createBitmap(targetWidth, targetHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, targetWidth, targetHeight)
        drawable.draw(canvas)
        bitmap
    }.onFailure { error ->
        // A launcher can normally read the wallpaper; if this device says no, the drawer falls
        // back to its own surface rather than showing an empty rectangle.
        Log.w("uncomplace", "the wallpaper could not be read for the drawer backdrop", error)
    }.getOrNull()

    /**
     * One blur, into a bitmap: a real separable box blur at a sixth of the size, run twice, then
     * scaled back up. Two passes of a box blur are close enough to a gaussian that nobody can tell
     * at a scrim this dark, and the whole thing runs once on a background thread.
     *
     * A `RenderEffect` blur is not used: it needs API 29, and it cannot be checked by the
     * screenshot harness, so the same code would go unverified on the machines that test it.
     */
    private fun blur(source: Bitmap): Bitmap {
        val width = (source.width / BLUR_SCALE).coerceAtLeast(1)
        val height = (source.height / BLUR_SCALE).coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(source, width, height, true)
        val pixels = IntArray(width * height)
        small.getPixels(pixels, 0, width, 0, 0, width, height)
        boxBlur(pixels, width, height, BLUR_RADIUS)
        boxBlur(pixels, width, height, BLUR_RADIUS)
        small.setPixels(pixels, 0, width, 0, 0, width, height)

        val output = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        canvas.drawBitmap(
            small,
            null,
            android.graphics.Rect(0, 0, source.width, source.height),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )
        small.recycle()
        return output
    }

    /** Separable box blur over ARGB pixels, a sliding window per row and then per column. */
    private fun boxBlur(pixels: IntArray, width: Int, height: Int, radius: Int) {
        val window = radius * 2 + 1
        val temp = IntArray(pixels.size)

        for (y in 0 until height) {
            val row = y * width
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val pixel = pixels[row + i.coerceIn(0, width - 1)]
                r += (pixel shr 16) and 0xFF
                g += (pixel shr 8) and 0xFF
                b += pixel and 0xFF
            }
            for (x in 0 until width) {
                temp[row + x] = (0xFF shl 24) or ((r / window) shl 16) or
                    ((g / window) shl 8) or (b / window)
                val leaving = pixels[row + (x - radius).coerceIn(0, width - 1)]
                val arriving = pixels[row + (x + radius + 1).coerceIn(0, width - 1)]
                r += ((arriving shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
                g += ((arriving shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
                b += (arriving and 0xFF) - (leaving and 0xFF)
            }
        }

        for (x in 0 until width) {
            var r = 0
            var g = 0
            var b = 0
            for (i in -radius..radius) {
                val pixel = temp[i.coerceIn(0, height - 1) * width + x]
                r += (pixel shr 16) and 0xFF
                g += (pixel shr 8) and 0xFF
                b += pixel and 0xFF
            }
            for (y in 0 until height) {
                pixels[y * width + x] = (0xFF shl 24) or ((r / window) shl 16) or
                    ((g / window) shl 8) or (b / window)
                val leaving = temp[(y - radius).coerceIn(0, height - 1) * width + x]
                val arriving = temp[(y + radius + 1).coerceIn(0, height - 1) * width + x]
                r += ((arriving shr 16) and 0xFF) - ((leaving shr 16) and 0xFF)
                g += ((arriving shr 8) and 0xFF) - ((leaving shr 8) and 0xFF)
                b += (arriving and 0xFF) - (leaving and 0xFF)
            }
        }
    }
}

package app.uncomplace.lock

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri

/**
 * An accent colour taken from a picture the person already has.
 *
 * Two sources, both the system's: the wallpaper's own dominant colour, which is what Android
 * computes for the home screen, and a photo, reduced here to the average of a small sample. The
 * average is honest about what it is - one colour from the whole picture - rather than pretending
 * to have found a palette in it.
 *
 * Null when there is nothing to read: no wallpaper, a photo that will not decode, or a device
 * that does not offer wallpaper colours.
 */
object WallpaperAccent {

    fun colour(context: Context): Int? {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.O_MR1) return null
        val manager = runCatching {
            android.app.WallpaperManager.getInstance(context)
                .getWallpaperColors(android.app.WallpaperManager.FLAG_SYSTEM)
        }.getOrNull() ?: return null
        return manager.primaryColor.toArgb()
    }

    fun fromPhoto(context: Context, uri: Uri): Int? {
        val bitmap = runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                android.graphics.BitmapFactory.decodeStream(stream)
            }
        }.getOrNull() ?: return null
        // A sample small enough to average in a few milliseconds and large enough to be the
        // picture rather than one pixel.
        val sample = runCatching {
            Bitmap.createScaledBitmap(bitmap, 24, 24, true)
        }.getOrNull() ?: bitmap
        var red = 0L
        var green = 0L
        var blue = 0L
        var count = 0L
        for (x in 0 until sample.width) {
            for (y in 0 until sample.height) {
                val pixel = sample.getPixel(x, y)
                red += (pixel shr 16) and 0xFF
                green += (pixel shr 8) and 0xFF
                blue += pixel and 0xFF
                count++
            }
        }
        if (count == 0L) return null
        val r = (red / count).toInt().coerceIn(0, 255)
        val g = (green / count).toInt().coerceIn(0, 255)
        val b = (blue / count).toInt().coerceIn(0, 255)
        return android.graphics.Color.rgb(r, g, b)
    }
}

package app.uncomplace.perf

import android.app.ActivityManager
import android.content.Context
import androidx.collection.LruCache
import androidx.compose.ui.graphics.ImageBitmap

/**
 * Process-wide icon cache. Icons are decoded once, at the size the grid draws them, and kept
 * here so a redraw, a scroll, a configuration change or a package broadcast never decodes the
 * same icon twice.
 *
 * Bounded by an eighth of the device's per-app memory class, measured in actual bitmap bytes.
 */
object AppIconCache {

    @Volatile
    private var cache: LruCache<String, ImageBitmap>? = null

    fun install(context: Context) {
        if (cache != null) return
        synchronized(this) {
            if (cache != null) return
            val memoryClassMb = context.getSystemService(ActivityManager::class.java)
                ?.memoryClass ?: 128
            val budgetBytes = (memoryClassMb * 1024 * 1024) / 8
            cache = object : LruCache<String, ImageBitmap>(budgetBytes) {
                override fun sizeOf(key: String, value: ImageBitmap): Int =
                    value.width * value.height * 4
            }
        }
    }

    fun get(key: String): ImageBitmap? = cache?.get(key)

    fun put(key: String, icon: ImageBitmap) {
        cache?.put(key, icon)
    }

    /** Called when a package changes: its icon may have been replaced. */
    fun clear() {
        cache?.evictAll()
    }

    fun key(flattenedComponent: String, iconPixels: Int): String = "$flattenedComponent@$iconPixels"
}

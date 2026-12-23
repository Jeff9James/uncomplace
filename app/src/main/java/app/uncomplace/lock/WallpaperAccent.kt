package app.uncomplace.lock

import android.content.Context

/**
 * An accent colour taken from the wallpaper.
 *
 * One source, and it is the system's: the dominant colour Android itself computed for the home
 * screen. Nothing is read from the person's photos, and no picture is held anywhere.
 *
 * Null when there is nothing to read: no wallpaper, or a device that does not offer wallpaper
 * colours.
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
}

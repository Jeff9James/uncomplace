package app.uncomplace.data

import android.content.ComponentName
import androidx.compose.ui.graphics.ImageBitmap

/**
 * One launchable app on this device, as the home screen needs it: the component to start,
 * the label the system gives it, and its icon already rasterised for drawing.
 */
data class InstalledApp(
    val componentName: ComponentName,
    val label: String,
    val icon: ImageBitmap,
    val isSystemApp: Boolean,
    /**
     * How much of its own bitmap the icon's artwork covers, 0 to 1. Full-bleed art is scaled to
     * cover the mask so its own corners are cut away; artwork with padding keeps an inset.
     */
    val artworkCoverage: Float,
    /**
     * The adaptive icon's foreground layer on its own, when the launcher could read it: the app's
     * mark with nothing behind it, rendered at 1.5x the drawn size so it fills the mask the way
     * the platform does. Null for a legacy icon, or when the icon was not adaptive.
     *
     * It is what lets a monochrome or outline icon pack show the app's own mark: a flattened
     * adaptive icon is an opaque square, and its shape is not in the picture unless the layer is
     * read separately.
     */
    val glyph: ImageBitmap? = null,
    /**
     * False when the system could not give this app an icon at all. The app is still drawn: the
     * tile falls back to a dithered monogram rather than the app disappearing from the grid,
     * because an app that is installed and cannot be seen is worse than one drawn plainly.
     */
    val hasIcon: Boolean = true,
) {
    val packageName: String get() = componentName.packageName
}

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
) {
    val packageName: String get() = componentName.packageName
}

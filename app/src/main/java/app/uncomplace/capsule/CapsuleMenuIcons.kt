package app.uncomplace.capsule

import android.content.ComponentName
import android.content.Context
import android.content.pm.LauncherApps
import android.os.Process
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import app.uncomplace.perf.AppIconCache
import kotlin.math.roundToInt

/**
 * The menu's icons. They come from [LauncherApps] rather than the package manager, because that is
 * the service Android lets a launcher read any app's launchable icon through without a visibility
 * declaration, and they are decoded at the size the panel draws them and cached with the rest of
 * the launcher's icons.
 */
object CapsuleMenuIcons {

    private const val ICON_DP = 40

    fun load(context: Context, components: List<String>): Map<String, ImageBitmap> {
        val launcherApps = context.getSystemService(LauncherApps::class.java) ?: return emptyMap()
        if (components.isEmpty()) return emptyMap()
        AppIconCache.install(context)
        val density = context.resources.displayMetrics.density
        val densityDpi = context.resources.displayMetrics.densityDpi
        val pixels = (ICON_DP * density).roundToInt().coerceAtLeast(ICON_DP)
        val user = Process.myUserHandle()
        return components.distinct().mapNotNull { flattened ->
            runCatching {
                val component = ComponentName.unflattenFromString(flattened) ?: return@runCatching null
                val key = AppIconCache.key(flattened, pixels)
                val cached = AppIconCache.get(key)
                val icon = cached ?: launcherApps
                    .getActivityList(component.packageName, user)
                    .firstOrNull { it.componentName == component }
                    ?.getBadgedIcon(densityDpi)
                    ?.toBitmap(pixels, pixels)
                    ?.asImageBitmap()
                    ?.also { AppIconCache.put(key, it) }
                if (icon == null) null else flattened to icon
            }.getOrNull()
        }.toMap()
    }
}

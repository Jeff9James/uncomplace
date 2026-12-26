package app.uncomplace.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.os.Process
import android.os.UserHandle
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import app.uncomplace.perf.AppIconCache
import java.text.Collator
import kotlin.math.roundToInt

/**
 * Reads the launchable activities on the device through [LauncherApps], the service Android
 * exposes for exactly this job. It returns badged icons (work profile badges included) and
 * survives package installs and removals through the callback the view model registers.
 */
class LauncherRepository(private val context: Context) {

    private val launcherApps: LauncherApps? = context.getSystemService(LauncherApps::class.java)
    private val user: UserHandle = Process.myUserHandle()

    fun loadApps(): List<InstalledApp> {
        val service = launcherApps ?: return emptyList()
        AppIconCache.install(context)
        val density = context.resources.displayMetrics.density
        val densityDpi = context.resources.displayMetrics.densityDpi
        val iconPixels = (ICON_DP * density).roundToInt().coerceAtLeast(ICON_DP)
        val collator = Collator.getInstance()

        return service.getActivityList(null, user)
            .filterNot { activity -> activity.componentName.packageName == context.packageName }
            .mapNotNull { activity -> activity.toInstalledApp(iconPixels, densityDpi) }
            .sortedWith { first, second -> collator.compare(first.label, second.label) }
    }

    private fun LauncherActivityInfo.toInstalledApp(iconPixels: Int, densityDpi: Int): InstalledApp? =
        runCatching {
            val flattened = componentName.flattenToString()
            val cacheKey = AppIconCache.key(flattened, iconPixels)
            // Decoded once at the size the grid draws, then reused for the life of the process.
            val drawn = runCatching {
                AppIconCache.get(cacheKey)
                    ?: getBadgedIcon(densityDpi)
                        .toBitmap(iconPixels, iconPixels)
                        .asImageBitmap()
                        .also { AppIconCache.put(cacheKey, it) }
            }
            // An icon the system would not give is not a reason to lose the app: the tile draws a
            // dithered monogram in its place, which is a mark this design already has.
            val hasIcon = drawn.isSuccess
            val icon = drawn.getOrElse {
                android.graphics.Bitmap
                    .createBitmap(iconPixels, iconPixels, android.graphics.Bitmap.Config.ARGB_8888)
                    .asImageBitmap()
            }
            val badgeable = getBadgedIcon(densityDpi)
            InstalledApp(
                componentName = componentName,
                label = (label ?: componentName.packageName).toString().trim(),
                icon = icon,
                hasIcon = hasIcon,
                isSystemApp = (applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0,
                artworkCoverage = IconArtwork.coverage(icon),
                glyph = IconArtwork.foreground(badgeable, iconPixels),
            )
        }.getOrNull()

    private companion object {
        const val ICON_DP = 72
    }
}

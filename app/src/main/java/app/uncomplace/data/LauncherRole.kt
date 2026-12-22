package app.uncomplace.data

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.app.role.RoleManager

/**
 * Whether uncomplace is the home app. One implementation, because two answers to "are we the
 * launcher" is how a feature ends up enabled in one place and refused in another.
 *
 * Several APIs only answer the default launcher, [android.content.pm.LauncherApps.getShortcuts]
 * among them, so this is a guard rather than a label.
 */
object LauncherRole {

    fun held(context: Context): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return context.getSystemService(RoleManager::class.java)
                ?.isRoleHeld(RoleManager.ROLE_HOME) == true
        }
        // Before Android 10 there is no home role to query: ask the package manager which
        // activity currently answers the home intent instead.
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val resolved = context.packageManager
            .resolveActivity(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        return resolved?.activityInfo?.packageName == context.packageName
    }

    /** The same question from a ViewModel, where the application is what is in hand. */
    fun held(application: Application): Boolean = held(application as Context)
}

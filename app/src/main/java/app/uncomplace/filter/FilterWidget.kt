package app.uncomplace.filter

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager

/**
 * The filter's home-screen widget, switched on by the user rather than declared on by default.
 *
 * A package that declares a widget provider gets a Widgets entry in the long-press menu every
 * launcher builds for it, and the user's rule for this launcher's own icon is that it carries no
 * such entry. Declaring the provider disabled by default satisfies both: a user who has not asked
 * for the widget never sees the entry, and a user who has gets exactly the widget that was there
 * before.
 *
 * The state is the component's own enabled setting, so it survives a reboot without a second place
 * to keep it in and cannot disagree with the manifest.
 */
object FilterWidget {

    private fun component(context: Context) =
        ComponentName(context, FilterWidgetProvider::class.java)

    /** True once the user has switched the widget on. The manifest default is off. */
    fun isEnabled(context: Context): Boolean =
        context.packageManager.getComponentEnabledSetting(component(context)) ==
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED

    /**
     * Switches the widget on or off.
     *
     * `DONT_KILL_APP` because the filter service may be running: turning a widget on is not a
     * reason to stop the overlay. Turning it on also refreshes every placed instance, so a widget
     * that was placed before being switched off comes back showing the current state rather than
     * whatever it said the last time it drew.
     */
    fun setEnabled(context: Context, enabled: Boolean) {
        val state = if (enabled) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        } else {
            PackageManager.COMPONENT_ENABLED_STATE_DISABLED
        }
        context.packageManager.setComponentEnabledSetting(
            component(context),
            state,
            PackageManager.DONT_KILL_APP,
        )
        if (enabled) {
            val config = FilterStore.read(context)
            val active = ActiveFilter(
                active = config.enabled,
                dimPercent = config.dimPercent,
                temperatureK = config.temperatureK,
                redLight = config.redLight,
                reason = if (config.enabled) FilterReason.MANUAL else FilterReason.OFF,
            )
            FilterWidgetProvider.refresh(context, active, config)
        }
    }
}

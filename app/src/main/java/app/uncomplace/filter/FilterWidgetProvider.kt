package app.uncomplace.filter

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import app.uncomplace.MainActivity
import app.uncomplace.R

/**
 * The home-screen widget: the filter's state and its two one-tap actions, without opening the app.
 *
 * It reads the same store as everything else and asks the service to do the work, so a press here
 * cannot leave the widget and the overlay disagreeing about whether the filter is on.
 */
class FilterWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        manager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        val config = FilterStore.read(context)
        val active = ActiveFilter(
            active = config.enabled,
            dimPercent = config.dimPercent,
            temperatureK = config.temperatureK,
            redLight = config.redLight,
            reason = if (config.enabled) FilterReason.MANUAL else FilterReason.OFF,
        )
        appWidgetIds.forEach { id ->
            manager.updateAppWidget(id, views(context, active, config))
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE -> {
                FilterService.toggle(context)
                refresh(context)
            }

            ACTION_VEIL -> FilterService.showVeil(context)
            ACTION_DIM_UP -> {
                FilterService.setDim(context, FilterStore.read(context).dimPercent + 10)
                refresh(context)
            }

            ACTION_DIM_DOWN -> {
                FilterService.setDim(context, FilterStore.read(context).dimPercent - 10)
                refresh(context)
            }

            ACTION_OPEN -> {
                context.startActivity(
                    Intent(context, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }

            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        const val ACTION_TOGGLE = "app.uncomplace.filter.widget.TOGGLE"
        const val ACTION_VEIL = "app.uncomplace.filter.widget.VEIL"
        const val ACTION_DIM_UP = "app.uncomplace.filter.widget.DIM_UP"
        const val ACTION_DIM_DOWN = "app.uncomplace.filter.widget.DIM_DOWN"
        const val ACTION_OPEN = "app.uncomplace.filter.widget.OPEN"

        /** Redraws every placed widget, called when the filter's state changes. */
        fun refresh(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, FilterWidgetProvider::class.java))
            if (ids.isEmpty()) return
            val config = FilterStore.read(context)
            val active = ActiveFilter(
                active = config.enabled,
                dimPercent = config.dimPercent,
                temperatureK = config.temperatureK,
                redLight = config.redLight,
                reason = if (config.enabled) FilterReason.MANUAL else FilterReason.OFF,
            )
            ids.forEach { id -> manager.updateAppWidget(id, views(context, active, config)) }
        }

        /** Redraws from the state the service measured, so the widget never guesses. */
        fun refresh(context: Context, active: ActiveFilter, config: FilterConfig) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, FilterWidgetProvider::class.java))
            ids.forEach { id -> manager.updateAppWidget(id, views(context, active, config)) }
        }

        private fun views(
            context: Context,
            active: ActiveFilter,
            config: FilterConfig,
        ): RemoteViews = RemoteViews(context.packageName, R.layout.filter_widget).apply {
            setTextViewText(
                R.id.filter_widget_status,
                if (active.active) {
                    context.getString(
                        R.string.filter_widget_on,
                        config.dimPercent,
                        config.temperatureK,
                    )
                } else {
                    context.getString(R.string.filter_widget_off)
                },
            )
            setTextViewText(
                R.id.filter_widget_toggle,
                context.getString(
                    if (config.enabled) R.string.filter_widget_turn_off else R.string.filter_widget_turn_on,
                ),
            )
            setOnClickPendingIntent(R.id.filter_widget_toggle, broadcast(context, ACTION_TOGGLE, 1))
            setOnClickPendingIntent(R.id.filter_widget_veil, broadcast(context, ACTION_VEIL, 2))
            setOnClickPendingIntent(R.id.filter_widget_dim_down, broadcast(context, ACTION_DIM_DOWN, 3))
            setOnClickPendingIntent(R.id.filter_widget_dim_up, broadcast(context, ACTION_DIM_UP, 4))
            setOnClickPendingIntent(R.id.filter_widget_root, broadcast(context, ACTION_OPEN, 5))
        }

        private fun broadcast(context: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context,
                code,
                Intent(context, FilterWidgetProvider::class.java).setAction(action),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
    }
}

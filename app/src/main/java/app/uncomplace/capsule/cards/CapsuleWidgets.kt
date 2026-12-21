package app.uncomplace.capsule.cards

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent

/**
 * The capsule's own widget host.
 *
 * A widget id belongs to the host that allocated it, so the capsule cannot borrow the home
 * screen's widgets: it has its own host id, its own ids and its own list. One host per process,
 * because the activity that binds a widget and the service that draws it are the same app and
 * have to be talking about the same host.
 *
 * Binding needs an activity: the system puts its own confirmation in front of the person, and a
 * service cannot receive that result. That is why the picker lives in `CardsActivity` and this
 * object only holds the host and the intents.
 */
object CapsuleWidgets {

    /** A host id of the capsule's own; the home screen's and the lock screen's are different. */
    private const val HOST_ID = 0xCA95

    @Volatile
    private var hostRef: AppWidgetHost? = null

    fun host(context: Context): AppWidgetHost =
        hostRef ?: AppWidgetHost(context.applicationContext, HOST_ID).also { host ->
            runCatching { host.startListening() }
            hostRef = host
        }

    /** A fresh widget id, owned by the capsule's host. */
    fun allocate(context: Context): Int =
        runCatching { host(context).allocateAppWidgetId() }.getOrDefault(-1)

    /** The system's own list of widgets, for the id just allocated. */
    fun pickIntent(id: Int): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_PICK).apply {
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
        putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ArrayList<Int>())
    }

    /** The system's confirmation, for a provider this app may not bind on its own. */
    fun bindIntent(id: Int, provider: ComponentName): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
        }

    /** Bind without asking, which a launcher is usually allowed to do. */
    fun bind(context: Context, id: Int, provider: ComponentName): Boolean = runCatching {
        AppWidgetManager.getInstance(context).bindAppWidgetIdIfAllowed(id, provider)
    }.getOrDefault(false)

    fun info(context: Context, id: Int): AppWidgetProviderInfo? = runCatching {
        AppWidgetManager.getInstance(context).getAppWidgetInfo(id)
    }.getOrNull()

    fun labelOf(context: Context, provider: ComponentName?): String {
        if (provider == null) return ""
        return runCatching {
            context.packageManager.getApplicationLabel(
                context.packageManager.getApplicationInfo(provider.packageName, 0),
            ).toString()
        }.getOrDefault(provider.packageName)
    }
}

package app.uncomplace.ui.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import app.uncomplace.data.PlacedWidget
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlin.math.ceil

/**
 * One widget as the picker shows it: the app that offers it, its name, the cells it wants, a
 * line about what it does, and a preview when the provider ships one.
 */
data class WidgetOffer(
    val info: AppWidgetProviderInfo,
    val appLabel: String,
    val label: String,
    val sizeLabel: String,
    val description: String,
    val preview: ImageBitmap?,
    val columns: Int = 1,
    val rows: Int = 1,
)

/**
 * The widgets an app offers.
 *
 * A preview comes from the provider's own `previewImage`, which is the only preview Android
 * offers without binding the widget first. When an app ships none, the sheet shows its icon in a
 * box the shape of the widget instead of pretending it has a picture.
 */
fun widgetOffers(context: Context, packageName: String): List<WidgetOffer> {
    val manager = AppWidgetManager.getInstance(context)
    val packageManager = context.packageManager
    val infos = runCatching { manager.getInstalledProvidersForPackage(packageName, null) }
        .getOrDefault(emptyList())

    return infos.map { info ->
        WidgetOffer(
            info = info,
            appLabel = runCatching {
                packageManager.getApplicationLabel(
                    packageManager.getApplicationInfo(packageName, 0),
                ).toString()
            }.getOrDefault(packageName),
            label = runCatching { info.loadLabel(packageManager).toString() }
                .getOrDefault(packageName),
            sizeLabel = sizeLabel(info.minWidth, info.minHeight),
            description = descriptionOf(context, info),
            preview = previewOf(context, info),
            columns = sizeCells(info.minWidth),
            rows = sizeCells(info.minHeight),
        )
    }.sortedBy { it.label.lowercase() }
}

/** Every app on the device that offers at least one widget, with its offers. */
fun widgetOffersByApp(context: Context): List<Pair<String, List<WidgetOffer>>> {
    val manager = AppWidgetManager.getInstance(context)
    val packages = runCatching { manager.installedProviders }
        .getOrDefault(emptyList())
        .map { it.provider.packageName }
        .distinct()
    return packages.mapNotNull { packageName ->
        val offers = widgetOffers(context, packageName)
        if (offers.isEmpty()) null else packageName to offers
    }.sortedBy { it.second.first().appLabel.lowercase() }
}

/**
 * The size a widget asks for, in cells, the way every launcher labels it.
 *
 * Android gives the minimum size in dp and the launcher decides the cell size; the `+30` and `/70`
 * are the arithmetic the platform's own docs use to turn one into the other, so a widget that
 * says `3x1` here is the same widget that says `3x1` on One UI.
 */
fun sizeLabel(minWidthDp: Int, minHeightDp: Int): String {
    if (minWidthDp <= 0 || minHeightDp <= 0) return "-"
    return "${sizeCells(minWidthDp)}x${sizeCells(minHeightDp)}"
}

/** One dimension in cells: the `+30` and `/70` the platform's own docs use for the conversion. */
fun sizeCells(dimensionDp: Int): Int =
    ceil((dimensionDp + 30) / 70.0).toInt().coerceAtLeast(1)

private fun descriptionOf(context: Context, info: AppWidgetProviderInfo): String {
    val manager = context.packageManager
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val described = runCatching { info.loadDescription(context) }
            .getOrNull()
            ?.toString()
            ?.takeIf { it.isNotBlank() }
        if (described != null) return described
    }
    // Most widgets ship no description before Android 12; the app's own name is the honest
    // fallback, and the size label beside it already says what the widget is for.
    val appLabel = runCatching { info.loadLabel(manager).toString() }.getOrDefault("")
    return "A widget from $appLabel"
}

private fun previewOf(context: Context, info: AppWidgetProviderInfo): ImageBitmap? = runCatching {
    if (info.previewImage == 0) return null
    context.packageManager.getDrawable(info.provider.packageName, info.previewImage, null)
        ?.toBitmap(width = 480, height = 320)
        ?.asImageBitmap()
}.getOrNull()

/**
 * Places one offer: allocate an id, try to bind it, and hand the id to the system's own allow
 * dialog when the direct attempt is refused. A third-party launcher cannot bind on its own.
 */
fun placeWidget(
    context: Context,
    host: AppWidgetHost,
    offer: WidgetOffer,
    onBound: (PlacedWidget) -> Unit,
    onNeedsSystemBind: (Int, AppWidgetProviderInfo) -> Unit,
) {
    val appWidgetId = host.allocateAppWidgetId()
    val bound = runCatching {
        AppWidgetManager.getInstance(context)
            .bindAppWidgetIdIfAllowed(appWidgetId, offer.info.provider)
    }.getOrDefault(false)
    if (bound) {
        onBound(
            PlacedWidget(
                appWidgetId = appWidgetId,
                provider = offer.info.provider,
                label = offer.label,
            ),
        )
    } else {
        onNeedsSystemBind(appWidgetId, offer.info)
    }
}

/** The app's own icon, for the sheet header and for widgets with no preview image. */
fun appIcon(context: Context, packageName: String): ImageBitmap? = runCatching {
    context.packageManager.getApplicationIcon(packageName)
        .toBitmap(width = 144, height = 144)
        .asImageBitmap()
}.getOrNull()


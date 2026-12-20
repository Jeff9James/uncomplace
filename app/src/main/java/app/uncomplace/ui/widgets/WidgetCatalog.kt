package app.uncomplace.ui.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Build
import android.view.View
import androidx.compose.ui.graphics.ImageBitmap
import app.uncomplace.data.PlacedWidget
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.roundToInt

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
    /** The size this offer is for, in dp, as the provider itself declares it. */
    val widthDp: Int = 0,
    val heightDp: Int = 0,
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

    return infos.flatMap { info -> offersFor(context, packageName, info) }
        .sortedBy { it.label.lowercase() }
}

/**
 * The offers for one provider: one per size it declares.
 *
 * A provider that resizes says so twice, in `minWidth`/`minHeight` and, on Android 12 and later,
 * in `sizes`. `minWidth`/`minHeight` is the smallest size it will accept, which is why a provider
 * offering a 2x2 and a 4x2 used to appear here once, at its smallest, and the picker looked like
 * the widget only came one way. Every declared size is its own offer now, each with the size it
 * would be placed at.
 */
private fun offersFor(
    context: Context,
    packageName: String,
    info: AppWidgetProviderInfo,
): List<WidgetOffer> {
    val packageManager = context.packageManager
    val appLabel = runCatching {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(packageName, 0))
            .toString()
    }.getOrDefault(packageName)
    val label = runCatching { info.loadLabel(packageManager).toString() }
        .getOrDefault(packageName)
    val description = descriptionOf(context, info)
    val preview = previewOf(context, info)

    // Android's public SDK does not hand a launcher the list of sizes a provider declares: the
    // provider reports the smallest size it will accept and, when it can resize, the largest.
    // The sizes it can be placed at are therefore the corners of that range, and each of those
    // is an offer: a widget that comes as a 2x2 and can stretch to 4x4 is offered as 2x2, 4x2,
    // 2x4 and 4x4 rather than only as the 2x2 it used to be shown at.
    val canResize = info.resizeMode != AppWidgetProviderInfo.RESIZE_NONE
    val maxWidthDp = if (canResize) info.maxResizeWidth else 0
    val maxHeightDp = if (canResize) info.maxResizeHeight else 0
    val sizes = buildList {
        add(info.minWidth to info.minHeight)
        if (maxWidthDp > info.minWidth) add(maxWidthDp to info.minHeight)
        if (maxHeightDp > info.minHeight) add(info.minWidth to maxHeightDp)
        if (maxWidthDp > info.minWidth && maxHeightDp > info.minHeight) {
            add(maxWidthDp to maxHeightDp)
        }
    }.filter { (width, height) -> width > 0 && height > 0 }.distinct()

    return sizes.map { (widthDp, heightDp) ->
        WidgetOffer(
            info = info,
            appLabel = appLabel,
            label = label,
            sizeLabel = sizeLabel(widthDp, heightDp),
            description = description,
            preview = preview,
            columns = sizeCells(widthDp),
            rows = sizeCells(heightDp),
            widthDp = widthDp,
            heightDp = heightDp,
        )
    }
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
 * A widget drawn by the widget itself, rather than the picture its app shipped.
 *
 * The picker could only ever show `previewImage`, which is a screenshot the provider made once
 * and may be years out of date or missing entirely. This binds the provider to a temporary id,
 * asks the host for the view the launcher would really draw, lays it out at the size the offer is
 * for and draws it to a bitmap, then gives the id back. It returns null whenever any of that is
 * not allowed or draws nothing, and the picker keeps the shipped picture in that case: a
 * third-party launcher cannot bind a widget until the system has let it, so on a phone that has
 * never granted that, null is the normal answer rather than a fault.
 */
suspend fun liveWidgetPreview(
    context: Context,
    host: AppWidgetHost,
    offer: WidgetOffer,
    widthPx: Int,
    heightPx: Int,
): ImageBitmap? = withContext(Dispatchers.Main) {
    if (widthPx <= 0 || heightPx <= 0) return@withContext null
    val manager = AppWidgetManager.getInstance(context)
    val appWidgetId = runCatching { host.allocateAppWidgetId() }.getOrNull()
        ?: return@withContext null
    try {
        val bound = runCatching {
            manager.bindAppWidgetIdIfAllowed(appWidgetId, offer.info.provider)
        }.getOrDefault(false)
        if (!bound) return@withContext null

        val view = runCatching { host.createView(context, appWidgetId, offer.info) }.getOrNull()
            ?: return@withContext null
        view.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.EXACTLY),
        )
        view.layout(0, 0, widthPx, heightPx)
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        if (bitmap.isBlank()) null else bitmap.asImageBitmap()
    } catch (_: Throwable) {
        null
    } finally {
        runCatching { host.deleteAppWidgetId(appWidgetId) }
    }
}

/** True when nothing at all was drawn, which is not a preview of a widget. */
private fun Bitmap.isBlank(): Boolean {
    val pixels = IntArray(width * height)
    getPixels(pixels, 0, width, 0, 0, width, height)
    return pixels.all { color -> color ushr 24 == 0 }
}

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


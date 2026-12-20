package app.uncomplace.ui.widgets

import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import android.widget.FrameLayout
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.uncomplace.R
import app.uncomplace.data.PlacedWidget

/** A slot never measures to nothing, even before its widget has drawn once. */
private val FALLBACK_WIDGET_HEIGHT = 72.dp

/** The host id is ours alone; the system uses it to tell one launcher's widgets from another's. */
private const val WIDGET_HOST_ID = 0x0C0FFEE

/**
 * The widget host, started and stopped with the screen it lives on.
 *
 * A host that is listening outside its activity's started state keeps receiving updates for a
 * screen nobody is looking at, so the lifecycle binding is part of the contract rather than an
 * optimisation.
 */
@Composable
fun rememberWidgetHost(): AppWidgetHost {
    val context = LocalContext.current
    val host = remember(context) { AppWidgetHost(context, WIDGET_HOST_ID) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, host) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> runCatching { host.startListening() }
                Lifecycle.Event.ON_STOP -> runCatching { host.stopListening() }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return host
}

/**
 * One hosted widget.
 *
 * The system owns the view; this only asks the host for it and hands it a size. When the widget's
 * app has been uninstalled, `createView` throws and the row says so instead of leaving a hole.
 */
@Composable
fun LauncherWidgetView(
    host: AppWidgetHost,
    widget: PlacedWidget,
    handle: ReorderHandle,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val info = remember(widget.appWidgetId) {
        runCatching { manager.getAppWidgetInfo(widget.appWidgetId) }.getOrNull()
    }
    // The view outlives a recomposition, so it reads the row's current handle rather than the one
    // that happened to exist when it was created.
    val currentHandle = rememberUpdatedState(handle)
    // The slot has to be the size the widget asked for before the widget has drawn anything.
    // Without this the row measures to zero until the provider's first update arrives, which on
    // a fresh placement looks exactly like a widget that was never added.
    val density = LocalDensity.current
    val heightDp = remember(widget.appWidgetId, info) {
        val minHeight = info?.minHeight ?: 0
        with(density) { minHeight.dp.coerceAtLeast(FALLBACK_WIDGET_HEIGHT) }
    }

    AndroidView(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = heightDp),
        factory = { viewContext ->
            val child = runCatching { host.createView(viewContext, widget.appWidgetId, info) }
                .getOrElse { missingWidgetView(viewContext, widget.label) }
            WidgetHoldHost(viewContext).apply {
                addView(
                    child,
                    FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT,
                    ),
                )
                onLift = { currentHandle.value.lift() }
                onMove = { dy -> currentHandle.value.move(dy) }
                onDrop = { dy -> currentHandle.value.drop(dy) }
                onMenu = { currentHandle.value.menu() }
            }
        },
        // The host view owns its own RemoteViews and its own updates; nothing is pushed from
        // here once it has been created for this id.
    )
}

private fun missingWidgetView(context: Context, label: String) =
    android.widget.TextView(context).apply {
        text = context.getString(R.string.widget_missing, label)
        setTextColor(0xFFC9C5D0.toInt())
        val padding = (16 * context.resources.displayMetrics.density).toInt()
        setPadding(padding, padding, padding, padding)
    }

/** True when the widget's provider is still installed; a stale id cannot be drawn. */
fun PlacedWidget.isAvailable(context: Context): Boolean = runCatching {
    AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId) != null
}.getOrDefault(false)

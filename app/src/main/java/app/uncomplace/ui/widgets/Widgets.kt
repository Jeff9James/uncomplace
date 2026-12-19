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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.uncomplace.R
import app.uncomplace.data.PlacedWidget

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
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val info = remember(widget.appWidgetId) {
        runCatching { manager.getAppWidgetInfo(widget.appWidgetId) }.getOrNull()
    }

    AndroidView(
        modifier = modifier.fillMaxWidth(),
        factory = { viewContext ->
            runCatching { host.createView(viewContext, widget.appWidgetId, info) }
                .getOrElse { missingWidgetView(viewContext, widget.label) }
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

/**
 * The picker: every widget the installed apps offer.
 *
 * Binding is the system's decision, not ours: a third-party launcher cannot bind a widget on its
 * own, so when the direct attempt is refused the caller is handed the ids and shows the system's
 * allow dialog.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WidgetPickerSheet(
    host: AppWidgetHost,
    onBound: (PlacedWidget) -> Unit,
    onNeedsSystemBind: (appWidgetId: Int, provider: AppWidgetProviderInfo) -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val manager = remember(context) { AppWidgetManager.getInstance(context) }
    val providers = remember(context) {
        runCatching { manager.installedProviders }
            .getOrDefault(emptyList())
            .sortedBy { info -> info.loadLabel(context.packageManager).toString().lowercase() }
    }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = stringResource(R.string.widget_picker_title),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 8.dp),
            )
            if (providers.isEmpty()) {
                Text(
                    text = stringResource(R.string.widget_picker_empty),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(20.dp),
                )
            }
            LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                items(providers, key = { it.provider.flattenToString() }) { info ->
                    val label = info.loadLabel(context.packageManager).toString()
                    ListItem(
                        modifier = Modifier.clickable {
                            val appWidgetId = host.allocateAppWidgetId()
                            val bound = runCatching {
                                manager.bindAppWidgetIdIfAllowed(appWidgetId, info.provider)
                            }.getOrDefault(false)
                            if (bound) {
                                onBound(
                                    PlacedWidget(
                                        appWidgetId = appWidgetId,
                                        provider = info.provider,
                                        label = label,
                                        onDrawer = false,
                                    ),
                                )
                                onDismiss()
                            } else {
                                onNeedsSystemBind(appWidgetId, info)
                            }
                        },
                        supportingContent = {
                            Text(
                                text = info.provider.packageName,
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                    ) {
                        Text(text = label, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        }
    }
}

/** The row that names a widget and lets it go. */
@Composable
fun WidgetHeader(
    label: String,
    onRemove: () -> Unit,
    onMoveToDrawer: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    ListItem(
        modifier = modifier.fillMaxWidth(),
        supportingContent = {
            Text(
                text = stringResource(R.string.widget_remove),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.clickable(onClick = onRemove),
            )
        },
        trailingContent = {
            onMoveToDrawer?.let { move ->
                Text(
                    text = stringResource(R.string.widget_move),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable(onClick = move),
                )
            }
        },
    ) {
        Text(text = label, style = MaterialTheme.typography.labelMedium)
    }
}

/** True when the widget's provider is still installed; a stale id cannot be drawn. */
fun PlacedWidget.isAvailable(context: Context): Boolean = runCatching {
    AppWidgetManager.getInstance(context).getAppWidgetInfo(appWidgetId) != null
}.getOrDefault(false)

package app.uncomplace.flow

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.MediaStore
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.hypot
import app.uncomplace.ui.components.ControlRow
import app.uncomplace.ui.theme.UncomplaceTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The drawer itself, as a real activity rather than a window of the service: it gets the app's
 * theme, the system's back gesture, and a lifecycle, none of which a window drawn by a service
 * has. It is translucent, so the app underneath stays visible and the drawer reads as an overlay.
 */
class FlowDrawerActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = FlowStore(this)
        val clipboard = ClipboardHistory(this)
        setContent {
            UncomplaceTheme {
                FlowDrawerScreen(
                    store = store,
                    clipboard = clipboard,
                    onDismiss = { finish() },
                    onRun = { rule -> FlowRuntime.runNow(this, rule) },
                    onStroke = { points ->
                        FlowRuntime.dispatch(this, FlowEvent(FlowEvent.STROKE, stroke = points))
                    },
                    onHold = { millis ->
                        FlowRuntime.dispatch(this, FlowEvent(FlowEvent.HOLD, heldMillis = millis))
                    },
                    onSwipe = { direction ->
                        FlowRuntime.dispatch(this, FlowEvent(FlowEvent.SWIPE, direction = direction))
                    },
                )
            }
        }
    }
}

/** A media item the drawer can open. The name is the file's own name, never a guess. */
data class RecentMedia(val uri: Uri, val name: String)

@Composable
fun FlowDrawerScreen(
    store: FlowStore,
    clipboard: ClipboardHistory,
    onDismiss: () -> Unit,
    onRun: (FlowRule) -> Unit,
    onStroke: (List<FlowPoint>) -> Unit,
    onHold: (Int) -> Unit = {},
    onSwipe: (String) -> Unit = {},
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rules = store.drawerRules()
    val media by produceState(initialValue = emptyList<RecentMedia>()) {
        value = withContext(Dispatchers.IO) { recentMedia(context) }
    }
    var strokePoints by remember { mutableStateOf<List<Offset>>(emptyList()) }
    var dragStartedAt by remember { mutableStateOf(0L) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            // The drawer's own ground, as the person set it: how dark, how much it blurs what is
            // behind it, and how far it dims the app underneath. All three were fixed numbers
            // before this, which is a decision made for them rather than by them.
            .background(Color.Black.copy(alpha = store.drawerOpacity / 100f))
            .then(
                if (store.drawerBlur > 0) {
                    Modifier.blur(store.drawerBlur.dp)
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onDismiss),
    ) {
        Surface(
            modifier = Modifier
                .align(if (store.edge == "left") Alignment.CenterStart else Alignment.CenterEnd)
                .widthIn(max = 360.dp)
                .fillMaxWidth(0.9f)
                .padding(vertical = 96.dp)
                .clickable(enabled = false) {},
            shape = RoundedCornerShape(28.dp),
            tonalElevation = 3.dp,
        ) {
            LazyColumn(modifier = Modifier.padding(vertical = 8.dp)) {
                item {
                    Text(
                        text = "Action Center",
                        style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                    )
                }
                if (rules.isEmpty()) {
                    item {
                        Text(
                            text = "No rule opens from the handle yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp),
                        )
                    }
                }
                items(rules, key = { it.id }) { rule ->
                    ControlRow(
                        modifier = Modifier.clickable {
                            onRun(rule)
                            onDismiss()
                        },
                        supporting = {
                            Text(
                                text = rule.actions.joinToString(" → ") { it.label() },
                                style = MaterialTheme.typography.bodySmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    ) {
                        Text(text = rule.name, style = MaterialTheme.typography.bodyLarge)
                    }
                }

                item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
                item {
                    Text(
                        text = "Draw a gesture",
                        style = MaterialTheme.typography.titleSmall,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                    )
                }
                item {
                    // The pad records the stroke, and the engine decides which rule it belongs to.
                    // Nothing is recognised here, so a stroke that matches nothing simply does
                    // nothing, which is the honest result.
                    val ink = MaterialTheme.colorScheme.primary
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .padding(horizontal = 20.dp, vertical = 8.dp)
                            .background(
                                MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                                RoundedCornerShape(16.dp),
                            )
                            .pointerInput(Unit) {
                                detectTapGestures(
                                    onLongPress = { _ ->
                                        // The hold length is Compose's own long-press timeout,
                                        // which is what the gesture actually waited for.
                                        onHold(android.view.ViewConfiguration.getLongPressTimeout())
                                        onDismiss()
                                    },
                                )
                            }
                            .pointerInput(Unit) {
                                detectDragGestures(
                                    onDragStart = {
                                        strokePoints = listOf(it)
                                        dragStartedAt = System.currentTimeMillis()
                                    },
                                    onDragEnd = {
                                        val points = strokePoints
                                        strokePoints = emptyList()
                                        if (points.size > 1) {
                                            val width = size.width.toFloat().coerceAtLeast(1f)
                                            val height = size.height.toFloat().coerceAtLeast(1f)
                                            // A straight short drag is a swipe, and it is offered
                                            // as one: the first and last points say the direction
                                            // and nothing in between wandered far from the line.
                                            val direction = swipeDirection(points, width, height)
                                            if (direction != null) {
                                                onSwipe(direction)
                                            } else {
                                                onStroke(points.map { FlowPoint(it.x / width, it.y / height) })
                                            }
                                            onDismiss()
                                        }
                                    },
                                    onDragCancel = { strokePoints = emptyList() },
                                ) { change, _ ->
                                    strokePoints = strokePoints + change.position
                                }
                            },
                    ) {
                        if (strokePoints.size > 1) {
                            val path = Path().apply {
                                moveTo(strokePoints.first().x, strokePoints.first().y)
                                strokePoints.drop(1).forEach { lineTo(it.x, it.y) }
                            }
                            drawPath(path, ink, style = Stroke(width = 6f))
                        }
                    }
                }

                if (clipboard.entries.isNotEmpty()) {
                    item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 20.dp, end = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text("Clipboard", style = MaterialTheme.typography.titleSmall)
                            TextButton(onClick = { clipboard.clear() }) { Text("Clear") }
                        }
                    }
                    items(clipboard.entries.take(8), key = { it }) { entry ->
                        ControlRow(
                            modifier = Modifier.clickable {
                                val manager = context.getSystemService(
                                    android.content.ClipboardManager::class.java,
                                )
                                manager?.setPrimaryClip(
                                    android.content.ClipData.newPlainText("uncomplace", entry),
                                )
                                onDismiss()
                            },
                            supporting = {
                                Text(
                                    text = entry,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        ) { }
                    }
                }

                if (media.isNotEmpty()) {
                    item { HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp)) }
                    item {
                        Text(
                            text = "Recent media",
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
                        )
                    }
                    items(media, key = { it.uri.toString() }) { item ->
                        ControlRow(
                            modifier = Modifier.clickable {
                                val intent = Intent(Intent.ACTION_VIEW, item.uri)
                                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                runCatching { context.startActivity(intent) }
                                onDismiss()
                            },
                            supporting = {
                                Text(
                                    text = item.name,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                            trailing = {
                                // Opening a recent picture was the only thing the drawer could
                                // do with it. Sharing is the other half, and it is the phone's own
                                // chooser rather than a list this app keeps.
                                TextButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "image/*"
                                            putExtra(Intent.EXTRA_STREAM, item.uri)
                                            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        }
                                        runCatching {
                                            context.startActivity(
                                                Intent.createChooser(share, item.name),
                                            )
                                        }
                                        onDismiss()
                                    },
                                ) {
                                    Text("Share")
                                }
                            },
                        ) { }
                    }
                }

                item { Spacer(Modifier.height(12.dp)) }
                item {
                    TextButton(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        onClick = {
                            scope.launch { onDismiss() }
                        },
                    ) {
                        Text("Close")
                    }
                }
            }
        }
    }
}

/**
 * The last few images and videos the phone knows about, newest first. This is the same list the
 * system's picker shows, read from MediaStore with the read permission the person granted; an
 * empty list means the permission is not granted or nothing has been saved.
 */
private fun recentMedia(context: android.content.Context, limit: Int = 6): List<RecentMedia> {
    val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
    } else {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    }
    val projection = arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DISPLAY_NAME)
    val sort = "${MediaStore.Images.Media.DATE_ADDED} DESC"
    return runCatching {
        context.contentResolver.query(collection, projection, null, null, sort)?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media._ID)
            val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Images.Media.DISPLAY_NAME)
            val items = ArrayList<RecentMedia>(limit)
            while (cursor.moveToNext() && items.size < limit) {
                val uri = Uri.withAppendedPath(collection, cursor.getLong(idColumn).toString())
                items += RecentMedia(uri, cursor.getString(nameColumn).orEmpty())
            }
            items
        }.orEmpty()
    }.getOrDefault(emptyList())
}

/**
 * Which way a drag went, or null when it is not a straight swipe.
 *
 * A swipe is a short, straight line: the last point is far enough from the first to mean it, and
 * no point strays far from the line between them. Anything else is a drawn stroke, which is a
 * different trigger and must not be mistaken for one.
 */
private fun swipeDirection(points: List<Offset>, width: Float, height: Float): String? {
    if (points.size < 2) return null
    val first = points.first()
    val last = points.last()
    val dx = (last.x - first.x) / width
    val dy = (last.y - first.y) / height
    if (hypot(dx, dy) < SWIPE_MIN_FRACTION) return null
    val straight = points.all { point ->
        val px = (point.x - first.x) / width
        val py = (point.y - first.y) / height
        // Distance from the straight line, in fractions of the pad.
        kotlin.math.abs(px * dy - py * dx) / hypot(dx, dy) < SWIPE_STRAIGHTNESS
    }
    if (!straight) return null
    return if (kotlin.math.abs(dx) > kotlin.math.abs(dy)) {
        if (dx > 0) "right" else "left"
    } else {
        if (dy > 0) "down" else "up"
    }
}

/** How far a drag has to go, in fractions of the pad, before it is a swipe. */
private const val SWIPE_MIN_FRACTION = 0.18f

/** How far a point may stray from the straight line and still count as a swipe. */
private const val SWIPE_STRAIGHTNESS = 0.12f

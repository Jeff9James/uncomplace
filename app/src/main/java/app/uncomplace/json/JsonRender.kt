package app.uncomplace.json

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.foundation.Image
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.uncomplace.ui.widgets.appIcon

/**
 * Draws a document.
 *
 * There is exactly one renderer, and everything a document can draw is a case in it. That is what
 * keeps a JSON app and a JSON widget the same thing at different sizes, and it is why a document
 * cannot draw a number that did not come from [Facts]: the only place text gets its value is
 * [Facts.fill], and the only place a bar gets its value is [Facts.number].
 */
@Composable
fun JsonContent(
    node: UiNode,
    facts: Facts,
    onAction: (List<JsonAction>) -> Unit,
    modifier: Modifier = Modifier,
) {
    when (node) {
        is UiNode.Text -> {
            Text(
                text = facts.fill(node.text),
                modifier = modifier,
                fontSize = node.size.sp,
                fontWeight = if (node.bold) FontWeight.Bold else FontWeight.Normal,
                fontFamily = if (node.mono) app.uncomplace.ui.theme.PixelType.family else FontFamily.Default,
                color = textColor(node.color),
                textAlign = when (node.align) {
                    "center" -> TextAlign.Center
                    "end" -> TextAlign.End
                    else -> TextAlign.Start
                },
                maxLines = node.maxLines,
                overflow = TextOverflow.Ellipsis,
            )
        }

        is UiNode.Icon -> {
            val context = LocalContext.current
            val bitmap = remember(node.app) { runCatching { appIcon(context, node.app) }.getOrNull() }
            if (bitmap != null) {
                Image(
                    bitmap = bitmap,
                    contentDescription = null,
                    modifier = modifier.size(node.size.dp),
                )
            }
        }

        is UiNode.WebText -> {
            // Read once per url, on the IO dispatcher, and never on the frame that draws it. A
            // failure shows the label the widget gave, not an error, because a widget is a
            // glance and a stack trace is not.
            val ink = textColor(node.color)
            val text by produceState(initialValue = "", node.url) {
                value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                    runCatching {
                        val connection = java.net.URL(node.url).openConnection()
                            as java.net.HttpURLConnection
                        connection.connectTimeout = 4000
                        connection.readTimeout = 4000
                        connection.requestMethod = "GET"
                        connection.setRequestProperty("Accept", "text/plain, text/html")
                        val body = connection.inputStream.bufferedReader().use { reader ->
                            val buffer = CharArray(4096)
                            val read = reader.read(buffer)
                            if (read <= 0) "" else String(buffer, 0, read)
                        }
                        connection.disconnect()
                        val answer = if (node.path.isBlank()) {
                            body
                        } else {
                            fieldPath(body, node.path)
                        }
                        answer
                            .replace(Regex("<[^>]*>"), " ")
                            .replace(Regex("\\s+"), " ")
                            .trim()
                            .take(node.maxChars)
                    }.getOrDefault("")
                }
            }
            Text(
                text = text.ifBlank { node.label },
                modifier = modifier,
                fontSize = node.size.sp,
                color = ink,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }

        is UiNode.Preview -> {
            val surface = androidx.compose.runtime.remember {
                androidx.compose.runtime.mutableStateOf<android.view.TextureView?>(null)
            }
            val context = LocalContext.current
            val live = LiveOps.active?.verb == "camera.preview"
            androidx.compose.ui.viewinterop.AndroidView(
                factory = { ctx ->
                    android.view.TextureView(ctx).also { view -> surface.value = view }
                },
                modifier = modifier
                    .fillMaxWidth()
                    .height(node.height.dp)
                    .clip(RoundedCornerShape(node.corner.dp))
                    .clickable {
                        if (live) {
                            LiveOps.stop()
                        } else {
                            surface.value?.let { view -> LiveOps.preview(context, view) }
                        }
                    },
            )
            if (!live) {
                Text(
                    text = node.label,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        is UiNode.Camera -> {
            val capture = LocalCameraCapture.current
            val resolver = LocalContext.current.contentResolver
            val uri = facts.state[node.stateKey]
            val shot by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                initialValue = null,
                uri,
            ) {
                value = uri?.let { stored ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            val stream = resolver.openInputStream(android.net.Uri.parse(stored))
                            stream?.use { android.graphics.BitmapFactory.decodeStream(it) }
                                ?.asImageBitmap()
                        }.getOrNull()
                    }
                }
            }
            val taken = shot
            if (taken != null) {
                Image(
                    bitmap = taken,
                    contentDescription = node.label,
                    contentScale = ContentScale.Crop,
                    modifier = modifier
                        .fillMaxWidth()
                        .height(node.height.dp)
                        .clip(RoundedCornerShape(node.corner.dp))
                        .clickable(enabled = capture != null) { capture?.invoke(node.stateKey) },
                )
            } else {
                Text(
                    text = node.label,
                    modifier = modifier
                        .fillMaxWidth()
                        .height(node.height.dp)
                        .clip(RoundedCornerShape(node.corner.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = capture != null) { capture?.invoke(node.stateKey) }
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        is UiNode.Photo -> {
            val picker = LocalPhotoPicker.current
            val resolver = LocalContext.current.contentResolver
            val uri = facts.state[node.stateKey]
            val picture by androidx.compose.runtime.produceState<androidx.compose.ui.graphics.ImageBitmap?>(
                initialValue = null,
                uri,
            ) {
                value = uri?.let { stored ->
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                        runCatching {
                            val stream = resolver.openInputStream(android.net.Uri.parse(stored))
                            stream?.use { android.graphics.BitmapFactory.decodeStream(it) }
                                ?.asImageBitmap()
                        }.getOrNull()
                    }
                }
            }
            val shown = picture
            if (shown != null) {
                Image(
                    bitmap = shown,
                    contentDescription = node.label,
                    contentScale = ContentScale.Crop,
                    modifier = modifier
                        .fillMaxWidth()
                        .height(node.height.dp)
                        .clip(RoundedCornerShape(node.corner.dp))
                        .clickable(enabled = picker != null) { picker?.invoke(node.stateKey) },
                )
            } else {
                Text(
                    text = node.label,
                    modifier = modifier
                        .fillMaxWidth()
                        .height(node.height.dp)
                        .clip(RoundedCornerShape(node.corner.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .clickable(enabled = picker != null) { picker?.invoke(node.stateKey) }
                        .padding(12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        is UiNode.Progress -> {
            val value = (facts.number(node.bind) ?: 0f).coerceIn(0f, node.max.toFloat())
            LinearProgressIndicator(
                progress = { value / node.max.toFloat() },
                modifier = modifier
                    .fillMaxWidth()
                    .height(node.height.dp),
                color = textColor(node.color),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
        }

        is UiNode.Gate -> if (facts.holds(node.condition) != node.negate) {
            JsonContent(node.child, facts, onAction, modifier)
        }

        is UiNode.Badge -> Box(
            modifier = modifier
                .background(background("surfaceHigh"), RoundedCornerShape(6.dp))
                .padding(horizontal = 6.dp, vertical = 2.dp),
        ) {
            Text(
                text = facts.fill(node.text),
                fontSize = 11.sp,
                color = textColor(node.tone),
                fontFamily = app.uncomplace.ui.theme.PixelType.family,
            )
        }

        is UiNode.Ring -> {
            val value = (facts.number(node.bind) ?: 0f).coerceIn(0f, 100f)
            androidx.compose.material3.CircularProgressIndicator(
                progress = { value / 100f },
                modifier = modifier.size(node.size.dp),
                color = textColor(node.color),
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
                strokeWidth = 6.dp,
            )
        }

        is UiNode.Header -> Column(modifier = modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.title,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = app.uncomplace.ui.theme.PixelType.family,
                    )
                    if (node.subtitle.isNotBlank()) {
                        Text(
                            text = node.subtitle,
                            fontSize = 12.sp,
                            color = textColor("muted"),
                            fontFamily = app.uncomplace.ui.theme.PixelType.family,
                        )
                    }
                }
                if (node.actionGlyph.isNotBlank()) {
                    Text(
                        text = node.actionGlyph,
                        fontSize = 18.sp,
                        modifier = Modifier.tap(node.tap, onAction),
                    )
                }
            }
        }

        is UiNode.Divider -> HorizontalDivider(
            modifier = modifier.fillMaxWidth(),
            thickness = 1.dp,
            color = textColor(node.color),
        )

        is UiNode.Spacer -> Box(modifier = modifier.size(node.size.dp))

        is UiNode.Box -> Box(
            modifier = modifier
                .then(
                    if (node.shadow > 0) {
                        Modifier.shadow(node.shadow.dp, RoundedCornerShape(node.corner.dp))
                    } else {
                        Modifier
                    },
                )
                .background(
                    color = background(node.background),
                    shape = RoundedCornerShape(node.corner.dp),
                )
                .then(
                    if (node.border) {
                        Modifier.border(
                            width = 1.dp,
                            color = textColor(node.borderColor),
                            shape = RoundedCornerShape(node.corner.dp),
                        )
                    } else {
                        Modifier
                    },
                )
                .padding(node.padding.dp)
                .tap(node.tap, onAction),
        ) {
            Column { node.children.forEach { child -> JsonContent(child, facts, onAction) } }
        }

        is UiNode.Row -> Row(
            modifier = modifier
                .fillMaxWidth()
                .panel(node)
                .tap(node.tap, onAction),
            horizontalArrangement = Arrangement.spacedBy(node.gap.dp),
            verticalAlignment = vertical(node.align),
        ) {
            node.children.forEach { child ->
                // A row is as wide as the screen and no wider. Anything that can shrink must
                // shrink inside its own bounds rather than run off the edge: a text child with
                // no weight of its own takes what is left and ellipsizes there.
                when {
                    child.layoutWeight > 0f -> Weighted(child) { JsonContent(child, facts, onAction) }
                    child is UiNode.Text ->
                        Box(modifier = Modifier.weight(1f, fill = false)) {
                            JsonContent(child, facts, onAction)
                        }
                    else -> JsonContent(child, facts, onAction)
                }
            }
        }

        is UiNode.Column -> Column(
            modifier = modifier
                .fillMaxWidth()
                .panel(node)
                .tap(node.tap, onAction),
            verticalArrangement = Arrangement.spacedBy(node.gap.dp),
            horizontalAlignment = horizontal(node.align),
        ) {
            node.children.forEach { child ->
                Weighted(child) { JsonContent(child, facts, onAction) }
            }
        }

        is UiNode.Grid -> Column(
            modifier = modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(node.gap.dp),
        ) {
            node.children.chunked(node.columns).forEach { row ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(node.gap.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    row.forEach { child ->
                        Weighted(child, fill = 1f) { JsonContent(child, facts, onAction) }
                    }
                    repeat(node.columns - row.size) {
                        Box(modifier = Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

/**
 * A child that asked for a share of the row. Inside a row or a column only: weight outside a
 * scope is not a thing Compose has, so a weighted child is wrapped in a box that carries it.
 */
@Composable
private fun androidx.compose.foundation.layout.RowScope.Weighted(
    node: UiNode,
    fill: Float? = null,
    content: @Composable () -> Unit,
) {
    val weight = fill ?: node.layoutWeight
    if (weight > 0f) {
        Box(modifier = Modifier.weight(weight)) { content() }
    } else {
        content()
    }
}

@Composable
private fun androidx.compose.foundation.layout.ColumnScope.Weighted(
    node: UiNode,
    fill: Float? = null,
    content: @Composable () -> Unit,
) {
    val weight = fill ?: node.layoutWeight
    if (weight > 0f) {
        Box(modifier = Modifier.weight(weight)) { content() }
    } else {
        content()
    }
}

private val UiNode.layoutWeight: Float
    get() = when (this) {
        is UiNode.Text -> weight
        is UiNode.Icon -> weight
        is UiNode.Progress -> weight
        is UiNode.Box -> weight
        is UiNode.Row -> weight
        is UiNode.Column -> weight
        is UiNode.Grid -> weight
        is UiNode.Gate -> child.layoutWeight
        else -> 0f
    }

@Composable
private fun textColor(role: String): Color = when (role) {
    "muted" -> MaterialTheme.colorScheme.onSurfaceVariant
    "accent" -> MaterialTheme.colorScheme.primary
    "primary" -> MaterialTheme.colorScheme.primary
    "onPrimary" -> MaterialTheme.colorScheme.onPrimary
    "background" -> MaterialTheme.colorScheme.background
    "outline" -> MaterialTheme.colorScheme.outline
    else -> MaterialTheme.colorScheme.onSurface
}

/**
 * A panel behind a node.
 *
 * The theme sets every surface container role to the same colour as the surface itself, so a card
 * drawn with `surfaceContainer` is invisible on every themeset. A tint of the theme's own ink is
 * what reads as a raised panel on a light ground and on a dark one, and it follows whatever
 * palette the theme carries.
 */
@Composable
private fun background(role: String): Color = when (role) {
    "surface" -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    "surfaceHigh" -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    // A card is a real surface, not a tint: an app that sets its own palette gets the colour it
    // asked for, which is what makes a remake able to look like the app it copies.
    "card" -> MaterialTheme.colorScheme.surface
    "cardHigh" -> MaterialTheme.colorScheme.surfaceVariant
    "accent" -> MaterialTheme.colorScheme.primary
    "primary" -> MaterialTheme.colorScheme.primaryContainer
    "outline" -> MaterialTheme.colorScheme.outlineVariant
    else -> Color.Transparent
}

private fun vertical(align: String): Alignment.Vertical = when (align) {
    "start" -> Alignment.Top
    "end" -> Alignment.Bottom
    else -> Alignment.CenterVertically
}

private fun horizontal(align: String): Alignment.Horizontal = when (align) {
    "center" -> Alignment.CenterHorizontally
    "end" -> Alignment.End
    else -> Alignment.Start
}

/** A container's own panel: the tint, the corners and the padding it asked for. */
@Composable
private fun Modifier.panel(node: UiNode): Modifier = when (node) {
    is UiNode.Row -> this
        .background(background(node.background), RoundedCornerShape(node.corner.dp))
        .padding(node.padding.dp)
    is UiNode.Column -> this
        .background(background(node.background), RoundedCornerShape(node.corner.dp))
        .padding(node.padding.dp)
    else -> this
}

private fun Modifier.tap(actions: List<JsonAction>, onAction: (List<JsonAction>) -> Unit): Modifier =
    if (actions.isEmpty()) this else this.clickable { onAction(actions) }

/**
 * One value out of a JSON answer, named by a dot path: `main.temp`, `items.0.name`.
 *
 * A document that reads a web API should get the number it wants, not the whole payload squeezed
 * into a text line. A path that does not resolve returns empty, so a changed API shows the node's
 * own label rather than a wall of JSON.
 */
private fun fieldPath(body: String, path: String): String {
    val root = runCatching { org.json.JSONObject(body) }.getOrNull()
        ?: runCatching { org.json.JSONArray(body) }.getOrNull()
        ?: return ""
    var current: Any? = root
    for (step in path.split('.').filter { it.isNotBlank() }) {
        current = when (val node = current) {
            is org.json.JSONObject -> if (node.has(step)) node.opt(step) else return ""
            is org.json.JSONArray -> step.toIntOrNull()
                ?.takeIf { it in 0 until node.length() }
                ?.let { node.opt(it) } ?: return ""
            else -> return ""
        }
    }
    return when (val value = current) {
        null, org.json.JSONObject.NULL -> ""
        is String -> value
        is Double -> if (value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else {
            String.format(java.util.Locale.US, "%.2f", value)
        }
        else -> value.toString()
    }
}

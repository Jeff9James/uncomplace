package app.uncomplace.capsule.cards

import android.content.Context
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap

/**
 * The faces the card kinds draw inside their tiles.
 *
 * A face is what a kind has instead of the plain name-and-line the strip falls back to. A shortcut
 * shows the app's own icon, because that is how a person recognises an app at a glance; a contact
 * shows their initial, because the address book's photograph needs a permission and a lookup the
 * card should not spend on a 64 dp tile.
 */
@Composable
fun ShortcutFace(card: CapsuleCard, modifier: Modifier) {
    val context = LocalContext.current
    val isApp = CardTargetType.fromId(card.targetType.ifBlank { null }) == CardTargetType.App
    val icon = remember(card.target, isApp) {
        if (isApp) appIconBitmap(context, card.target) else null
    }
    CardFaceRow(modifier = modifier, title = card.title, note = card.note) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
        }
    }
}

@Composable
fun ContactFace(card: CapsuleCard, modifier: Modifier) {
    CardFaceRow(
        modifier = modifier,
        title = card.title,
        note = card.note.ifBlank { card.target },
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.size(24.dp),
        ) {
            Text(
                text = card.title.trim().take(1).uppercase(),
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

@Composable
private fun CardFaceRow(
    modifier: Modifier,
    title: String,
    note: String,
    leading: @Composable () -> Unit,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier.padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        leading()
        Spacer(Modifier.width(8.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (note.isNotBlank()) {
                Text(
                    text = note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/**
 * The widget card's face: the widget itself, in a view host the capsule owns.
 *
 * A widget that cannot be created says so inside the tile instead of leaving a hole, and a
 * provider that refuses a window that is not an activity's draws its own error, which is the
 * provider's answer rather than something this app can fix.
 */
@Composable
fun WidgetFace(card: CapsuleCard, modifier: Modifier) {
    val context = LocalContext.current
    val id = card.target.toIntOrNull()
    if (id == null) {
        Text(
            text = "No widget chosen",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier.padding(12.dp),
        )
        return
    }
    val host = remember(context) { CapsuleWidgets.host(context) }
    key(card.target) {
        AndroidView(
            modifier = modifier,
            factory = { viewContext ->
                val info = CapsuleWidgets.info(viewContext, id)
                val child = runCatching { host.createView(viewContext, id, info) }.getOrElse {
                    android.widget.TextView(viewContext).apply {
                        text = "This widget cannot be drawn here"
                        setPadding(24, 24, 24, 24)
                    }
                }
                android.widget.FrameLayout(viewContext).apply {
                    addView(
                        child,
                        android.widget.FrameLayout.LayoutParams(
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                            android.widget.FrameLayout.LayoutParams.MATCH_PARENT,
                        ),
                    )
                }
            },
        )
    }
}

/** An app's launcher icon at the size a card draws, or null when it cannot be read. */
internal fun appIconBitmap(context: Context, packageName: String): ImageBitmap? = runCatching {
    context.packageManager.getApplicationIcon(packageName)
        .toBitmap(width = 96, height = 96)
        .asImageBitmap()
}.getOrNull()

/**
 * The toggles card's face: six switches, three to a row.
 *
 * Each chip is the whole target rather than the word inside it, and each one runs the one-handed
 * mode's own action, so a toggle that needs a grant reports it in that action's words instead of
 * looking broken here.
 */
@Composable
fun TogglesFace(card: CapsuleCard, modifier: Modifier) {
    val context = LocalContext.current
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (card.title.isNotBlank()) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        CapsuleToggles.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { (label, action) ->
                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable { app.uncomplace.onehanded.OneHandedRun.run(context, action) },
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }
    }
}

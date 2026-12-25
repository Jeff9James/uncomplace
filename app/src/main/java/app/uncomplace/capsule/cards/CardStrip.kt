package app.uncomplace.capsule.cards

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.R

/**
 * The person's own cards, drawn inside the capsule's expanded card when nothing is live.
 *
 * A card is a shortcut the person made or a template they dropped in. It is drawn at the width it
 * carries, in the style it carries, and a tap runs whatever its kind runs - which for the
 * shortcut kind is the app or the website it points at. A kind that only draws itself (a barcode
 * is read, not tapped) is drawn without a tap action rather than as a control that does nothing.
 *
 * The last tile opens the creator. It is in the row rather than in a menu because the creator is
 * the only place a card comes from, and a person who has just thought of one should not have to
 * hunt for it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardStrip(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val store = remember(context) { CardRuntime.store(context) }
    val runner = remember(context) { CardRunner(context) }
    val cards = store.cards

    Column(modifier = modifier.fillMaxWidth()) {
        if (cards.isEmpty()) {
            Text(
                text = "Your own cards live here: an app, a page, one tap from the capsule.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
        ) {
            cards.forEach { card ->
                val runnable = CardKinds.find(card.kind)?.run != null
                CardTile(
                    card = card,
                    onClick = if (runnable) {
                        { runner.run(card) }
                    } else {
                        null
                    },
                )
            }
            NewCardTile(onClick = { openCreator(context) })
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CardTile(card: CapsuleCard, onClick: (() -> Unit)?) {
    val colors = when (card.style) {
        CardStyle.Filled -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        )
        CardStyle.Tonal -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.secondaryContainer,
            contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
        )
        CardStyle.Outlined -> CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        )
    }
    val kind = CardKinds.find(card.kind)
    val modifier = Modifier
        .width(card.width.widthDp.dp)
        .height((kind?.cardHeightDp ?: 64).dp)
    val face = kind?.face
    val content: @Composable () -> Unit = {
        if (face != null) {
            face(card, Modifier.fillMaxSize())
        } else {
        Column(
            verticalArrangement = Arrangement.Center,
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 12.dp, vertical = 8.dp),
        ) {
            Text(
                text = card.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (card.note.isNotBlank()) {
                Text(
                    text = card.note,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        }
    }
    if (onClick == null) {
        Card(shape = MaterialTheme.shapes.small, colors = colors,
            shape = RoundedCornerShape(18.dp),
            modifier = modifier,
        ) {
            content()
        }
    } else {
        Card(shape = MaterialTheme.shapes.small, onClick = onClick,
            colors = colors,
            shape = RoundedCornerShape(18.dp),
            modifier = modifier,
        ) {
            content()
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NewCardTile(onClick: () -> Unit) {
    OutlinedCard(shape = MaterialTheme.shapes.small, onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .width(116.dp)
            .height(64.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .fillMaxHeight()
                .padding(horizontal = 12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_add),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
            Text(
                text = "New card",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * The creator is a real activity: it gets the app's theme, the system's back gesture and a
 * lifecycle, none of which a window drawn by a service has. The overlay holds the draw-over
 * permission, which is what lets it start an activity while an app is in front.
 */
internal fun openCreator(context: Context) {
    val intent = Intent(context, CardsActivity::class.java)
    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    context.startActivity(intent)
}

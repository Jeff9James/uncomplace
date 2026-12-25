package app.uncomplace.capsule.cards

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.R

/**
 * The card creator: the templates, the cards this install already has, and the editor.
 *
 * The page owns nothing but its own editing state. Every change goes through [CardStore], which is
 * the same store the capsule's overlay draws, so a saved card is in the capsule before this page
 * is closed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardsScreen(store: CardStore, onBack: () -> Unit) {
    var editing by remember { mutableStateOf<CardDraft?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cards") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            painter = painterResource(R.drawable.ic_arrow_back),
                            contentDescription = "Back",
                        )
                    }
                },
            )
        },
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(bottom = 32.dp),
        ) {
            Header("Templates")
            Text(
                text = "Ready-made cards. Pick one, point it at an app or a page, and it is in " +
                    "the capsule.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
            Spacer(Modifier.height(8.dp))
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp),
            ) {
                CardTemplates.available().forEach { template ->
                    TemplateTile(
                        template = template,
                        onClick = { editing = CardDraft.of(template) },
                    )
                }
            }

            Spacer(Modifier.height(20.dp))
            Header("Your cards")
            if (store.cards.isEmpty()) {
                Text(
                    text = "Nothing yet. A card is one tap from the capsule to the thing you " +
                        "open all day.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            store.cards.forEach { card ->
                CardRow(
                    card = card,
                    onEdit = { editing = CardDraft.of(card) },
                    onMove = { delta -> store.move(card.id, delta) },
                    onDelete = { store.remove(card.id) },
                )
            }
            Spacer(Modifier.height(12.dp))
            FilledTonalButton(
                onClick = { editing = CardDraft() },
                modifier = Modifier.padding(horizontal = 16.dp),
            ) {
                Text("New card")
            }

            Spacer(Modifier.height(20.dp))
            HorizontalDivider()
            Spacer(Modifier.height(12.dp))
            Text(
                text = "The cards show in the capsule when nothing is live: tap the pill, and " +
                    "they are the card. A tap opens what the card points at.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 16.dp),
            )
        }
    }

    editing?.let { draft ->
        CardEditorDialog(
            initial = draft,
            onDismiss = { editing = null },
            onSave = { finished ->
                val card = finished.toCard(store.newId())
                if (finished.id == null) {
                    store.add(card)
                } else {
                    store.replace(card)
                }
                editing = null
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TemplateTile(template: CardTemplate, onClick: () -> Unit) {
    Card(shape = MaterialTheme.shapes.small, onClick = onClick,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        ),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.width(184.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Text(
                text = template.name,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                text = template.blurb,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CardRow(
    card: CapsuleCard,
    onEdit: () -> Unit,
    onMove: (Int) -> Unit,
    onDelete: () -> Unit,
) {
    val kind = CardKinds.find(card.kind)
    ListItem(
        modifier = Modifier.clickable(onClick = onEdit),
        headlineContent = { Text(card.title.ifBlank { "Untitled card" }) },
        supportingContent = {
            val target = card.target.takeIf { it.isNotBlank() }
            val detail = listOfNotNull(kind?.label, target).joinToString(" · ")
            Text(
                text = if (detail.isEmpty()) "No target yet" else detail,
                style = MaterialTheme.typography.bodySmall,
            )
        },
        trailingContent = {
            Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                IconButton(onClick = { onMove(-1) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = "Move up",
                        modifier = Modifier.rotate(-90f),
                    )
                }
                IconButton(onClick = { onMove(1) }) {
                    Icon(
                        painter = painterResource(R.drawable.ic_chevron_right),
                        contentDescription = "Move down",
                        modifier = Modifier.rotate(90f),
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        painter = painterResource(R.drawable.ic_delete),
                        contentDescription = "Delete",
                    )
                }
            }
        },
    )
}

@Composable
private fun Header(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
    )
}

package app.uncomplace.capsule.general

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.capsule.CapsuleActivity
import app.uncomplace.capsule.cards.appIconBitmap

/**
 * The card for a notification the capsule had no card of its own for: the app's own icon, the app,
 * the title and the text. Tapping it opens what the notification was about.
 *
 * A private notification with no public version, on a locked phone, arrives here with an empty
 * title and text: the card then draws the icon and the app's name and nothing else, which is the
 * whole point of it being a separate row rather than a sentence that happened to be blank.
 */
@Composable
fun GeneralNotificationCard(activity: CapsuleActivity.Notification) {
    val context = LocalContext.current
    val icon = remember(activity.packageName) { appIconBitmap(context, activity.packageName) }

    Row(
        verticalAlignment = Alignment.Top,
        modifier = Modifier
            .fillMaxWidth()
            .clickable {
                GeneralNotifications.open(context, activity.key, activity.packageName)
            },
    ) {
        if (icon != null) {
            Image(
                bitmap = icon,
                contentDescription = null,
                modifier = Modifier
                    .size(22.dp)
                    .clip(RoundedCornerShape(6.dp)),
            )
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                text = activity.appLabel,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (activity.title.isNotBlank()) {
                Text(
                    text = activity.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            if (activity.text.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = activity.text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

package app.uncomplace.ui.components

import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext

/**
 * A picture the person picked, drawn behind the home screen.
 *
 * Sillby sells themes with custom artwork from its own store. This app has no store and no paid
 * tier by its own rule, so the artwork is the person's own image: they choose it from the gallery,
 * it is read once into memory, and it is drawn under the grid with a scrim so app names stay
 * readable. Nothing is downloaded, nothing is bought, and the picture never leaves the phone.
 *
 * Null or unreadable means nothing is drawn, and the theme's own ground shows through.
 */
@Composable
fun ArtworkBackdrop(
    uri: String?,
    modifier: Modifier = Modifier,
    scrim: Float = 0.45f,
) {
    if (uri.isNullOrBlank()) return
    val context = LocalContext.current
    val bitmap by produceState<androidx.compose.ui.graphics.ImageBitmap?>(
        initialValue = null,
        uri,
    ) {
        value = runCatching {
            context.contentResolver.openInputStream(Uri.parse(uri))?.use { stream ->
                BitmapFactory.decodeStream(stream)?.asImageBitmap()
            }
        }.getOrNull()
    }
    val image = bitmap ?: return
    Box(modifier = modifier.fillMaxSize()) {
        Image(
            bitmap = image,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize(),
        )
        // A picture behind a grid of names has to stay a picture, not a fight with the labels.
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = scrim.coerceIn(0f, 1f))),
        )
    }
}

package app.uncomplace.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import app.uncomplace.R
import app.uncomplace.ui.theme.LocalThemeset

/**
 * The search field a glass theme puts at the top of the home.
 *
 * Their gallery has one at the top of every page, and it is the surface that tells you what the
 * material is before any other: a wide pill with the photograph running through it, a magnifier at
 * one end and the page's own words at the other. Here it filters the app grid, so it is a control
 * that does something rather than a picture of one.
 */
@Composable
fun GlassSearchField(
    query: String,
    onQuery: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String,
    /** Told when the field takes or gives up focus, so a caller can open a search page on it. */
    onFocusChange: ((Boolean) -> Unit)? = null,
) {
    val glass = LocalThemeset.current.glass
    // Their search bar is a capsule: a pill, whatever its height.
    val shape = RoundedCornerShape(percent = 50)
    val backdrop = LocalLiquidBackdrop.current
    BasicTextField(
        value = query,
        onValueChange = onQuery,
        singleLine = true,
        textStyle = TextStyle(
            color = MaterialTheme.colorScheme.onSurface,
            fontSize = MaterialTheme.typography.bodyLarge.fontSize,
            letterSpacing = MaterialTheme.typography.bodyLarge.letterSpacing,
        ),
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .then(
                if (onFocusChange == null) Modifier
                else Modifier.onFocusChanged { onFocusChange(it.isFocused) },
            )
            .liquidGlass(glass = glass, shape = shape, backdrop = backdrop),
        decorationBox = { inner ->
            Row(
                // Their search bar's own numbers: 11dp at the start, 10dp at the end, a 22dp
                // magnifier in a 26dp box, then 4dp before the text.
                modifier = Modifier.fillMaxSize().padding(start = 11.dp, end = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_search),
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(26.dp).size(22.dp),
                )
                Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty()) {
                        Text(
                            text = placeholder,
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    inner()
                }
            }
        },
    )
}

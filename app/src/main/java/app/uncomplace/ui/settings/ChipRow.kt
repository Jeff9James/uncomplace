package app.uncomplace.ui.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.uncomplace.data.Control
import app.uncomplace.ui.components.ControlSurface
import app.uncomplace.ui.components.ControlText

/**
 * A row of choice chips that never squeezes one of them.
 *
 * The lock panel's Pages row and the pie's Shape row each had their own `Row`, and a `Row` gives
 * every child a share of a width that does not exist: on his 360dp screen the last chip was
 * squeezed to one character and "Notes" broke to one letter per line, then "Notch" clipped and
 * "Tab" wrapped. A chip carries its own label, so the row has to wrap, not shrink. FlowRow lets
 * each chip keep its intrinsic width and takes a second line when the first is full; the label is
 * single-line and never soft-wraps.
 *
 * One component for every row of chips, so the next page cannot invent its own and reintroduce it.
 */
@Composable
fun ChipRow(
    modifier: Modifier = Modifier,
    horizontalPadding: Int = 16,
    options: List<Pair<String, String>>,
    selected: String,
    onSelect: (String) -> Unit,
    multiSelected: Set<String>? = null,
    onToggle: ((String) -> Unit)? = null,
) {
    FlowRow(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPadding.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (id, label) ->
            // A chip is a control the theme has a rule for: a glass pod, a bracketed terminal
            // option, or a printed block. The row does not decide that, the theme does.
            ControlSurface(
                control = Control.SEGMENTED_CHIPS,
                modifier = Modifier.clickable {
                    if (onToggle != null) onToggle(id) else onSelect(id)
                },
            ) {
                ControlText(
                    control = Control.SEGMENTED_CHIPS,
                    text = label,
                    modifier = Modifier,
                )
            }
        }
    }
}

package app.uncomplace.ui.onehanded

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import app.uncomplace.data.OneHandedRingTheme
import app.uncomplace.data.OneHandedSetup

/**
 * The colours a ring theme draws with.
 *
 * [OneHandedRingTheme.EXPRESSIVE] is the ring as it has always been drawn, so it defers to the
 * three colour styles that already shipped: every saved setup keeps the look it had. A theme with a
 * form of its own brings its own palette, because a slab painted in the theme's surface colour is
 * not a slab.
 *
 * Read once per composition, not per frame: the canvas gets plain [OneHandedColors].
 */
@Composable
internal fun oneHandedRingColors(setup: OneHandedSetup): OneHandedColors =
    when (setup.ringTheme) {
        OneHandedRingTheme.EXPRESSIVE -> pieColors(setup)

        OneHandedRingTheme.GLASS -> {
            val scheme = MaterialTheme.colorScheme
            // A pane takes the colour behind it, so the wedges are the theme's own tint at low
            // alpha rather than a colour of their own. The selected wedge is the one solid
            // element: that is what makes the glass read as lit from behind.
            OneHandedColors(
                slice = scheme.primaryContainer.copy(alpha = 0.34f),
                selected = scheme.primary.copy(alpha = 0.88f),
                tile = Color.Transparent,
                selectedTile = Color.Transparent,
                hole = scheme.surface.copy(alpha = 0.42f),
                ink = scheme.onSurface,
                selectedInk = scheme.onPrimary,
                handle = scheme.onSurface,
                accent = scheme.primary,
            )
        }

        OneHandedRingTheme.MONOLITH -> {
            val scheme = MaterialTheme.colorScheme
            val dark = scheme.surface.luminance() < 0.5f
            // One mass, and it has to be a mass: a slab the colour of the wallpaper is a hole in
            // the screen, which is what a dark slab on a dark phone looked like when it was drawn
            // first. The stone is the opposite tone to the phone, and the ink goes the other way.
            val slab = if (dark) Color(0xFFE7E3DE) else Color(0xFF17171A)
            val ink = if (dark) Color(0xFF0C0C0E) else Color(0xFFF4F1EE)
            OneHandedColors(
                slice = slab.copy(alpha = 0.99f),
                // The selected wedge is a wash of ink on the stone, resolved to one colour here
                // rather than left translucent. A translucent wedge is composited against the
                // wallpaper, not against the stone beside it, so on a dark phone it drew a
                // near-black wedge in a light stone: the selected slice read as a missing one.
                selected = wash(slab, ink, 0.26f),
                tile = Color.Transparent,
                selectedTile = Color.Transparent,
                hole = slab,
                ink = ink,
                selectedInk = ink,
                handle = ink,
                accent = ink,
            )
        }

        OneHandedRingTheme.RETRO -> {
            // Paper and ink, the same on a light phone and a dark one: a printed sheet does not
            // change colour because the room got dark.
            val paper = Color(0xFFF2E6D2)
            val ink = Color(0xFF231A14)
            val coral = Color(0xFFE4674F)
            OneHandedColors(
                slice = paper,
                selected = coral,
                tile = Color.Transparent,
                selectedTile = Color.Transparent,
                hole = paper,
                ink = ink,
                selectedInk = paper,
                handle = ink,
                accent = coral,
            )
        }
    }

/** [over] laid on [under] at [alpha], as one opaque colour, so it does not depend on the wallpaper. */
private fun wash(under: Color, over: Color, alpha: Float): Color = Color(
    red = under.red * (1f - alpha) + over.red * alpha,
    green = under.green * (1f - alpha) + over.green * alpha,
    blue = under.blue * (1f - alpha) + over.blue * alpha,
)

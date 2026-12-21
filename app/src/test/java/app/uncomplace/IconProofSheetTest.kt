package app.uncomplace

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.uncomplace.data.IconArtwork
import app.uncomplace.data.IconStyle
import app.uncomplace.data.Palette
import app.uncomplace.fixtures.IconFixtures
import app.uncomplace.ui.components.IconComposition
import app.uncomplace.ui.components.IconGeometry
import app.uncomplace.ui.components.IconRender
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every icon shape the launcher can be handed, drawn at three cell sizes on two grounds.
 *
 * The faults on his screen were only visible beside each other: one icon's artwork shrunk inside
 * its plate, another's clipped by the mask, a ring around all of them. So this draws the whole
 * set at once - adaptive full bleed, adaptive with a transparent background, a legacy bitmap, a
 * legacy glyph with no foreground at all, and the placeholder a tile falls back to - at 48, 64
 * and 96 pixels, on a light ground and a dark one. One image, so a radius that disagrees anywhere
 * shows up as a radius that disagrees.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h1500dp-xhdpi")
class IconProofSheetTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val palette = Palette(
        background = Color(0xFF0B0F0C),
        surface = Color(0xFF121A14),
        onSurface = Color(0xFF8CF7A6),
        primary = Color(0xFFFF2E88),
        onPrimary = Color(0xFF20000C),
        secondary = Color(0xFF00E5FF),
        tertiary = Color(0xFFFFE14D),
    )

    private val plain = IconStyle(style = IconStyle.STYLE_PLAIN, shape = "rounded", cornerRadiusDp = 24f)

    private val sizes = listOf(48, 64, 96)

    /** A bitmap with a square mark in the middle, the shape an adaptive icon flattens to. */
    private fun mark(size: Int, markSide: Int, background: Int, mark: Int): Bitmap =
        Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888).also { bitmap ->
            Canvas(bitmap).drawColor(background)
            val inset = (size - markSide) / 2
            Canvas(bitmap).drawRect(
                inset.toFloat(),
                inset.toFloat(),
                (inset + markSide).toFloat(),
                (inset + markSide).toFloat(),
                Paint().apply { color = mark },
            )
        }

    private data class Shape(val name: String, val source: ImageBitmap, val glyph: ImageBitmap?)

    private fun shapes(): List<Shape> {
        val fullBleed = IconFixtures.adaptiveIconBitmap(144).asImageBitmap()
        val fullBleedGlyph = IconArtwork.foreground(IconFixtures.adaptiveIcon(), 144)
        val transparentBackground = mark(144, 144, AndroidColor.TRANSPARENT, AndroidColor.WHITE).asImageBitmap()
        val legacyBitmap = mark(144, 96, 0xFF2E7D32.toInt(), AndroidColor.WHITE).asImageBitmap()
        val legacyGlyph = IconFixtures.legacyGlyphBitmap(144).asImageBitmap()
        return listOf(
            Shape("adaptive full bleed", fullBleed, fullBleedGlyph),
            Shape("adaptive, clear background", transparentBackground, transparentBackground),
            Shape("legacy bitmap", legacyBitmap, null),
            Shape("legacy, no foreground", legacyGlyph, null),
            Shape("placeholder", IconRender.placeholder(), null),
        )
    }

    @Composable
    private fun Sheet(ground: Color, label: String) {
        Column(
            modifier = Modifier.background(ground).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(text = label, color = Color(0xFF808080), fontSize = 11.sp)
            shapes().forEach { shape ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    sizes.forEach { size ->
                        val drawn = IconComposition.render(
                            source = shape.source,
                            glyph = shape.glyph,
                            componentKey = shape.name + size,
                            icon = plain,
                            palette = palette,
                            plateColor = palette.surface,
                            sizePx = size,
                        )
                        Image(
                            bitmap = drawn,
                            contentDescription = null,
                            modifier = Modifier
                                .size(size.dp)
                                .clip(IconGeometry.shape(size.toFloat())),
                        )
                    }
                    Text(
                        text = shape.name + "  (" + sizes.joinToString(", ") + " px)",
                        color = Color(0xFF808080),
                        fontSize = 10.sp,
                    )
                }
            }
        }
    }

    @Test
    fun everyShapeAtEverySizeOnBothGrounds() {
        composeRule.setContent {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Sheet(Color(0xFFF2F0EB), "on a light ground")
                Sheet(Color(0xFF14100E), "on a dark ground")
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/icon-proof-sheet.png")
    }

    /**
     * The shape classes his own icons fall into, at the size the grid draws them.
     *
     * I cannot read Gmail's or Discord's icon files from here, so each of these is the geometry
     * those icons have: a full-bleed background layer with a mark that reaches the edge of the 72
     * safe zone, which is the case that was being clipped. Brave's is the other class - a mark
     * that reaches the canvas edge itself, which the mask is allowed to cut.
     */
    @Test
    fun theShapeClassesHisOwnIconsFallInto() {
        val size = 144
        val safeZone = (size * IconGeometry.SAFE_ZONE_FRACTION).toInt()
        val marks = listOf(
            Triple("Gmail, mark to the safe zone", safeZone, AndroidColor.WHITE),
            Triple("Discord, face to the safe zone", safeZone, 0xFFFFFFFF.toInt()),
            Triple("Camera, lens to the safe zone", safeZone, 0xFF000000.toInt()),
            Triple("Documents, stack to the safe zone", safeZone, 0xFF4CAF50.toInt()),
            Triple("Google, G to the safe zone", safeZone, 0xFF4285F4.toInt()),
            Triple("Gallery, flower to the safe zone", safeZone, 0xFFFF4081.toInt()),
            Triple("Brave, mark to the canvas edge", size, 0xFFFB542B.toInt()),
        )
        composeRule.setContent {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(12.dp)) {
                marks.forEach { (name, markSide, colour) ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        // The flattened adaptive icon: a dark plate with the mark drawn where the
                        // app draws it, inside the 72 safe zone.
                        val background = mark(size, markSide, 0xFF202020.toInt(), colour)
                        val glyph = mark(size, markSide, AndroidColor.TRANSPARENT, colour)
                        listOf(72, 96).forEach { cell ->
                            val drawn = IconComposition.render(
                                source = background.asImageBitmap(),
                                glyph = glyph.asImageBitmap(),
                                componentKey = name + cell,
                                icon = plain,
                                palette = palette,
                                plateColor = palette.surface,
                                sizePx = cell,
                            )
                            Image(
                                bitmap = drawn,
                                contentDescription = null,
                                modifier = Modifier.size(cell.dp),
                            )
                        }
                        Text(text = name, color = Color(0xFF808080), fontSize = 10.sp)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/icon-his-icons.png")
    }
}

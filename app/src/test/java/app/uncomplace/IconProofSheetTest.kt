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
}

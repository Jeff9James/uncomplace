package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.github.takahirom.roborazzi.captureRoboImage
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.IconStyle
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.theme.ThemeSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Where the glass material actually lands on a tile, measured in pixels.
 *
 * Jeff said on 26 Dec that the glass set is flat rounded squares, and two device captures plus the
 * theme render agreed with him: the artwork sat directly on the wallpaper with no rim between
 * them. The guard that decides it is one line in AppTile, `style == glass && glass.draws()`, and
 * the theme file says both are true, so what this test answers is what the drawn tile is rather
 * than what the JSON says.
 *
 * The two branches are distinguishable by geometry and nothing else. A glass tile draws the
 * artwork at `glyphScale` of the tile with the material around it, so the artwork's own colour
 * starts well inside the tile edge. Every other branch draws the artwork at the whole tile, so its
 * colour starts right after the tile's padding. This walks in from the tile's left edge at its
 * mid row and reports the distance to the first artwork pixel, beside the resolved style and the
 * resolved glass flag, so one run names which branch ran.
 *
 *     ./gradlew testDebugUnitTest --tests '*GlassTileProbeTest*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class GlassTileProbeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val glassTheme: Themeset
        get() = ThemesetStore(context).builtIns.first { it.id == Themeset.ID_LIQUID_GLASS }

    /** One app whose artwork is a single flat colour, so "the artwork starts here" is unambiguous. */
    private val probeApp = InstalledApp(
        componentName = ComponentName("app.probe", "Probe"),
        label = "Probe",
        icon = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { bitmap ->
            Canvas(bitmap).drawRect(
                0f, 0f, 144f, 144f,
                Paint().apply { color = ARTWORK },
            )
        }.asImageBitmap(),
        isSystemApp = false,
        artworkCoverage = 1f,
    )

    @Test
    fun theGlassThemeResolvesAndTheTileReportsWhichBranchDrewIt() {
        val theme = glassTheme
        // The data half. If this fails, the theme file or the parser is the fault and the drawing
        // code is innocent.
        assertEquals("the glass theme's icon style", IconStyle.STYLE_GLASS, theme.icon.style)
        assertTrue("the glass theme's material is enabled", theme.glass.draws())
        assertTrue("the material insets the artwork", theme.glass.glyphScale < 0.99f)

        val side = 72
        composeRule.setContent {
            ThemeSurface(theme) {
                Surface(color = GROUND, modifier = Modifier.fillMaxSize()) {
                    Box(modifier = Modifier.size(side.dp)) {
                        AppTile(
                            app = probeApp,
                            onClick = {},
                            onLongClick = {},
                            modifier = Modifier.testTag("probe"),
                            iconSizeDp = side,
                            labelLines = 1,
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val pixels = composeRule.onNodeWithTag("probe").captureToImage().toPixelMap()
        val density = composeRule.density.density
        val row = pixels.height / 2
        var firstArtwork = -1
        val samples = StringBuilder()
        for (x in 0 until pixels.width) {
            val colour = pixels[x, row]
            if (samples.length < 360) {
                samples.append(x).append(':')
                    .append((colour.red * 255).toInt()).append(',')
                    .append((colour.green * 255).toInt()).append(',')
                    .append((colour.blue * 255).toInt()).append(' ')
            }
            if (isArtwork(colour)) {
                firstArtwork = x
                break
            }
        }
        // The tile pads 4dp each side, and the icon is min(72dp, the cell) wide. A glass tile then
        // insets the artwork by half of what the glyph scale takes off; any other branch draws it
        // from the icon's edge.
        val paddingPx = 4 * density
        val iconPx = (side - 8) * density
        val glassInsetPx = paddingPx + iconPx * (1f - theme.glass.glyphScale) / 2f
        println(
            "GLASS PROBE style=${theme.icon.style} draws=${theme.glass.draws()} " +
                "glyphScale=${theme.glass.glyphScale} tileWidthPx=${pixels.width} row=$row " +
                "firstArtworkPx=$firstArtwork paddingPx=$paddingPx " +
                "glassInsetPx=$glassInsetPx samples=[$samples]",
        )
        // The picture is the evidence: a printed line does not leave the runner, and the renders
        // artifact does. One glass tile at 72dp, so the material's own pixels can be measured
        // afterwards rather than argued about.
        composeRule.onNodeWithTag("probe").captureRoboImage("../docs/screenshots/glass-probe.png")
        assertTrue(
            "no artwork pixel on the probe tile's mid row, so the tile did not draw at all",
            firstArtwork >= 0,
        )
        // And the material itself: the margin between the tile's edge and the artwork is glass,
        // so it cannot be the ground. This is the assertion that would have caught the fault the
        // frames kept showing: the glass was drawn, but at twice the tile's position, so every
        // pixel of the tile's own square was bare ground with the artwork in the middle of it.
        val marginX = firstArtwork - 6
        assertTrue("the probe tile has no margin left of the artwork", marginX > 0)
        val margin = pixels[marginX, row]
        val ground = pixels[0, row]
        val delta = maxOf(
            kotlin.math.abs((margin.red - ground.red) * 255).toInt(),
            kotlin.math.abs((margin.green - ground.green) * 255).toInt(),
            kotlin.math.abs((margin.blue - ground.blue) * 255).toInt(),
        )
        println("GLASS MARGIN at x=$marginX is ${margin.red},${margin.green},${margin.blue} " +
            "against ground ${ground.red},${ground.green},${ground.blue}, delta $delta")
        assertTrue(
            "the margin inside the tile is the ground colour, so the material is not on the tile",
            delta > 12,
        )
    }

    private fun isArtwork(colour: Color): Boolean {
        val r = (colour.red * 255).toInt()
        val g = (colour.green * 255).toInt()
        val b = (colour.blue * 255).toInt()
        return kotlin.math.abs(r - ARTWORK_R) < 24 &&
            kotlin.math.abs(g - ARTWORK_G) < 24 &&
            kotlin.math.abs(b - ARTWORK_B) < 24
    }

    private companion object {
        /** A dark navy, which is neither the ground nor anything the glass tint produces from it. */
        const val ARTWORK = 0xFF1B3A6B.toInt()
        const val ARTWORK_R = 0x1B
        const val ARTWORK_G = 0x3A
        const val ARTWORK_B = 0x6B
        val GROUND = Color(0xFFB8A88A)
    }
}

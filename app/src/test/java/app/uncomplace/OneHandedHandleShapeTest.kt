package app.uncomplace

import android.content.ComponentName
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedShape
import app.uncomplace.data.Themeset
import app.uncomplace.ui.onehanded.OneHandedLayer
import app.uncomplace.ui.theme.ThemeSurface
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every handle shape has to draw differently.
 *
 * He set the shape and the handle stayed a capsule, so this asks the drawing code directly: render
 * the layer once per shape and compare the pixels of the edge the handle lives on. Two shapes that
 * produce the same pixels are one shape with two names.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h400dp-xhdpi")
class OneHandedHandleShapeTest {

    @get:Rule
    val composeRule = createComposeRule()

    private fun apps(): List<InstalledApp> {
        val icon = android.graphics.Bitmap
            .createBitmap(24, 24, android.graphics.Bitmap.Config.ARGB_8888)
            .asImageBitmap()
        return listOf("Maps", "Gallery").map { name ->
            InstalledApp(
                componentName = ComponentName("app.uncomplace.fixture", name),
                label = name,
                icon = icon,
                isSystemApp = false,
                artworkCoverage = 1f,
                glyph = null,
            )
        }
    }

    /** The pixels of the right-hand strip of one shape's box, where its handle is drawn. */
    private fun stripOf(shape: OneHandedShape): IntArray {
        val pixels = composeRule.onNodeWithTag("shape-" + shape.id).captureToImage().toPixelMap()
        val out = IntArray(pixels.height * 40)
        var index = 0
        for (y in 0 until pixels.height) {
            for (x in pixels.width - 40 until pixels.width) {
                val pixel = pixels[x, y]
                out[index++] = (pixel.alpha * 255).toInt() shl 24 or
                    ((pixel.red * 255).toInt() shl 16) or
                    ((pixel.green * 255).toInt() shl 8) or
                    (pixel.blue * 255).toInt()
            }
        }
        return out
    }

    @Test
    fun everyShapeDrawsItsOwnHandle() {
        val shapes = listOf(
            OneHandedShape.SEMICIRCLE,
            OneHandedShape.CAPSULE,
            OneHandedShape.LINE,
            OneHandedShape.DOT,
        )
        composeRule.setContent {
            ThemeSurface(themeset = Themeset.Default) {
                Row {
                    shapes.forEach { shape ->
                        Box(
                            modifier = Modifier
                                // Four shapes have to fit the 360 dp window the test configures,
                                // or the last box is laid out off-screen and its capture throws.
                                .size(90.dp, 400.dp)
                                .testTag("shape-" + shape.id),
                        ) {
                            OneHandedLayer(
                                setup = OneHandedSetup.Default.copy(
                                    shape = shape,
                                    side = app.uncomplace.data.OneHandedSide.RIGHT,
                                ),
                                apps = apps(),
                                recent = emptyList(),
                                onLaunch = { _, _ -> },
                                onRecordLaunch = {},
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val capsule = stripOf(OneHandedShape.CAPSULE)
        listOf(OneHandedShape.SEMICIRCLE, OneHandedShape.LINE, OneHandedShape.DOT).forEach { shape ->
            val other = stripOf(shape)
            val different = other.indices.count { other[it] != capsule[it] }
            assertTrue(
                shape.id + " draws exactly the same pixels as capsule: the shape setting is not " +
                    "reaching the drawing code",
                different > 20,
            )
        }
    }
}

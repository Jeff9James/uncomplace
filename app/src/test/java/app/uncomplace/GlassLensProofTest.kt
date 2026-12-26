package app.uncomplace

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.GlassStyle
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.GlassBackdrop
import app.uncomplace.ui.components.LiquidGlassSurface
import app.uncomplace.ui.components.LocalGlassBackdrop
import app.uncomplace.ui.theme.ThemeSurface
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Does the material bend what is behind it?
 *
 * The question is not whether the shader contains a displacement, which it does, but whether a
 * pixel at the rim of a glass shape samples a different part of the wallpaper than the pixel
 * behind it does. That is answerable without a device and without an opinion: draw the same shape
 * over the same photo three times, once with the bend at zero, once with the theme's own bend, and
 * once with a bend four times as large, then compare the three. Any difference between the first
 * two is the lens, and where the difference sits says whether it is at the rim, which is right, or
 * across the whole shape, which is not.
 *
 * The absurd bend is there for a reason of its own: if a bend four times the theme's changes
 * nothing at all, the shader is not running in this harness and none of these frames says anything
 * about the phone, which is worth knowing before any of them is believed.
 *
 *     ./gradlew testDebugUnitTest --tests '*GlassLensProofTest*'
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class GlassLensProofTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val glassTheme: Themeset
        get() = ThemesetStore(context).builtIns.first { it.id == Themeset.ID_LIQUID_GLASS }

    /** The photo the launcher's own glass is meant to be drawn on. */
    private val wallpaper: Bitmap by lazy {
        context.assets.open("wallpapers/detail.png").use { BitmapFactory.decodeStream(it) }
    }

    @Test
    fun theSameShapeAtThreeBends() {
        val backdrop = GlassBackdrop(
            bitmap = wallpaper,
            blurred = null,
            scale = 1f,
            offsetX = 0f,
            offsetY = 0f,
        )
        val flat = glassTheme.glass.copy(bendDp = 0f)
        val theme = glassTheme.glass
        val absurd = glassTheme.glass.copy(bendDp = 88f)
        composeRule.setContent {
            ThemeSurface(glassTheme) {
                CompositionLocalProvider(LocalGlassBackdrop provides backdrop) {
                    // Three boxes side by side, each its own capture: the compose rule allows one
                    // setContent per test, so all three frames have to come from one screen.
                    Row {
                        LensBox("bend0", flat)
                        LensBox("bendTheme", theme)
                        LensBox("bendAbsurd", absurd)
                    }
                }
            }
        }
        composeRule.waitForIdle()
        listOf("bend0", "bendTheme", "bendAbsurd").forEach { name ->
            composeRule.onNodeWithTag("lens-$name")
                .captureRoboImage("../docs/screenshots/glass-lens-$name.png")
        }
    }

    @androidx.compose.runtime.Composable
    private fun LensBox(name: String, material: GlassStyle) {
        Box(modifier = Modifier.size(116.dp).testTag("lens-$name")) {
            Image(
                bitmap = wallpaper.asImageBitmap(),
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
            LiquidGlassSurface(
                material = material,
                modifier = Modifier.size(104.dp),
                cornerRadius = 24.dp,
            ) {}
        }
    }
}

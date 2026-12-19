package app.uncomplace

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.uncomplace.data.InstalledApp
import app.uncomplace.ui.components.AppTile
import app.uncomplace.ui.theme.AlloType
import app.uncomplace.ui.theme.LocalThemeDefinition
import app.uncomplace.ui.theme.ThemeDefinition
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders two themes side by side, sharp (ROND 0, tile 0dp) and soft (ROND 100, tile 40dp), so
 * the type scale and the tile geometry can be checked without a device. Run with:
 *
 *     ./gradlew testDebugUnitTest --tests '*TypeScaleScreenshotTest*' -PrecordRoborazzi
 *
 * The image lands in docs/screenshots/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class TypeScaleScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun twoThemes() {
        composeRule.setContent {
            Row(modifier = Modifier.fillMaxSize().background(Color(0xFF07070A))) {
                ThemePane(ThemeDefinition("sharp", "Sharp", 0f, 0), Modifier.weight(1f))
                ThemePane(ThemeDefinition("soft", "Soft", 40f, 100), Modifier.weight(1f))
            }
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/type-two-themes.png")
    }

    /** Decisive check: the same glyphs at the display master, ROND 0 above and ROND 100 below. */
    @Test
    fun rondAxis() {
        composeRule.setContent {
            Column(modifier = Modifier.fillMaxSize().background(Color(0xFF0E0E12))) {
                AxisRow(0)
                AxisRow(100)
            }
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/type-rond-axis.png")
    }
}

@Composable
private fun AxisRow(rond: Int) {
    val theme = ThemeDefinition("axis", "Axis", 0f, rond)
    CompositionLocalProvider(LocalThemeDefinition provides theme) {
        MaterialExpressiveTheme(
            colorScheme = darkColorScheme(),
            typography = AlloType.typography(theme),
        ) {
            Column(modifier = Modifier.fillMaxWidth().padding(8.dp)) {
                Text(
                    text = "ROND $rond",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF8E8A96),
                )
                Text(
                    text = "acegst 1234",
                    style = MaterialTheme.typography.displayMedium,
                    color = Color(0xFFF5F3F7),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ThemePane(theme: ThemeDefinition, modifier: Modifier = Modifier) {
    CompositionLocalProvider(LocalThemeDefinition provides theme) {
        MaterialExpressiveTheme(
            colorScheme = darkColorScheme(),
            typography = AlloType.typography(theme),
        ) {
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .background(Color(0xFF0E0E12))
                    .padding(horizontal = 10.dp, vertical = 20.dp),
            ) {
                Text(
                    text = "ROND ${theme.roundness} · TILE ${theme.tileCornerRadiusDp.toInt()}DP",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFF8E8A96),
                )
                Text(
                    text = "uncomplace",
                    style = MaterialTheme.typography.displayLarge,
                    color = Color(0xFFF5F3F7),
                    modifier = Modifier.padding(top = 6.dp),
                )
                Text(
                    text = "8:41 · 0123456789",
                    style = MaterialTheme.typography.displaySmall,
                    color = Color(0xFFF5F3F7),
                )
                Text(
                    text = "ALL APPS",
                    style = MaterialTheme.typography.labelMedium,
                    color = Color(0xFFC9C5D0),
                    modifier = Modifier.padding(top = 14.dp, bottom = 8.dp),
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(
                        "Google Play Store" to 0xFF34A853,
                        "WhatsApp" to 0xFF25D366,
                    ).forEach { (label, color) ->
                        Surface(
                            modifier = Modifier.width(104.dp),
                            shape = RoundedCornerShape(theme.tileCornerRadiusDp.dp),
                            color = Color(0xFF1B1A20),
                        ) {
                            AppTile(SampleApp(label, color), {}, {}, iconSizeDp = 52, labelLines = 2)
                        }
                    }
                }
                Text(
                    text = "Instagram",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color(0xFFF5F3F7),
                    modifier = Modifier.padding(top = 18.dp),
                )
                Text(
                    text = "Search apps",
                    style = MaterialTheme.typography.titleMedium,
                    color = Color(0xFFC9C5D0),
                )
            }
        }
    }
}

private fun SampleApp(label: String, color: Long): InstalledApp = InstalledApp(
    componentName = ComponentName("app.uncomplace.sample", label.replace(" ", "")),
    label = label,
    icon = sampleIcon(color),
    isSystemApp = false,
)

private fun sampleIcon(color: Long) = Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { bitmap ->
    val canvas = Canvas(bitmap)
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color.toInt() }
    canvas.drawRoundRect(0f, 0f, 144f, 144f, 36f, 36f, paint)
}.asImageBitmap()

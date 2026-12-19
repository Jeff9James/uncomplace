package app.uncomplace

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import app.uncomplace.ui.drawer.DrawerScreen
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
 * Renders the two themes without a device, so the type scale and the tile geometry can be
 * checked against the screen the user actually looks at. Run with:
 *
 *     ./gradlew testDebugUnitTest --tests '*TypeScaleScreenshotTest*' -PrecordRoborazzi
 *
 * Images land in docs/screenshots/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w900dp-h1500dp-xxhdpi")
class TypeScaleScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    @Config(sdk = [34], qualifiers = "w900dp-h560dp-xxhdpi")
    fun homeScreens() {
        composeRule.setContent {
            Row(modifier = Modifier.fillMaxSize().background(Color(0xFF07070A))) {
                HomePane(ThemeDefinition("sharp", "Sharp", 0f, 0), Modifier.weight(1f))
                HomePane(ThemeDefinition("soft", "Soft", 40f, 100), Modifier.weight(1f))
            }
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/type-two-themes.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w900dp-h780dp-xxhdpi")
    fun drawer() {
        composeRule.setContent {
            Row(modifier = Modifier.fillMaxSize().background(Color(0xFF07070A))) {
                DrawerPane(ThemeDefinition("sharp", "Sharp", 0f, 0), Modifier.weight(1f))
                DrawerPane(ThemeDefinition("soft", "Soft", 40f, 100), Modifier.weight(1f))
            }
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/drawer.png")
    }

    @Test
    @Config(sdk = [34], qualifiers = "w900dp-h400dp-xxhdpi")
    fun specimen() {
        composeRule.setContent {
            Row(modifier = Modifier.fillMaxSize().background(Color(0xFF07070A))) {
                SpecimenPane(ThemeDefinition("sharp", "Sharp", 0f, 0), Modifier.weight(1f))
                SpecimenPane(ThemeDefinition("soft", "Soft", 40f, 100), Modifier.weight(1f))
            }
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/type-specimen.png")
    }
}

/** A home screen as it actually renders: clock, date, section header, app grid. */
@Composable
private fun HomePane(theme: ThemeDefinition, modifier: Modifier = Modifier) {
    Themed(theme, modifier) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 24.dp)) {
            Text(
                text = theme.name.uppercase() + " · ROND " + theme.roundness +
                    " · TILE " + theme.tileCornerRadiusDp.toInt() + "DP",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF8E8A96),
            )
            Spacer(Modifier.height(12.dp))
            Text(
                text = "8:41",
                style = MaterialTheme.typography.displayLarge,
                color = Color(0xFFF5F3F7),
            )
            Text(
                text = "Saturday 19 December",
                style = MaterialTheme.typography.titleMedium,
                color = Color(0xFFC9C5D0),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                text = "ALL APPS",
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFFC9C5D0),
            )
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppCell(theme, "Google Play Store", 0xFF34A853)
                AppCell(theme, "Digital Wellbeing", 0xFF4285F4)
                AppCell(theme, "WhatsApp", 0xFF25D366)
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AppCell(theme, "Instagram", 0xFFE1306C)
                AppCell(theme, "Settings", 0xFF9AA0A6)
                AppCell(theme, "Clock", 0xFFFBBC04)
            }
        }
    }
}

@Composable
private fun AppCell(theme: ThemeDefinition, label: String, color: Long) {
    Surface(
        modifier = Modifier.size(width = 116.dp, height = 116.dp),
        shape = RoundedCornerShape(theme.tileCornerRadiusDp.dp),
        color = Color(0xFF1B1A20),
    ) {
        AppTile(SampleApp(label, color), {}, {}, iconSizeDp = 52, labelLines = 2)
    }
}

/** The drawer: search field, sticky letter headers, one row per app, alphabet strip. */
@Composable
private fun DrawerPane(theme: ThemeDefinition, modifier: Modifier = Modifier) {
    Themed(theme, modifier) {
        DrawerScreen(
            apps = SampleDrawerApps,
            iconSizeDp = 40,
            labelLines = 2,
            onLaunch = { _, _ -> },
        )
    }
}

private val SampleDrawerApps: List<InstalledApp> = listOf(
    SampleApp("Adobe Lightroom", 0xFF001E36),
    SampleApp("Amazon", 0xFFFF9900),
    SampleApp("Digital Wellbeing", 0xFF4285F4),
    SampleApp("Google Play Store", 0xFF34A853),
    SampleApp("Instagram", 0xFFE1306C),
    SampleApp("Keep Notes", 0xFFFBBC04),
    SampleApp("Maps", 0xFF34A853),
    SampleApp("Obsidian", 0xFF7C3AED),
    SampleApp("PhonePe", 0xFF5F259F),
    SampleApp("Photos", 0xFF4285F4),
    SampleApp("Settings", 0xFF9AA0A6),
    SampleApp("WhatsApp", 0xFF25D366),
)

/** The type on its own, at sizes where the axes can be read. */
@Composable
private fun SpecimenPane(theme: ThemeDefinition, modifier: Modifier = Modifier) {
    Themed(theme, modifier) {
        Column(modifier = Modifier.fillMaxSize().padding(horizontal = 18.dp, vertical = 24.dp)) {
            Text(
                text = "ROND " + theme.roundness,
                style = MaterialTheme.typography.labelMedium,
                color = Color(0xFF8E8A96),
            )
            Text(
                text = "uncomplace",
                style = MaterialTheme.typography.displayLarge,
                color = Color(0xFFF5F3F7),
                maxLines = 1,
                softWrap = false,
            )
            Text(
                text = "0123456789",
                style = MaterialTheme.typography.displayLarge,
                color = Color(0xFFF5F3F7),
                maxLines = 1,
                softWrap = false,
            )
            Spacer(Modifier.height(16.dp))
            Text(
                text = "At display size the difference between ROND 0 and ROND 100 is a " +
                    "softening of terminals and shoulders, not a different face.",
                style = MaterialTheme.typography.bodyMedium,
                color = Color(0xFF9A96A2),
            )
        }
    }
}

@Composable
private fun Themed(
    theme: ThemeDefinition,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    CompositionLocalProvider(LocalThemeDefinition provides theme) {
        MaterialExpressiveTheme(
            colorScheme = darkColorScheme(),
            typography = AlloType.typography(theme),
            content = {
                Surface(
                    modifier = modifier.fillMaxSize(),
                    color = Color(0xFF0E0E12),
                    content = content,
                )
            },
        )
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

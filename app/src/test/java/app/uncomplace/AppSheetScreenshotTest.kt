package app.uncomplace

import android.content.ComponentName
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.components.AppActionsSheet
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.ThemeSurface
import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The long-press sheet, on both grounds, because it is the surface a person meets most and the
 * one the legibility floor is proved on.
 *
 *     ./gradlew testDebugUnitTest --tests '*AppSheetScreenshotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class AppSheetScreenshotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private fun theme(id: String): Themeset =
        ThemesetStore(context).builtIns.first { it.id == id }

    private val whatsapp = InstalledApp(
        componentName = ComponentName("com.whatsapp", "com.whatsapp.Main"),
        label = "WhatsApp",
        icon = icon(0xFF25D366.toInt()),
        isSystemApp = false,
        artworkCoverage = 1f,
    )

    @Test
    fun theSheetOnTheOxbloodGround() {
        org.robolectric.RuntimeEnvironment.setQualifiers("+night")
        shot("app-sheet-dark.png")
    }

    @Test
    fun theSheetOnThePaperGround() {
        org.robolectric.RuntimeEnvironment.setQualifiers("+notnight")
        shot("app-sheet-paper.png")
    }

    private fun shot(file: String) {
        val themeset = theme("instrument")
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            ThemeSurface(themeset) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Frame {
                        AppActionsSheet(
                            app = whatsapp,
                            hasWidgets = true,
                            onDismiss = {},
                            onSelect = {},
                            onOpenAppInfo = {},
                            onUninstall = {},
                            onWidgets = {},
                            onChangeIcon = {},
                        )
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        captureScreenRoboImage("../docs/screenshots/$file")
    }
}

private fun icon(color: Int) =
    Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawCircle(72f, 72f, 66f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
    }.asImageBitmap()

@Composable
private fun Frame(content: @Composable () -> Unit) {
    CompositionLocalProvider(
        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
    ) {
        Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Surface(modifier = Modifier.fillMaxSize()) { content() }
        }
    }
}

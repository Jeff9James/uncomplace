package app.uncomplace

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.R
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.settings.ThemePickerScreen
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.PixelType
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The same screen, the same sizes, the same theme, three faces.
 *
 * The pixel themes draw in Silkscreen today. This renders one real page in that face and in two
 * candidates, so the choice is made by looking at the app rather than at a specimen sheet. Only
 * the family changes between frames: the sizes and tracking are the app's own scale, unchanged.
 *
 *     ./gradlew testDebugUnitTest --tests '*PixelFontComparisonTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class PixelFontComparisonTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val silkscreen = FontFamily(Font(R.font.pixel, FontWeight.Normal, FontStyle.Normal))
    private val departureMono = FontFamily(Font(R.font.pixel_departure_mono, FontWeight.Normal, FontStyle.Normal))
    private val pixelifySans = FontFamily(Font(R.font.pixelify_sans, FontWeight.Normal, FontStyle.Normal))

    @Test
    fun currentSilkscreen() = frame(silkscreen, "font-current-silkscreen.png")

    @Test
    fun candidateDepartureMono() = frame(departureMono, "font-candidate-departure-mono.png")

    @Test
    fun candidatePixelifySans() = frame(pixelifySans, "font-candidate-pixelify-sans.png")

    private fun frame(family: FontFamily, file: String) {
        val typography: Typography = PixelType.typographyIn(family)
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent {
            UncomplaceTheme {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    CompositionLocalProvider(
                        LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
                        LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
                    ) {
                        // The theme's own colours, the candidate's own face: nothing else moves.
                        MaterialTheme(
                            colorScheme = MaterialTheme.colorScheme,
                            typography = typography,
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize()
                                    .background(MaterialTheme.colorScheme.background),
                            ) {
                                Surface(modifier = Modifier.fillMaxSize()) {
                                    ThemePickerScreen(store = ThemesetStore(context), onBack = {})
                                }
                            }
                        }
                    }
                }
            }
        }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/$file")
    }
}

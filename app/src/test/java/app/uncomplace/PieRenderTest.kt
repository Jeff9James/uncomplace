package app.uncomplace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.MutableState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.uncomplace.data.PieAction
import app.uncomplace.data.PieSetup
import app.uncomplace.data.PieSlider
import app.uncomplace.ui.pie.PieItem
import app.uncomplace.ui.pie.PieRing
import app.uncomplace.ui.pie.pieColors
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The ring, rendered through the code the launcher runs, and read back as pixels.
 *
 * A ring is a drawing, so the only honest test is the picture: the band is painted where the
 * slices are, the hole is painted where the hole is, and the slice under the finger is a
 * different colour from the ones beside it. The PNG lands in docs/screenshots with
 * `./gradlew testDebugUnitTest --tests '*PieRenderTest*' -PrecordRoborazzi`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class PieRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val items = listOf(
        PieItem.Slider(PieSlider.MEDIA_VOLUME, "Media volume"),
        PieItem.Action(PieAction.FLASHLIGHT, "Flashlight"),
        PieItem.Action(PieAction.AUTO_ROTATE, "Auto-rotate"),
        PieItem.Action(PieAction.DO_NOT_DISTURB, "Do Not Disturb"),
        PieItem.Action(PieAction.WIFI, "Wi-Fi"),
        PieItem.Action(PieAction.SETTINGS, "Settings"),
        PieItem.Ring(PieSetup.RECENT_RING_ID, "Recent apps"),
        PieItem.Slider(PieSlider.BRIGHTNESS, "Brightness"),
    )

    @Test
    fun theBandAndTheHoleArePaintedWhereTheyBelong() {
        val selected = mutableStateOf(0)
        render(selected)
        val pixels = pixels()
        val bandTop = bandPoint(90f)
        val hole = Offset(180f * DENSITY, 300f * DENSITY)
        val background = Offset(20f * DENSITY, 20f * DENSITY)

        assertNotEquals(pixels.at(background), pixels.at(bandTop))
        assertNotEquals(pixels.at(hole), pixels.at(bandTop))
    }

    @Test
    fun theSliceUnderTheFingerIsADifferentColourFromItsNeighbours() {
        val selected = mutableStateOf(0)
        render(selected)
        val topWhenSelected = pixels().at(bandPoint(90f))

        selected.value = 4
        composeRule.waitForIdle()
        val topWhenNotSelected = pixels().at(bandPoint(90f))

        assertNotEquals(topWhenSelected, topWhenNotSelected)
    }

    /** One composition, and the ring's selection handed in as state so it can be moved. */
    private fun render(selected: MutableState<Int>) {
        composeRule.setContent {
            UncomplaceTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("pie")) {
                    PieRing(
                        center = Offset(180f * DENSITY, 300f * DENSITY),
                        radiusPx = 116f * DENSITY,
                        holePx = 64f * DENSITY,
                        gapDeg = 3f,
                        items = items,
                        selected = selected.value,
                        progress = 1f,
                        colors = pieColors(PieSetup.Default),
                        ringName = "Your ring",
                    )
                }
            }
        }
        composeRule.onNodeWithTag("pie").captureRoboImage("../docs/screenshots/pie-ring-${selected.value}.png")
    }

    private fun pixels() = composeRule.onNodeWithTag("pie").captureToImage().toPixelMap()

    /** A point on the band, [upDp] above the centre. */
    private fun bandPoint(upDp: Float) = Offset(180f * DENSITY, (300f - upDp) * DENSITY)

    private fun androidx.compose.ui.graphics.PixelMap.at(point: Offset) =
        this[point.x.toInt(), point.y.toInt()]

    private companion object {
        /** xhdpi. */
        const val DENSITY = 2f
    }
}

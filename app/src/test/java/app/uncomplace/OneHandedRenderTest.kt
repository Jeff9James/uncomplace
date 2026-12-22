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
import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSlider
import app.uncomplace.ui.onehanded.OneHandedItem
import app.uncomplace.ui.onehanded.OneHandedRing
import app.uncomplace.ui.onehanded.pieColors
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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
 * `./gradlew testDebugUnitTest --tests '*OneHandedRenderTest*' -PrecordRoborazzi`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class OneHandedRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val items = listOf(
        OneHandedItem.Slider(OneHandedSlider.MEDIA_VOLUME, "Media volume"),
        OneHandedItem.Action(OneHandedAction.FLASHLIGHT, "Flashlight"),
        OneHandedItem.Action(OneHandedAction.AUTO_ROTATE, "Auto-rotate"),
        OneHandedItem.Action(OneHandedAction.DO_NOT_DISTURB, "Do Not Disturb"),
        OneHandedItem.Action(OneHandedAction.WIFI, "Wi-Fi"),
        OneHandedItem.Action(OneHandedAction.SETTINGS, "Settings"),
        OneHandedItem.Ring(OneHandedSetup.RECENT_RING_ID, "Recent apps"),
        OneHandedItem.Slider(OneHandedSlider.BRIGHTNESS, "Brightness"),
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

    /**
     * The centre label belongs on the ring's centre point. It used to be given the whole hole as
     * its own size, and a Text laid out at that size draws its lines from the top of it, so the
     * label sat against the top edge of the disc with the middle empty. Two hole sizes, because a
     * fixed offset shows at one size and hides at another.
     */
    @Test
    fun theCentreLabelSitsOnTheRingsCentreNotAtTheTopOfTheHole() {
        val hole = mutableStateOf(64f)
        composeRule.setContent {
            UncomplaceTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("pie")) {
                    OneHandedRing(
                        center = CENTRE,
                        radiusPx = 116f * DENSITY,
                        holePx = hole.value * DENSITY,
                        gapDeg = 3f,
                        items = items,
                        selected = -1,
                        progress = 1f,
                        colors = pieColors(OneHandedSetup.Default),
                        ringName = "Your ring",
                    )
                }
            }
        }

        listOf(64f, 96f).forEach { holeDp ->
            hole.value = holeDp
            composeRule.waitForIdle()
            val ink = textRowsInHole(holeDp * DENSITY / 2f)
            assertNotNull("nothing is drawn in a $holeDp dp hole", ink)
            val (top, bottom) = ink!!
            assertTrue(
                "the label is not on the ring's centre: its ink runs from $top to $bottom " +
                    "around a centre at ${CENTRE.y}, in a $holeDp dp hole",
                top < CENTRE.y && bottom > CENTRE.y,
            )
        }
    }

    /** Nothing to say draws nothing: no empty text where the label would have been. */
    @Test
    fun aRingWithNothingToSayDrawsNoTextInTheHole() {
        composeRule.setContent {
            UncomplaceTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("pie")) {
                    OneHandedRing(
                        center = CENTRE,
                        radiusPx = 116f * DENSITY,
                        holePx = 64f * DENSITY,
                        gapDeg = 3f,
                        items = items,
                        selected = -1,
                        progress = 1f,
                        colors = pieColors(OneHandedSetup.Default),
                        ringName = "",
                    )
                }
            }
        }
        composeRule.waitForIdle()
        assertNull("an empty ring name still draws something in the hole", textRowsInHole(32f * DENSITY))
    }

    /**
     * The rows the text occupies inside the hole: the topmost and bottommost pixel that differs
     * from the colour of the hole itself, taken from a point well inside it and off the text.
     */
    private fun textRowsInHole(holeRadiusPx: Float): Pair<Int, Int>? {
        val pixels = pixels()
        val quiet = pixels.at(Offset(CENTRE.x - holeRadiusPx * 0.82f, CENTRE.y))
        var top = Int.MAX_VALUE
        var bottom = Int.MIN_VALUE
        val limit = (holeRadiusPx * 0.9f).let { it * it }
        val from = (CENTRE.y - holeRadiusPx).toInt().coerceAtLeast(0)
        val to = (CENTRE.y + holeRadiusPx).toInt().coerceAtMost(pixels.height - 1)
        for (y in from..to) {
            for (x in (CENTRE.x - holeRadiusPx).toInt()..(CENTRE.x + holeRadiusPx).toInt()) {
                if (x < 0 || x >= pixels.width) continue
                val dx = x - CENTRE.x
                val dy = y - CENTRE.y
                if (dx * dx + dy * dy > limit) continue
                val pixel = pixels[x, y]
                val differs = kotlin.math.abs(pixel.red - quiet.red) > 0.22f ||
                    kotlin.math.abs(pixel.green - quiet.green) > 0.22f ||
                    kotlin.math.abs(pixel.blue - quiet.blue) > 0.22f
                if (differs) {
                    if (y < top) top = y
                    if (y > bottom) bottom = y
                }
            }
        }
        return if (bottom < top) null else top to bottom
    }

    /** One composition, and the ring's selection handed in as state so it can be moved. */
    private fun render(selected: MutableState<Int>) {
        composeRule.setContent {
            UncomplaceTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("pie")) {
                    OneHandedRing(
                        center = Offset(180f * DENSITY, 300f * DENSITY),
                        radiusPx = 116f * DENSITY,
                        holePx = 64f * DENSITY,
                        gapDeg = 3f,
                        items = items,
                        selected = selected.value,
                        progress = 1f,
                        colors = pieColors(OneHandedSetup.Default),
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

        /** Where every ring in these tests is drawn, in px. */
        val CENTRE = Offset(180f * DENSITY, 300f * DENSITY)
    }
}

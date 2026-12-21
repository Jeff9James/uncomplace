package app.uncomplace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedForms
import app.uncomplace.data.OneHandedRingTheme
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSlider
import app.uncomplace.ui.onehanded.OneHandedItem
import app.uncomplace.ui.onehanded.OneHandedRing
import app.uncomplace.ui.onehanded.oneHandedRingColors
import app.uncomplace.ui.settings.OneHandedRingThemeChips
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * The ring themes, rendered through the code the launcher runs, and read back as pixels.
 *
 * The ring's look block has two halves and this fixture is the frame for both: the ring itself in
 * each of its four forms, and the picker that chooses between them. A theme is a drawing, so the
 * only honest test is the picture, and a theme that only recolours is a paint job, so one test
 * here measures a shape rather than a colour: how much of the band is gap.
 *
 * The PNGs land in docs/screenshots with
 * `./gradlew testDebugUnitTest --tests '*OneHandedThemeRenderTest*' -PrecordRoborazzi`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class OneHandedThemeRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** Which form the ring is drawn in. State, because a test may only compose once. */
    private val theme = mutableStateOf(OneHandedRingTheme.EXPRESSIVE)

    /** How far the open has run: 0 is the frame the ring appears on, 1 is fully open. */
    private val open = mutableStateOf(1f)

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

    /**
     * Every theme gets its own frame, and no two frames are the same picture. That is the floor:
     * the form lever count is held by OneHandedLookTest, this holds the drawn result.
     */
    @Test
    fun everyRingThemeDrawsADifferentRing() {
        composeRing()
        val shots = OneHandedRingTheme.entries.associateWith { form -> show(form) }

        val themes = OneHandedRingTheme.entries
        for (i in themes.indices) {
            for (j in i + 1 until themes.size) {
                val a = shots.getValue(themes[i])
                val b = shots.getValue(themes[j])
                val changed = differingShare(a, b)
                assertTrue(
                    "${themes[i].id} and ${themes[j].id} draw the same ring: $changed of the pixels differ",
                    changed > 0.01f,
                )
            }
        }
    }

    /**
     * Monolith fuses its slices and Expressive does not, measured on the drawing rather than in the
     * form data: Expressive leaves a gap at every slice boundary and Monolith leaves none. Both are
     * read off the band at the same radius, so a palette cannot make this pass.
     */
    @Test
    fun monolithFusesTheSlicesExpressiveLeavesApart() {
        composeRing()
        val expressive = uncoveredShare(show(OneHandedRingTheme.EXPRESSIVE), OneHandedRingTheme.EXPRESSIVE)
        val monolith = uncoveredShare(show(OneHandedRingTheme.MONOLITH), OneHandedRingTheme.MONOLITH)

        assertTrue("Expressive's gaps do not show: $expressive of the band is background", expressive > 0.02f)
        assertTrue("Monolith leaves gaps: $monolith of the band is background", monolith < 0.01f)
    }

    /**
     * The first frame of the open, which is radius 0.
     *
     * This is where the ring crashed: the band's middle was clamped into a range whose ceiling is
     * the radius, and a ceiling below the floor throws. It compiled, and it killed the launcher on
     * every open rather than only on a narrow screen.
     */
    @Test
    fun theFirstFrameOfTheOpenDrawsNothingAndDoesNotThrow() {
        composeRing()
        val frame = show(OneHandedRingTheme.MONOLITH, progress = 0f, shot = "onehanded-ring-open-0")
        val centre = frame[CENTRE_X.toInt(), CENTRE_Y.toInt()]
        assertEquals("the first frame of the open drew the ring", frame[0, 0], centre)
    }

    /** The theme picker, drawn by the row the settings page runs rather than by a copy of it. */
    @Test
    fun theRingThemePicker() {
        composeRule.setContent {
            UncomplaceTheme {
                Surface(modifier = Modifier.fillMaxWidth()) {
                    OneHandedRingThemeChips(
                        selected = OneHandedRingTheme.MONOLITH,
                        onSelect = {},
                    )
                }
            }
        }
        composeRule.onRoot().captureRoboImage("../docs/screenshots/onehanded-theme-picker.png")
    }

    /**
     * One composition of the ring. The theme is state, so a test can move from one form to the
     * next and capture each: a test may only compose once.
     */
    private fun composeRing() {
        composeRule.setContent {
            val drawn = this@OneHandedThemeRenderTest.theme.value
            val progress = this@OneHandedThemeRenderTest.open.value
            UncomplaceTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("ring-frame")) {
                    OneHandedRing(
                        center = Offset(CENTRE_X, CENTRE_Y),
                        radiusPx = RADIUS_PX,
                        holePx = HOLE_PX,
                        gapDeg = GAP_DEG,
                        items = items,
                        selected = 0,
                        progress = progress,
                        colors = oneHandedRingColors(OneHandedSetup.Default.copy(ringTheme = drawn)),
                        ringName = "Your ring",
                        form = OneHandedForms.of(drawn),
                    )
                }
            }
        }
    }

    /** Draws [form], leaves its frame in docs/screenshots, and returns what was drawn. */
    private fun show(
        form: OneHandedRingTheme,
        progress: Float = 1f,
        shot: String = "onehanded-ring-${form.id}",
    ): PixelMap {
        theme.value = form
        open.value = progress
        composeRule.waitForIdle()
        val node = composeRule.onNodeWithTag("ring-frame")
        node.captureRoboImage("../docs/screenshots/$shot.png")
        return node.captureToImage().toPixelMap()
    }

    /**
     * The share of the band that is background: the gap between one wedge and the next.
     *
     * Sampled all the way round at the middle of the band, which is where a wedge is at its widest,
     * so what is counted is a gap and not an edge.
     */
    private fun uncoveredShare(pixels: PixelMap, form: OneHandedRingTheme): Float {
        val ring = OneHandedForms.of(form)
        val middle = HOLE_PX * ring.holeScale
        val band = RADIUS_PX - middle
        // Near the inner rim, which is the one place a wedge is its plain colour: the glyphs are
        // drawn on the middle of the band, and a theme whose ink is nearly black (Monolith on a
        // dark phone) put its own glyphs inside the background's distance and read as gaps.
        val radius = middle + band * 0.13f
        val background = pixels[0, 0]
        var uncovered = 0
        for (i in 0 until SAMPLES) {
            val point = onRing(pixels, radius, i * 360f / SAMPLES)
            // The background is exactly the colour the ring is drawn on, so a pixel is a gap only
            // when it is that colour. A theme's dark ink is a colour it chose, not a gap.
            if (distance(point, background) < 0.02f) uncovered++
        }
        return uncovered.toFloat() / SAMPLES
    }

    /** A point on the ring at [radiusPx] from the centre, [deg] round it: 0 is the top. */
    private fun onRing(pixels: PixelMap, radiusPx: Float, deg: Float): Color {
        val radians = Math.toRadians((deg - 90f).toDouble())
        val x = CENTRE_X + (cos(radians) * radiusPx).toFloat()
        val y = CENTRE_Y + (sin(radians) * radiusPx).toFloat()
        return pixels[x.toInt(), y.toInt()]
    }

    /** The largest channel difference between two colours: 0 the same, 1 opposite. */
    private fun distance(a: Color, b: Color): Float =
        maxOf(abs(a.red - b.red), abs(a.green - b.green), abs(a.blue - b.blue))

    /** The share of sampled pixels where two captures disagree. */
    private fun differingShare(a: PixelMap, b: PixelMap): Float {
        val width = minOf(a.width, b.width)
        val height = minOf(a.height, b.height)
        var differing = 0
        var sampled = 0
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                if (a[x, y] != b[x, y]) differing++
                sampled++
                x += 2
            }
            y += 2
        }
        return differing.toFloat() / sampled
    }

    private companion object {
        /** xhdpi. */
        const val DENSITY = 2f

        /** The ring's centre, in pixels, on the same w360dp-h800dp screen as the other fixture. */
        const val CENTRE_X = 180f * DENSITY
        const val CENTRE_Y = 300f * DENSITY

        /** The ring as OneHandedMenu draws it on the home screen. */
        const val RADIUS_PX = 116f * DENSITY
        const val HOLE_PX = 64f * DENSITY
        const val GAP_DEG = 3f

        /** Points round the band, a tenth of a degree apart. */
        const val SAMPLES = 3600
    }
}

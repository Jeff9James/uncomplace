package app.uncomplace

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PixelMap
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.CLOCK_DATE_GAP_DP
import app.uncomplace.ui.components.ThemeClock
import app.uncomplace.ui.theme.ThemeSurface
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

/**
 * The drawn clocks, measured rather than asserted in a table.
 *
 * A table test proves the table. These prove the clock: that the date sits a stated distance under
 * a drawn face instead of inside its last row, and that every digit of a real time is drawn to the
 * same height and the same baseline, at the size the terminal theme draws it. The three-line table
 * this replaces passed a table test and was unreadable on a screen.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ThemeClockTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val store: ThemesetStore by lazy { ThemesetStore(context) }

    /** The terminal theme as it ships: the clock the whole theme is built around. */
    private fun terminal(): Themeset = store.builtIns.first { it.id == "hacker-terminal" }

    private fun clockOf(style: String, showDate: Boolean = true): Themeset {
        val base = terminal()
        return base.copy(
            clock = base.clock.copy(style = style, showDate = showDate, rule = false),
            wallpaper = base.wallpaper.copy(solid = true),
        )
    }

    /**
     * Nothing may occupy the same pixels: the date starts at least [CLOCK_DATE_GAP_DP] below the
     * drawn face, measured on each rendered clock.
     */
    @Test
    fun theDateClearsEveryDrawnClock() {
        val styles = listOf("bitmap", "segments", "hairline")
        val themes = styles.associateWith { clockOf(it) }
        composeRule.setContent {
            Column(modifier = Modifier.background(Color.Black)) {
                styles.forEach { style ->
                    val theme = themes.getValue(style)
                    ThemeSurface(theme) {
                        Column(modifier = Modifier.padding(8.dp)) {
                            ThemeClock(
                                themeset = theme,
                                timeText = "9:41",
                                dateText = "MONDAY 21 DECEMBER",
                                shortDateText = "MON 21 DEC",
                                tag = style,
                            )
                        }
                    }
                }
            }
        }
        composeRule.waitForIdle()

        styles.forEach { style ->
            val face = composeRule.onNodeWithTag("$style-face").getUnclippedBoundsInRoot()
            val date = composeRule.onNodeWithTag("$style-date").getUnclippedBoundsInRoot()
            val gapDp = (date.top - face.bottom).value
            assertTrue(
                "$style: the date starts ${"%.1f".format(gapDp)}dp under the clock, under the " +
                    "$CLOCK_DATE_GAP_DP" + "dp floor it is supposed to hold",
                gapDp >= CLOCK_DATE_GAP_DP.toFloat(),
            )
        }
    }

    /**
     * One baseline, one height: a time of narrow digits and a time of wide ones draw the same
     * block. `1` is the digit that used to sit at its own height and `8` is the widest shape, so
     * these two are the pair that shows it.
     */
    @Test
    fun everyDigitIsDrawnToTheSameBaselineAndHeight() {
        val theme = clockOf("segments", showDate = false)
        composeRule.setContent {
            ThemeSurface(theme) {
                Column(modifier = Modifier.background(Color.Black)) {
                    Box(modifier = Modifier.testTag("narrow")) {
                        ThemeClock(
                            themeset = theme,
                            timeText = "1:11",
                            dateText = "",
                            shortDateText = "",
                        )
                    }
                    Box(modifier = Modifier.testTag("wide")) {
                        ThemeClock(
                            themeset = theme,
                            timeText = "8:88",
                            dateText = "",
                            shortDateText = "",
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val narrow = inkBounds(composeRule.onNodeWithTag("narrow").captureToImage().toPixelMap())
        val wide = inkBounds(composeRule.onNodeWithTag("wide").captureToImage().toPixelMap())

        assertTrue("the clock drew nothing", wide.second > wide.first)
        assertEquals(
            "the two times do not start on the same baseline",
            narrow.first,
            wide.first,
        )
        assertEquals(
            "the two times are not the same height",
            narrow.second - narrow.first,
            wide.second - wide.first,
        )
    }

    /**
     * The advance follows the ink, not the box.
     *
     * A one is only the right-hand verticals, so a full-box advance leaves a hole where its empty
     * left half is and the time reads as "9:4 1" with a stray bar. The check is the one the eye
     * makes: the space between two glyphs is the same in a time made of ones as in a time made of
     * eights.
     */
    @Test
    fun everyDigitAdvancesByItsOwnInk() {
        val theme = clockOf("segments", showDate = false)
        composeRule.setContent {
            ThemeSurface(theme) {
                Column(modifier = Modifier.background(Color.Black)) {
                    Box(modifier = Modifier.testTag("narrow")) {
                        ThemeClock(
                            themeset = theme,
                            timeText = "1:11",
                            dateText = "",
                            shortDateText = "",
                        )
                    }
                    Box(modifier = Modifier.testTag("wide")) {
                        ThemeClock(
                            themeset = theme,
                            timeText = "8:88",
                            dateText = "",
                            shortDateText = "",
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val narrow = gaps(inkRuns(composeRule.onNodeWithTag("narrow").captureToImage().toPixelMap()))
        val wide = gaps(inkRuns(composeRule.onNodeWithTag("wide").captureToImage().toPixelMap()))

        assertEquals("the two times do not have the same number of glyphs", narrow.size, wide.size)
        narrow.forEachIndexed { index, gap ->
            assertEquals(
                "the gap after glyph $index is ${gap}px in 1:11 and ${wide[index]}px in 8:88: " +
                    "the advance does not follow the ink",
                gap,
                wide[index],
            )
        }
    }

    /** The terminal clock at the size the theme draws it, for a person to look at. */
    @Test
    fun theTerminalClockAtItsRealSize() {
        val theme = clockOf("segments")
        composeRule.setContent {
            ThemeSurface(theme) {
                Box(
                    modifier = Modifier
                        .size(width = 360.dp, height = 200.dp)
                        .background(Color.Black),
                ) {
                    ThemeClock(
                        themeset = theme,
                        timeText = "9:41",
                        dateText = "MONDAY 21 DECEMBER",
                        shortDateText = "MON 21 DEC",
                        modifier = Modifier.padding(14.dp),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("clock-face").captureRoboImage(
            "../docs/screenshots/clock-ascii.png",
        )
    }

    /**
     * The columns that contain ink, as runs. One run is one glyph, whatever its shape.
     */
    private fun inkRuns(pixels: PixelMap): List<IntRange> {
        val ground = pixels[0, 0]
        fun hasInk(x: Int): Boolean {
            for (y in 0 until pixels.height) {
                val pixel = pixels[x, y]
                val distance = abs(pixel.red - ground.red) +
                    abs(pixel.green - ground.green) +
                    abs(pixel.blue - ground.blue)
                if (distance > 0.15f) return true
            }
            return false
        }
        val runs = ArrayList<IntRange>()
        var start = -1
        for (x in 0 until pixels.width) {
            val ink = hasInk(x)
            if (ink && start < 0) start = x
            if (!ink && start >= 0) {
                runs += start until x
                start = -1
            }
        }
        if (start >= 0) runs += start until pixels.width
        return runs
    }

    /** The space between one glyph's last ink column and the next glyph's first. */
    private fun gaps(runs: List<IntRange>): List<Int> =
        (1 until runs.size).map { index -> runs[index].first - runs[index - 1].last - 1 }

    /**
     * The top and bottom row of the ink in a captured image, in pixels.
     *
     * Ink is anything that differs from the colour of the image's top-left corner, which is the
     * ground the clock was drawn on.
     */
    private fun inkBounds(pixels: PixelMap): Pair<Int, Int> {
        val ground = pixels[0, 0]
        var top = -1
        var bottom = -1
        for (y in 0 until pixels.height) {
            var rowHasInk = false
            for (x in 0 until pixels.width) {
                val pixel = pixels[x, y]
                val distance = abs(pixel.red - ground.red) +
                    abs(pixel.green - ground.green) +
                    abs(pixel.blue - ground.blue)
                if (distance > 0.15f) {
                    rowHasInk = true
                    break
                }
            }
            if (rowHasInk) {
                if (top < 0) top = y
                bottom = y
            }
        }
        return top to bottom
    }
}

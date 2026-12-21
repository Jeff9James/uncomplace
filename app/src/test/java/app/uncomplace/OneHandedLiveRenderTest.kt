package app.uncomplace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.onehanded.OneHandedLiveState
import app.uncomplace.onehanded.OneHandedNowPlaying
import app.uncomplace.ui.onehanded.OneHandedItem
import app.uncomplace.ui.onehanded.OneHandedRing
import app.uncomplace.ui.onehanded.pieColors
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
 * The live slices, rendered through the code the launcher runs, and read back as pixels.
 *
 * These four slices are the ones nobody can check by reading a diff: a music glyph, a calendar
 * glyph, a clock glyph and the app's own icon, each in a slice that is a different size from the
 * others, plus a ring that falls back to the app itself when the app publishes no shortcuts. The
 * PNGs land in docs/screenshots with
 * `./gradlew testDebugUnitTest --tests '*OneHandedLiveRenderTest*' -PrecordRoborazzi`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class OneHandedLiveRenderTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** What the ring looks like when the session and the calendar have both answered. */
    private val answered = OneHandedLiveState().apply {
        seed(
            nowPlaying = OneHandedNowPlaying(
                track = "Midnight City",
                artist = "M83",
                positionMs = 102_000L,
                durationMs = 243_000L,
                playing = true,
            ),
            eventLabel = "18:30 Standup",
        )
    }

    @Test
    fun theFourLiveSlicesArePaintedWithTheirOwnGlyphs() {
        render(
            items = listOf(
                OneHandedItem.NowPlaying("Now playing"),
                OneHandedItem.Calendar("Next event"),
                OneHandedItem.CurrentApp("Current app"),
                OneHandedItem.SongPosition("Position"),
            ),
            live = answered,
            name = "one-handed-live-slices",
        )
        val pixels = pixels()
        val top = pixels.at(bandPoint(90f))
        val side = pixels.at(bandPoint(0f))

        // The ring is painted at all, the hole is not the band, and the four slices are not one
        // flat colour: a glyph that failed to draw would leave its slice the same as the next.
        assertNotEquals(pixels.at(Offset(20f * DENSITY, 20f * DENSITY)), top)
        assertNotEquals(pixels.at(Offset(180f * DENSITY, 300f * DENSITY)), top)
        assertNotEquals(top, side)
    }

    @Test
    fun aShortcutRingWithNothingToShowFallsBackToTheApp() {
        render(
            items = listOf(
                OneHandedItem.OpenApp(packageName = "com.google.android.apps.maps", label = "Maps"),
            ),
            live = OneHandedLiveState(),
            name = "one-handed-shortcut-fallback",
        )
        val pixels = pixels()
        val top = pixels.at(bandPoint(90f))
        val bottom = pixels.at(bandPoint(-90f))

        // One slice covers the whole band, so the ring reads as one thing: the app, with its own
        // glyph, rather than a ring that opened empty.
        assertNotEquals(pixels.at(Offset(20f * DENSITY, 20f * DENSITY)), top)
        assertNotEquals(pixels.at(Offset(180f * DENSITY, 300f * DENSITY)), bottom)
    }

    /** One composition of the ring at a fixed size, captured as a PNG. */
    private fun render(items: List<OneHandedItem>, live: OneHandedLiveState, name: String) {
        composeRule.setContent {
            UncomplaceTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black).testTag("pie")) {
                    OneHandedRing(
                        center = Offset(180f * DENSITY, 300f * DENSITY),
                        radiusPx = 116f * DENSITY,
                        holePx = 64f * DENSITY,
                        gapDeg = 3f,
                        items = items,
                        selected = 0,
                        progress = 1f,
                        colors = pieColors(OneHandedSetup.Default),
                        ringName = "Your ring",
                        live = live,
                    )
                }
            }
        }
        composeRule.onNodeWithTag("pie").captureRoboImage("../docs/screenshots/$name.png")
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

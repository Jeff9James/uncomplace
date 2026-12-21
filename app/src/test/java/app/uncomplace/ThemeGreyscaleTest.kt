package app.uncomplace

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.InstalledApp
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.components.HomePreview
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.abs

/**
 * The greyscale gate: a theme has to be recognisable with the colour taken out.
 *
 * Two themes that are the same screen in two palettes are one theme, and one of them is wasted.
 * This renders the three rebuilt themes side by side through the code the launcher runs, takes
 * each one's luminance down to a coarse grid, and fails when two of them are close enough that a
 * person would call them the same screen. It is the assertion the palette could never make.
 *
 * It also writes the two sheets the verdict is made on: the three in colour, and the three in
 * greyscale, side by side.
 *
 *     ./gradlew testDebugUnitTest --tests '*ThemeGreyscaleTest*' -Proborazzi.test.record=true
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1080dp-h800dp-xhdpi")
class ThemeGreyscaleTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    private val store: ThemesetStore by lazy { ThemesetStore(context) }

    private fun theme(id: String) = store.builtIns.first { it.id == id }

    @Test
    fun theRebuiltThemesAreThreeDifferentScreensInGreyscale() {
        composeRule.setContent {
            Row(modifier = Modifier.fillMaxSize()) {
                IDS.forEach { id ->
                    Box(
                        modifier = Modifier
                            .width(360.dp)
                            .height(800.dp)
                            .testTag("home-$id"),
                    ) {
                        HomePreview(
                            themeset = theme(id),
                            apps = SampleApps,
                            modifier = Modifier.fillMaxSize(),
                        )
                    }
                }
            }
        }
        composeRule.waitForIdle()

        val shots = IDS.associateWith { id ->
            composeRule.onNodeWithTag("home-$id").captureToImage().asAndroidBitmap()
        }
        val signatures = shots.mapValues { (_, bitmap) -> signature(bitmap) }

        // The floor: two themes closer than this in greyscale are one screen in two palettes.
        // Measured on the luminance grid, so a palette swap cannot move it much and a change of
        // structure moves it a lot.
        val floor = 0.08
        for (i in IDS.indices) {
            for (j in i + 1 until IDS.size) {
                val a = IDS[i]
                val b = IDS[j]
                val distance = distance(signatures.getValue(a), signatures.getValue(b))
                assertTrue(
                    "$a and $b are ${"%.3f".format(distance)} apart in greyscale, under the " +
                        "$floor floor: with the colour removed they are the same screen",
                    distance >= floor,
                )
            }
        }

        composeRule.onRoot().captureRoboImage("../docs/screenshots/themes-three-colour.png")
        writeGreyscaleSheet(shots, File("../docs/screenshots/themes-three-greyscale.png"))
    }

    /** The luminance of the screen on a coarse grid: structure survives, a palette change does not. */
    private fun signature(bitmap: Bitmap, columns: Int = 18, rows: Int = 40): FloatArray {
        val small = Bitmap.createScaledBitmap(bitmap, columns, rows, true)
        val out = FloatArray(columns * rows)
        for (y in 0 until rows) {
            for (x in 0 until columns) {
                val pixel = small.getPixel(x, y)
                val r = (pixel shr 16 and 0xFF) / 255f
                val g = (pixel shr 8 and 0xFF) / 255f
                val b = (pixel and 0xFF) / 255f
                out[y * columns + x] = 0.2126f * r + 0.7152f * g + 0.0722f * b
            }
        }
        return out
    }

    /** The mean absolute difference between two luminance grids, from 0 (identical) to 1. */
    private fun distance(a: FloatArray, b: FloatArray): Float {
        var total = 0f
        for (index in a.indices) total += abs(a[index] - b[index])
        return total / a.size
    }

    /** The three, side by side, with the colour taken out of them. */
    private fun writeGreyscaleSheet(shots: Map<String, Bitmap>, out: File) {
        val width = shots.values.sumOf { it.width }
        val height = shots.values.maxOf { it.height }
        val sheet = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(sheet)
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0f) })
        }
        var x = 0f
        IDS.forEach { id ->
            val bitmap = shots.getValue(id)
            canvas.drawBitmap(bitmap, x, 0f, paint)
            x += bitmap.width
        }
        out.parentFile?.mkdirs()
        out.outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private companion object {
        /** The three rebuilt first, in the order the sheet shows them. */
        val IDS = listOf("hacker-terminal", "pixelated", "glassmorphism")
    }
}

/** The same twenty-four names the other theme renders use, so two sheets can be compared. */
private val SampleApps: List<InstalledApp> = listOf(
    "Adobe Lightroom" to 0xFF001E36,
    "Amazon" to 0xFFFF9900,
    "Digital Wellbeing" to 0xFF4285F4,
    "Google Play Store" to 0xFF34A853,
    "Instagram" to 0xFFE1306C,
    "Keep Notes" to 0xFFFBBC04,
    "Maps" to 0xFF34A853,
    "Obsidian" to 0xFF7C3AED,
    "PhonePe" to 0xFF5F259F,
    "Photos" to 0xFF4285F4,
    "Settings" to 0xFF9AA0A6,
    "WhatsApp" to 0xFF25D366,
    "Calendar" to 0xFF4285F4,
    "Camera" to 0xFF9AA0A6,
    "Clock" to 0xFF4285F4,
    "Contacts" to 0xFFEA4335,
    "Discord" to 0xFF5865F2,
    "Documents" to 0xFF34A853,
    "FamApp" to 0xFFFF9900,
    "Gallery" to 0xFFE1306C,
    "Gmail" to 0xFFEA4335,
    "My Files" to 0xFFFBBC04,
    "Notion" to 0xFF1F1F1F,
    "Phone" to 0xFF34A853,
).mapIndexed { index, (label, color) ->
    InstalledApp(
        componentName = ComponentName("app.uncomplace.sample", label.replace(" ", "")),
        label = label,
        icon = if (index % 6 == 5) circleIcon(color.toInt()) else squareIcon(color.toInt()),
        isSystemApp = false,
        artworkCoverage = if (index % 6 == 5) 0.5f else 1f,
    )
}

private fun squareIcon(color: Int): androidx.compose.ui.graphics.ImageBitmap =
    Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawRect(
            0f,
            0f,
            144f,
            144f,
            Paint().apply { this.color = color },
        )
    }.asImageBitmap()

private fun circleIcon(color: Int): androidx.compose.ui.graphics.ImageBitmap =
    Bitmap.createBitmap(144, 144, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).drawCircle(
            72f,
            72f,
            40f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color },
        )
    }.asImageBitmap()

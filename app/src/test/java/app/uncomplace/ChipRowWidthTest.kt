package app.uncomplace

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.uncomplace.ui.settings.ChipRow
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * A row of chips at the widths he actually uses.
 *
 * The fault he sent twice was a row squeezing its last chip until the label broke to one letter
 * per line. So the assertion is not "it looks fine": it is that every label is one line tall, and
 * that every chip sits inside the window. 360dp is his phone; 320 and 411 are the guards either
 * side of it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class ChipRowWidthTest {

    @get:Rule
    val composeRule = createComposeRule()

    /** The lock panel's Pages row, the one that broke "Notes" to one letter per line. */
    private val pages = listOf(
        "widgets" to "Widgets",
        "notifications" to "Notifications",
        "controls" to "Controls",
        "notes" to "Notes",
    )

    /** The pie's Shape row, the one that clipped "Notch" and wrapped "Tab". */
    private val shapes = listOf(
        "capsule" to "Capsule",
        "line" to "Line",
        "dot" to "Dot",
        "notch" to "Notch",
        "tab" to "Tab",
    )

    private fun rowAt(widthDp: Int, options: List<Pair<String, String>>, tag: String) {
        composeRule.setContent {
            UncomplaceTheme {
                Column(modifier = Modifier.fillMaxSize()) {
                    ChipRow(options = options, selected = options.first().first, onSelect = {})
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onRoot().captureRoboImage("../docs/screenshots/chips-" + tag + "-" + widthDp + ".png")

        options.forEach { (_, label) ->
            val bounds = composeRule.onNodeWithText(label).getUnclippedBoundsInRoot()
            val height = bounds.bottom - bounds.top
            // A single-line chip label inside its chip measures about 40dp; a label that has
            // broken to two or more lines is 60dp and up. 48dp is the line between them.
            val limit = 48.dp
            assertTrue(
                tag + " at " + widthDp + "dp: '" + label + "' is " + height + " tall, " +
                    "which is more than one line (" + limit + ")",
                height <= limit,
            )
            assertTrue(
                tag + " at " + widthDp + "dp: '" + label + "' is not inside the window",
                bounds.left >= 0.dp && bounds.right <= widthDp.dp,
            )
        }
    }

    private fun assertTrue(message: String, condition: Boolean) {
        org.junit.Assert.assertTrue(message, condition)
    }

    @Test
    @Config(qualifiers = "w320dp-h800dp-xhdpi")
    fun thePagesRowAt320() = rowAt(320, pages, "pages")

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun thePagesRowAt360() = rowAt(360, pages, "pages")

    @Test
    @Config(qualifiers = "w411dp-h800dp-xhdpi")
    fun thePagesRowAt411() = rowAt(411, pages, "pages")

    @Test
    @Config(qualifiers = "w320dp-h800dp-xhdpi")
    fun theShapeRowAt320() = rowAt(320, shapes, "shapes")

    @Test
    @Config(qualifiers = "w360dp-h800dp-xhdpi")
    fun theShapeRowAt360() = rowAt(360, shapes, "shapes")

    @Test
    @Config(qualifiers = "w411dp-h800dp-xhdpi")
    fun theShapeRowAt411() = rowAt(411, shapes, "shapes")
}

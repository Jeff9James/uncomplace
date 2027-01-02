package app.uncomplace

import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.ScreenDocuments
import app.uncomplace.data.ThemesetStore
import app.uncomplace.ui.LocalSystemBars
import app.uncomplace.ui.LocalSystemGestures
import app.uncomplace.ui.settings.ThemePickerScreen
import app.uncomplace.ui.theme.LocalReducedMotion
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The themeset picker drawn from its document, then from an edited copy of that document.
 *
 * The two frames are the proof that a screen is data: the same code draws both, nothing is rebuilt
 * between them, and the only thing that changed is the document on disk. The edited document is
 * written here exactly the way a model would write one.
 *
 *     ./gradlew testDebugUnitTest --tests '*ScreenDocumentShotTest*' -PrecordRoborazzi
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class ScreenDocumentShotTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    /** The document that ships with the app. */
    @Test
    fun thePickerFromItsOwnDocument() {
        clearStored()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { Picker() }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/screens-picker-bundled.png")
    }

    /**
     * The same page, from a document edited the way a model edits one: a different section order,
     * the export button dropped, its own words in the header, and no previews on the rows.
     */
    @Test
    fun thePickerFromAnEditedDocument() {
        ScreenDocuments.write(
            context,
            """
            {
              "id": "themeset-picker",
              "version": 2,
              "blocks": [
                { "type": "strip", "text": "Pick one" },
                { "type": "value", "source": "current.name", "size": 22 },
                { "type": "strip", "text": "Import and inspect" },
                { "type": "actions", "actions": ["paste", "schema"] },
                { "type": "themes", "preview": false }
              ]
            }
            """.trimIndent(),
        ).getOrThrow()
        composeRule.mainClock.autoAdvance = false
        composeRule.setContent { Picker() }
        composeRule.mainClock.advanceTimeBy(1_000)
        composeRule.onRoot().captureRoboImage("../docs/screenshots/screens-picker-edited.png")
    }

    private fun clearStored() {
        java.io.File(context.filesDir, "screens/themeset-picker.json").delete()
        java.io.File(context.filesDir, "screens/last-good/themeset-picker.json").delete()
    }

    @Composable
    private fun Picker() {
        UncomplaceTheme {
            CompositionLocalProvider(LocalReducedMotion provides true) {
                CompositionLocalProvider(
                    LocalSystemBars provides WindowInsets(top = 24.dp, bottom = 24.dp),
                    LocalSystemGestures provides WindowInsets(left = 24.dp, right = 24.dp, bottom = 24.dp),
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

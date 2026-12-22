package app.uncomplace

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSlider
import app.uncomplace.onehanded.OneHandedCatalog
import app.uncomplace.onehanded.OneHandedNeed
import app.uncomplace.ui.onehanded.OneHandedItem
import app.uncomplace.ui.onehanded.OneHandedRing
import app.uncomplace.ui.onehanded.pieColors
import app.uncomplace.ui.settings.GroupedPickerDialog
import app.uncomplace.ui.settings.OneHandedActionRows
import app.uncomplace.ui.theme.UncomplaceTheme
import com.github.takahirom.roborazzi.captureRoboImage
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The two pictures the action catalog had none of: the picker, and a ring carrying the new
 * actions.
 *
 * The catalog test proves the list is the right list. It says nothing about whether a glyph can
 * be told from the one beside it at the size the ring draws it, which is the only thing that
 * decides whether eighty-three actions are usable or just present. These frames are the answer,
 * and they land in docs/screenshots with
 * `./gradlew testDebugUnitTest --tests '*OneHandedActionShotsTest*' -PrecordRoborazzi`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class OneHandedActionShotsTest {

    @get:Rule
    val composeRule = createComposeRule()

    private val context = RuntimeEnvironment.getApplication()

    /** The real catalog, in the picker's order, with the real strings. */
    private val sections: List<Pair<String, List<Pair<String, String>>>> =
        OneHandedCatalog.groups.map { (group, actions) ->
            context.getString(group.labelRes) to
                actions.map { it.id to context.getString(it.labelRes) }
        }

    /** The grant under the rows that need one. */
    private val notes: Map<String, String> = OneHandedCatalog.all.mapNotNull { action ->
        val need = OneHandedCatalog.need(action)
        if (need == OneHandedNeed.Nothing) null else action.id to context.getString(need.labelRes)
    }.toMap()

    /**
     * Eight slices chosen so every kind of mark is on screen at once: two transport marks, one
     * mark from each group, the one action that had a mark before this work, and a slider.
     */
    private val items: List<OneHandedItem> = listOf(
        OneHandedItem.Action(OneHandedAction.PLAY_PAUSE, label(OneHandedAction.PLAY_PAUSE)),
        OneHandedItem.Action(OneHandedAction.NEXT_TRACK, label(OneHandedAction.NEXT_TRACK)),
        OneHandedItem.Action(OneHandedAction.SCROLL_DOWN, label(OneHandedAction.SCROLL_DOWN)),
        OneHandedItem.Action(OneHandedAction.RINGER_SILENT, label(OneHandedAction.RINGER_SILENT)),
        OneHandedItem.Action(OneHandedAction.APP_CALENDAR, label(OneHandedAction.APP_CALENDAR)),
        OneHandedItem.Action(OneHandedAction.NIGHT_LIGHT, label(OneHandedAction.NIGHT_LIGHT)),
        OneHandedItem.Action(OneHandedAction.FLASHLIGHT, label(OneHandedAction.FLASHLIGHT)),
        OneHandedItem.Slider(
            OneHandedSlider.SONG_POSITION,
            context.getString(OneHandedSlider.SONG_POSITION.labelRes),
        ),
    )

    private fun label(action: OneHandedAction): String = context.getString(action.labelRes)

    @Test
    fun thePickerOpen() {
        composeRule.setContent {
            UncomplaceTheme {
                Box(modifier = Modifier.fillMaxSize().background(Color.Black)) {
                    GroupedPickerDialog(
                        title = context.getString(R.string.pie_add_action),
                        sections = sections,
                        notes = notes,
                        onDismiss = {},
                        onPick = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        captureScreenRoboImage("../docs/screenshots/onehanded-picker.png")
    }

    @Test
    fun thePickerRowsOnTheirOwn() {
        composeRule.setContent {
            UncomplaceTheme {
                Surface(
                    modifier = Modifier.fillMaxWidth().testTag("onehanded-picker-rows"),
                    color = MaterialTheme.colorScheme.surface,
                ) {
                    OneHandedActionRows(
                        sections = sections,
                        notes = notes,
                        onPick = {},
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onehanded-picker-rows")
            .captureRoboImage("../docs/screenshots/onehanded-picker-rows.png")
    }

    @Test
    fun theRingCarryingTheNewActions() {
        composeRule.setContent {
            UncomplaceTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black)
                        .testTag("onehanded-actions-ring"),
                ) {
                    OneHandedRing(
                        center = Offset(180f * DENSITY, 300f * DENSITY),
                        radiusPx = 116f * DENSITY,
                        holePx = 64f * DENSITY,
                        gapDeg = 3f,
                        items = items,
                        selected = -1,
                        progress = 1f,
                        colors = pieColors(OneHandedSetup.Default),
                        ringName = context.getString(R.string.pie_add_action),
                    )
                }
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("onehanded-actions-ring")
            .captureRoboImage("../docs/screenshots/onehanded-ring-actions.png")
    }

    private companion object {
        /** xhdpi, the same density the ring's own render test uses. */
        const val DENSITY = 2f
    }
}

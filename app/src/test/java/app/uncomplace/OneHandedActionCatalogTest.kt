package app.uncomplace

import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedSlider
import app.uncomplace.onehanded.OneHandedCatalog
import app.uncomplace.onehanded.OneHandedGroup
import app.uncomplace.flow.FlowAction
import app.uncomplace.onehanded.OneHandedNeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The catalog is the promise the ring makes: every action in the enum is offered once, under one
 * group, and the count matches what the listing claims to have caught up with.
 *
 * The two lists are written by hand in different files, which is exactly the shape that drifts:
 * an action added to the enum and forgotten in the catalog would be invisible in the picker and
 * still reachable from a pasted setup. These tests make that drift a red build.
 */
class OneHandedActionCatalogTest {

    @Test
    fun theRingOffersMoreThanSeventyActions() {
        assertTrue(
            "the audit counts Sensu at over 70 actions; this is ${OneHandedAction.entries.size}",
            OneHandedAction.entries.size >= 70,
        )
    }

    @Test
    fun everyActionIsListedExactlyOnce() {
        val listed = OneHandedCatalog.all
        assertEquals(OneHandedAction.entries.size, listed.size)
        assertEquals(OneHandedAction.entries.toSet(), listed.toSet())
    }

    @Test
    fun everyGroupIsListedOnceAndInOrder() {
        assertEquals(OneHandedGroup.entries.size, OneHandedCatalog.groups.size)
        assertEquals(OneHandedGroup.entries.toList(), OneHandedCatalog.groups.map { it.first })
        assertTrue(OneHandedCatalog.groups.all { it.second.isNotEmpty() })
    }

    @Test
    fun noTwoActionsShareAnId() {
        val ids = OneHandedAction.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun everyActionSaysWhatItNeeds() {
        assertEquals(OneHandedNeed.Accessibility, OneHandedCatalog.need(OneHandedAction.BACK))
        assertEquals(OneHandedNeed.WriteSettings, OneHandedCatalog.need(OneHandedAction.ROTATE_PORTRAIT))
        assertEquals(OneHandedNeed.PolicyAccess, OneHandedCatalog.need(OneHandedAction.RINGER_SILENT))
        assertEquals(OneHandedNeed.NotificationAccess, OneHandedCatalog.need(OneHandedAction.PLAY_PAUSE))
        assertEquals(OneHandedNeed.Nothing, OneHandedCatalog.need(OneHandedAction.FLASHLIGHT))
        assertEquals(OneHandedNeed.Nothing, OneHandedCatalog.need(OneHandedAction.CAMERA))
    }

    /**
     * The six ordinary actions the overlay's second batch added: four swipes and two that need a
     * grant the app already asks for elsewhere. Their grant is what the picker prints under the
     * row, so it is worth a test of its own rather than only a place in the list.
     */
    @Test
    fun theSwipesAndTheTwoGrantedActionsSayWhatTheyNeed() {
        for (action in listOf(
            OneHandedAction.PAGE_DOWN,
            OneHandedAction.PAGE_UP,
            OneHandedAction.SCROLL_BOTTOM,
            OneHandedAction.SCROLL_TOP,
        )) {
            assertTrue("$action is not in the picker", OneHandedCatalog.all.contains(action))
            assertEquals(OneHandedNeed.Accessibility, OneHandedCatalog.need(action))
        }
        assertEquals(
            OneHandedNeed.WriteSettings,
            OneHandedCatalog.need(OneHandedAction.SCREEN_TIMEOUT),
        )
        assertEquals(
            OneHandedNeed.NotificationAccess,
            OneHandedCatalog.need(OneHandedAction.CLEAR_NOTIFICATIONS),
        )
    }

    /**
     * The three that act on whatever is in front. They share a group, they carry no target, and
     * the two that need to know which app is in front say so: usage access is the grant that
     * answers it without reading the screen.
     */
    @Test
    fun theAppInFrontActionsAreOneGroupWithTheirOwnGrants() {
        for (action in listOf(
            OneHandedAction.SPLIT_SCREEN,
            OneHandedAction.APP_INFO_CURRENT,
            OneHandedAction.APP_NOTIFICATIONS_CURRENT,
        )) {
            assertEquals(OneHandedGroup.ThisApp, OneHandedCatalog.group(action))
        }
        assertEquals(OneHandedNeed.Accessibility, OneHandedCatalog.need(OneHandedAction.SPLIT_SCREEN))
        assertEquals(OneHandedNeed.UsageAccess, OneHandedCatalog.need(OneHandedAction.APP_INFO_CURRENT))
        assertEquals(
            OneHandedNeed.UsageAccess,
            OneHandedCatalog.need(OneHandedAction.APP_NOTIFICATIONS_CURRENT),
        )
    }

    /**
     * Split screen is a global action rather than a launcher trick, so the name it carries has to
     * be one the flow runner performs: a name it does not know is a slice that reports "unknown
     * system action" when it is pressed.
     */
    @Test
    fun splitScreenNamesAGlobalActionTheRunnerKnows() {
        assertEquals("splitScreen", OneHandedAction.SPLIT_SCREEN.global)
        assertTrue(FlowAction.GLOBAL_NAMES.contains("splitScreen"))
        assertTrue(FlowAction.GLOBAL_LABELS.containsKey("splitScreen"))
    }

    /**
     * Shizuku is out by the user's own decision, so no action may route through a shell. This is
     * the guard that keeps a later "just add Night Light" from quietly reintroducing it.
     */
    @Test
    fun noActionRunsAShellCommand() {
        assertTrue(OneHandedAction.entries.none { it.id.contains("shizuku") || it.id.contains("shell") })
    }

    @Test
    fun theTwoNewSlidersAreSlidersAndNotActions() {
        assertEquals(OneHandedSlider.FLASHLIGHT_STRENGTH, OneHandedSlider.of("flashlight-strength"))
        assertEquals(OneHandedSlider.SONG_POSITION, OneHandedSlider.of("song-position"))
        assertTrue(OneHandedAction.entries.none { it.id == "flashlight-strength" })
        assertTrue(OneHandedAction.entries.none { it.id == "song-position" })
    }
}

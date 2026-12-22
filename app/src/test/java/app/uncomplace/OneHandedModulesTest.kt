package app.uncomplace

import app.uncomplace.onehanded.OneHandedLive
import app.uncomplace.onehanded.OneHandedModule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The module rings, and the link a calendar puts in an event.
 *
 * The parts that can be held still are held still here: the ring ids a setup can name, what each
 * module reads, and which of the links in a description is the meeting. Everything that needs a
 * phone — a playing session, a real calendar, the app in front — is named in the batch's report
 * as unverified, not pretended here.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneHandedModulesTest {

    @Test
    fun aModuleRingIsNamedAndReadBack() {
        OneHandedModule.entries.forEach { module ->
            val id = OneHandedModule.idOf(module)
            assertTrue(id, id.startsWith(OneHandedModule.PREFIX))
            assertEquals(module, OneHandedModule.of(id))
        }
    }

    @Test
    fun anOrdinaryRingIsNotAModule() {
        assertNull(OneHandedModule.of("primary"))
        assertNull(OneHandedModule.of("module:"))
        assertNull(OneHandedModule.of("module:nothing"))
    }

    @Test
    fun eachModuleAsksForItsOwnSourceAndNoOther() {
        assertTrue(OneHandedModule.needsOf(OneHandedModule.NOW_PLAYING).nowPlaying)
        assertFalse(OneHandedModule.needsOf(OneHandedModule.NOW_PLAYING).calendar)

        assertTrue(OneHandedModule.needsOf(OneHandedModule.CALENDAR).calendar)
        assertFalse(OneHandedModule.needsOf(OneHandedModule.CALENDAR).nowPlaying)

        assertTrue(OneHandedModule.needsOf(OneHandedModule.CURRENT_APP).foreground)
        assertFalse(OneHandedModule.needsOf(OneHandedModule.CURRENT_APP).calendar)
    }

    @Test
    fun theMeetingIsTheLinkWhoseHostIsAMeetingService() {
        val description = "Agenda: https://example.com/notes then https://meet.google.com/abc-defg-hij"

        assertEquals("https://meet.google.com/abc-defg-hij", OneHandedLive.joinUrl(description))
    }

    @Test
    fun zoomAndTeamsAreMeetingsToo() {
        assertEquals(
            "https://us02web.zoom.us/j/123456789",
            OneHandedLive.joinUrl("Join: https://us02web.zoom.us/j/123456789"),
        )
        assertEquals(
            "https://teams.microsoft.com/l/meetup-join/19%3ameeting",
            OneHandedLive.joinUrl("https://teams.microsoft.com/l/meetup-join/19%3ameeting"),
        )
    }

    @Test
    fun anEventWithNoMeetingLinkHasNone() {
        assertEquals("", OneHandedLive.joinUrl("Lunch at the canteen"))
        assertEquals("", OneHandedLive.joinUrl("https://example.com/agenda"))
        assertEquals("", OneHandedLive.joinUrl(""))
    }

    @Test
    fun aLinkWithATrailingStopStillOpens() {
        assertEquals(
            "https://meet.google.com/abc-defg-hij",
            OneHandedLive.joinUrl("Call at 10 (https://meet.google.com/abc-defg-hij)."),
        )
    }
}

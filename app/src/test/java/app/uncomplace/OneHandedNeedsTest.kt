package app.uncomplace

import app.uncomplace.data.OneHandedNeeds
import app.uncomplace.data.OneHandedRing
import app.uncomplace.data.OneHandedRingKind
import app.uncomplace.data.OneHandedSlice
import app.uncomplace.data.OneHandedSliceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A ring reads only what it draws. Every live slice is a binder call into another app, so the
 * ring works out from the slices it holds which sources it may touch, and a ring with no live
 * slice touches none of them.
 *
 * The live slices also have to survive a restart: the editor writes them down like any other
 * slice, and a slice whose value came back blank would vanish from the ring on the next launch.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneHandedNeedsTest {

    private fun ring(vararg kinds: OneHandedSliceKind) = OneHandedRing(
        id = "ring",
        name = "Ring",
        kind = OneHandedRingKind.STATIC,
        slices = kinds.map { OneHandedSlice(it, it.id) },
    )

    @Test
    fun aRingOfAppsAsksForNothing() {
        val needs = OneHandedNeeds.of(
            ring(OneHandedSliceKind.APP, OneHandedSliceKind.ACTION, OneHandedSliceKind.SLIDER, OneHandedSliceKind.RING),
        )

        assertFalse(needs.any)
        assertFalse(needs.nowPlaying)
        assertFalse(needs.calendar)
        assertFalse(needs.foreground)
        assertFalse(needs.position)
    }

    @Test
    fun anEmptyRingAsksForNothing() {
        assertFalse(OneHandedNeeds.of(ring()).any)
    }

    @Test
    fun eachLiveSliceAsksForItsOwnSource() {
        val nowPlaying = OneHandedNeeds.of(ring(OneHandedSliceKind.NOW_PLAYING))
        assertTrue(nowPlaying.nowPlaying)
        assertFalse(nowPlaying.calendar)
        assertFalse(nowPlaying.foreground)
        assertFalse(nowPlaying.position)

        val calendar = OneHandedNeeds.of(ring(OneHandedSliceKind.CALENDAR))
        assertTrue(calendar.calendar)
        assertFalse(calendar.nowPlaying)

        val app = OneHandedNeeds.of(ring(OneHandedSliceKind.CURRENT_APP))
        assertTrue(app.foreground)
        assertFalse(app.nowPlaying)

        val position = OneHandedNeeds.of(ring(OneHandedSliceKind.SONG_POSITION))
        assertTrue(position.position)
        assertFalse(position.nowPlaying)
    }

    @Test
    fun thePositionFollowsTheSessionWhicheverSliceAsksForIt() {
        assertTrue(OneHandedNeeds.of(ring(OneHandedSliceKind.SONG_POSITION)).followsTheSession)
        assertTrue(OneHandedNeeds.of(ring(OneHandedSliceKind.NOW_PLAYING)).followsTheSession)
        assertFalse(OneHandedNeeds.of(ring(OneHandedSliceKind.CALENDAR)).followsTheSession)
    }

    @Test
    fun aRecentRingAsksForTheWholePhonesRecentAppsAndNothingElse() {
        val recent = OneHandedRing(
            id = "recent",
            kind = OneHandedRingKind.RECENT,
            slices = listOf(OneHandedSlice(OneHandedSliceKind.NOW_PLAYING, OneHandedSliceKind.NOW_PLAYING.id)),
        )

        val needs = OneHandedNeeds.of(recent)

        // The ring's own slices are not read for a recent ring: the list is the whole phone's,
        // and the one read it needs is usage access.
        assertTrue(needs.recent)
        assertFalse(needs.nowPlaying)
        assertTrue(needs.any)
    }

    @Test
    fun aLiveSliceComesBackFromDisk() {
        val saved = OneHandedSlice(OneHandedSliceKind.NOW_PLAYING, OneHandedSliceKind.NOW_PLAYING.id)

        val reloaded = OneHandedSlice.fromJson(saved.toJson())

        assertEquals(OneHandedSliceKind.NOW_PLAYING, reloaded?.kind)
        assertEquals(OneHandedSliceKind.NOW_PLAYING.id, reloaded?.value)
    }
}

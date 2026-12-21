package app.uncomplace

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.PieSetup
import app.uncomplace.data.PieSlice
import app.uncomplace.data.PieSliceKind
import app.uncomplace.data.PieStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The setup and the launch history outlive the process: a ring that forgets its slices on a
 * restart is worse than no ring, and "recent apps" is only honest if it is this launcher's own
 * record of what it opened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PieStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aChangeToTheSetupIsOnDiskForTheNextRun() {
        val store = PieStore(context)
        store.edit { it.copy(handleLengthDp = 200, enabled = false) }

        val reloaded = PieStore(context)
        assertEquals(200, reloaded.setup.handleLengthDp)
        assertFalse(reloaded.setup.enabled)
    }

    @Test
    fun recentAppsAreMostRecentFirstWithoutDuplicates() {
        val store = PieStore(context)
        store.recordLaunch(ComponentName("app.test", "A"))
        store.recordLaunch(ComponentName("app.test", "B"))
        store.recordLaunch(ComponentName("app.test", "A"))

        val reloaded = PieStore(context)
        assertEquals(
            listOf("app.test/A", "app.test/B"),
            reloaded.recent,
        )
    }

    @Test
    fun theRecentListIsCappedAtWhatARingCanHold() {
        val store = PieStore(context)
        (0 until PieSetup.MAX_SLICES + 6).forEach { index ->
            store.recordLaunch(ComponentName("app.test", "Activity$index"))
        }
        assertEquals(PieSetup.MAX_SLICES, PieStore(context).recent.size)
        assertEquals("app.test/Activity${PieSetup.MAX_SLICES + 5}", PieStore(context).recent.first())
    }

    @Test
    fun aRingOfYourOwnIsAddedAndItsSlicesAreKept() {
        val store = PieStore(context)
        val ring = store.addRing("Mine")
        store.putRing(
            ring.copy(slices = listOf(PieSlice(PieSliceKind.ACTION, "flashlight"))),
        )

        val reloaded = PieStore(context).setup.ring(ring.id)
        assertNotNull(reloaded)
        assertEquals(1, reloaded!!.slices.size)
        assertEquals("flashlight", reloaded.slices.single().value)
    }

    @Test
    fun removingARingAlsoRemovesTheSlicesThatPointedAtIt() {
        val store = PieStore(context)
        val ring = store.addRing("Mine")
        val primary = store.setup.ring(PieSetup.PRIMARY_RING_ID)!!
        store.putRing(
            primary.copy(
                slices = primary.slices + PieSlice(PieSliceKind.RING, ring.id),
            ),
        )
        store.removeRing(ring.id)

        val reloaded = PieStore(context).setup
        assertEquals(null, reloaded.ring(ring.id))
        assertTrue(
            reloaded.ring(PieSetup.PRIMARY_RING_ID)!!
                .slices.none { it.kind == PieSliceKind.RING && it.value == ring.id },
        )
    }

    @Test
    fun thePrimaryRingCannotBeRemoved() {
        val store = PieStore(context)
        store.removeRing(PieSetup.PRIMARY_RING_ID)
        assertNotNull(PieStore(context).setup.ring(PieSetup.PRIMARY_RING_ID))
    }

    @Test
    fun anExportedSetupImportsBackUnchanged() {
        val store = PieStore(context)
        store.edit { it.copy(sizeDp = 300, side = app.uncomplace.data.PieSide.LEFT) }
        val exported = store.export()

        val fresh = PieStore(context)
        fresh.reset()
        assertTrue(fresh.import(exported).isSuccess)
        assertEquals(300, PieStore(context).setup.sizeDp)
        assertEquals(app.uncomplace.data.PieSide.LEFT, PieStore(context).setup.side)
    }

    @Test
    fun resetPutsTheDefaultRingBack() {
        val store = PieStore(context)
        store.edit { it.copy(enabled = false, sizeDp = 200) }
        store.reset()
        assertEquals(PieSetup.Default, PieStore(context).setup)
    }
}

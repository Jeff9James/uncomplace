package app.uncomplace

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSlice
import app.uncomplace.data.OneHandedSliceKind
import app.uncomplace.data.OneHandedStore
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
class OneHandedStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aChangeToTheSetupIsOnDiskForTheNextRun() {
        val store = OneHandedStore(context)
        store.edit { it.copy(handleLengthDp = 200, enabled = false) }

        val reloaded = OneHandedStore(context)
        assertEquals(200, reloaded.setup.handleLengthDp)
        assertFalse(reloaded.setup.enabled)
    }

    @Test
    fun recentAppsAreMostRecentFirstWithoutDuplicates() {
        val store = OneHandedStore(context)
        store.recordLaunch(ComponentName("app.test", "A"))
        store.recordLaunch(ComponentName("app.test", "B"))
        store.recordLaunch(ComponentName("app.test", "A"))

        val reloaded = OneHandedStore(context)
        assertEquals(
            listOf("app.test/A", "app.test/B"),
            reloaded.recent,
        )
    }

    @Test
    fun theRecentListIsCappedAtWhatARingCanHold() {
        val store = OneHandedStore(context)
        (0 until OneHandedSetup.MAX_SLICES + 6).forEach { index ->
            store.recordLaunch(ComponentName("app.test", "Activity$index"))
        }
        assertEquals(OneHandedSetup.MAX_SLICES, OneHandedStore(context).recent.size)
        assertEquals("app.test/Activity${OneHandedSetup.MAX_SLICES + 5}", OneHandedStore(context).recent.first())
    }

    @Test
    fun aRingOfYourOwnIsAddedAndItsSlicesAreKept() {
        val store = OneHandedStore(context)
        val ring = store.addRing("Mine")
        store.putRing(
            ring.copy(slices = listOf(OneHandedSlice(OneHandedSliceKind.ACTION, "flashlight"))),
        )

        val reloaded = OneHandedStore(context).setup.ring(ring.id)
        assertNotNull(reloaded)
        assertEquals(1, reloaded!!.slices.size)
        assertEquals("flashlight", reloaded.slices.single().value)
    }

    @Test
    fun removingARingAlsoRemovesTheSlicesThatPointedAtIt() {
        val store = OneHandedStore(context)
        val ring = store.addRing("Mine")
        val primary = store.setup.ring(OneHandedSetup.PRIMARY_RING_ID)!!
        store.putRing(
            primary.copy(
                slices = primary.slices + OneHandedSlice(OneHandedSliceKind.RING, ring.id),
            ),
        )
        store.removeRing(ring.id)

        val reloaded = OneHandedStore(context).setup
        assertEquals(null, reloaded.ring(ring.id))
        assertTrue(
            reloaded.ring(OneHandedSetup.PRIMARY_RING_ID)!!
                .slices.none { it.kind == OneHandedSliceKind.RING && it.value == ring.id },
        )
    }

    @Test
    fun thePrimaryRingCannotBeRemoved() {
        val store = OneHandedStore(context)
        store.removeRing(OneHandedSetup.PRIMARY_RING_ID)
        assertNotNull(OneHandedStore(context).setup.ring(OneHandedSetup.PRIMARY_RING_ID))
    }

    @Test
    fun anExportedSetupImportsBackUnchanged() {
        val store = OneHandedStore(context)
        store.edit { it.copy(sizeDp = 300, side = app.uncomplace.data.OneHandedSide.LEFT) }
        val exported = store.export()

        val fresh = OneHandedStore(context)
        fresh.reset()
        assertTrue(fresh.import(exported).isSuccess)
        assertEquals(300, OneHandedStore(context).setup.sizeDp)
        assertEquals(app.uncomplace.data.OneHandedSide.LEFT, OneHandedStore(context).setup.side)
    }

    @Test
    fun resetPutsTheDefaultRingBack() {
        val store = OneHandedStore(context)
        store.edit { it.copy(enabled = false, sizeDp = 200) }
        store.reset()
        assertEquals(OneHandedSetup.Default, OneHandedStore(context).setup)
    }
}

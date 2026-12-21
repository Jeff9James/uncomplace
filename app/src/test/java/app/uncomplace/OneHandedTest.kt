package app.uncomplace

import app.uncomplace.data.OneHandedHold
import app.uncomplace.data.OneHandedHolds
import app.uncomplace.data.OneHandedRings
import app.uncomplace.data.OneHandedStepAside
import app.uncomplace.data.OneHandedAction
import app.uncomplace.data.OneHandedRing
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedSlice
import app.uncomplace.data.OneHandedSliceKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The one handed mode's structure: what a hold runs, which ring is open, and the apps the ring
 * stays out of.
 *
 * Robolectric, because the two round-trip tests write the setup out with `org.json`, and the plain
 * JVM unit-test runtime ships a stubbed one whose every method throws. The other ten tests are
 * pure and would run anywhere.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneHandedTest {

    // --- what a hold runs ---------------------------------------------------------------------

    @Test
    fun `a bare action id is still a hold on an action`() {
        assertEquals(
            OneHandedHold.Action(OneHandedAction.FLASHLIGHT),
            OneHandedHolds.parse("flashlight"),
        )
    }

    @Test
    fun `each target is read from the form it is written in`() {
        assertEquals(OneHandedHold.Action(OneHandedAction.BACK), OneHandedHolds.parse("action:back"))
        assertEquals(
            OneHandedHold.App("com.example/.Main"),
            OneHandedHolds.parse("app:com.example/.Main"),
        )
        assertEquals(OneHandedHold.Ring("system"), OneHandedHolds.parse("ring:system"))
        assertEquals(OneHandedHold.AppInfo, OneHandedHolds.parse("appinfo"))
    }

    @Test
    fun `a target this app cannot run reads as nothing`() {
        assertNull(OneHandedHolds.parse(""))
        assertNull(OneHandedHolds.parse("   "))
        assertNull(OneHandedHolds.parse("nonsense"))
        assertNull(OneHandedHolds.parse("action:nonsense"))
        assertNull(OneHandedHolds.parse("ring:"))
        assertNull(OneHandedHolds.parse("app:"))
    }

    @Test
    fun `every target survives being written and read back`() {
        val targets = listOf(
            OneHandedHold.Action(OneHandedAction.RECENTS),
            OneHandedHold.App("com.example/.Main"),
            OneHandedHold.Ring("sound"),
            OneHandedHold.AppInfo,
        )
        targets.forEach { hold ->
            assertEquals(hold, OneHandedHolds.parse(OneHandedHolds.format(hold)))
        }
    }

    @Test
    fun `app info is offered only where there is an app to show`() {
        val rings = listOf(OneHandedRing("primary"), OneHandedRing("system"))
        val appSlice = OneHandedSlice(OneHandedSliceKind.APP, "com.example/.Main")
        val actionSlice = OneHandedSlice(OneHandedSliceKind.ACTION, "flashlight")

        assertTrue(OneHandedHolds.offersFor(appSlice, rings).contains(OneHandedHold.AppInfo))
        assertFalse(OneHandedHolds.offersFor(actionSlice, rings).contains(OneHandedHold.AppInfo))
        assertTrue(OneHandedHolds.offersForRing(rings).contains(OneHandedHold.Ring("system")))
        assertFalse(OneHandedHolds.offersForRing(rings).contains(OneHandedHold.AppInfo))
        assertEquals(
            OneHandedAction.entries.size + rings.size + 1,
            OneHandedHolds.offersFor(appSlice, rings).size,
        )
    }

    // --- rings inside rings -------------------------------------------------------------------

    @Test
    fun `a ring inside a ring comes back to its parent`() {
        var stack = OneHandedRings.open(OneHandedSetup.PRIMARY_RING_ID)
        assertFalse(OneHandedRings.canGoBack(stack))

        stack = OneHandedRings.descend(stack, OneHandedSetup.SYSTEM_RING_ID)
        assertEquals(OneHandedSetup.SYSTEM_RING_ID, OneHandedRings.current(stack, ""))
        assertTrue(OneHandedRings.canGoBack(stack))

        stack = OneHandedRings.descend(stack, OneHandedSetup.SOUND_RING_ID)
        assertEquals(OneHandedSetup.SOUND_RING_ID, OneHandedRings.current(stack, ""))

        stack = OneHandedRings.back(stack)
        assertEquals(OneHandedSetup.SYSTEM_RING_ID, OneHandedRings.current(stack, ""))

        stack = OneHandedRings.back(stack)
        assertEquals(OneHandedSetup.PRIMARY_RING_ID, OneHandedRings.current(stack, ""))
        assertFalse(OneHandedRings.canGoBack(stack))
    }

    @Test
    fun `a ring that names itself does not go deeper, and the top never pops away`() {
        val stack = OneHandedRings.open(OneHandedSetup.PRIMARY_RING_ID)
        assertEquals(stack, OneHandedRings.descend(stack, OneHandedSetup.PRIMARY_RING_ID))
        assertEquals(stack, OneHandedRings.back(stack))
        assertEquals(stack, OneHandedRings.back(OneHandedRings.back(stack)))
        assertEquals("fallback", OneHandedRings.current(emptyList(), "fallback"))
    }

    // --- stepping aside -----------------------------------------------------------------------

    @Test
    fun `the ring steps aside only in the apps it was told`() {
        val list = listOf("com.example.game")
        assertTrue(OneHandedStepAside.blocks(list, "com.example.game"))
        assertTrue(OneHandedStepAside.blocks(list, "COM.EXAMPLE.GAME"))
        assertFalse(OneHandedStepAside.blocks(list, "com.example.other"))
        assertFalse(OneHandedStepAside.blocks(emptyList(), "com.example.game"))
    }

    @Test
    fun `an unknown foreground never blocks the ring`() {
        val list = listOf("com.example.game")
        assertFalse(OneHandedStepAside.blocks(list, null))
        assertFalse(OneHandedStepAside.blocks(list, ""))
        assertFalse(OneHandedStepAside.blocks(list, "  "))
    }

    @Test
    fun `toggling an app adds it once and takes it out again`() {
        var list = OneHandedStepAside.toggle(emptyList(), "com.example.game")
        assertEquals(listOf("com.example.game"), list)
        list = OneHandedStepAside.toggle(list, "com.example.game")
        assertTrue(list.isEmpty())

        list = OneHandedStepAside.toggle(listOf("com.example.game"), "com.example.video")
        assertEquals(listOf("com.example.game", "com.example.video"), list)
        assertTrue(OneHandedStepAside.contains(list, "COM.EXAMPLE.VIDEO"))
    }

    // --- the setup remembers both --------------------------------------------------------------

    @Test
    fun `the setup writes the step-aside list and a ring's hold, and reads them back`() {
        val setup = OneHandedSetup.Default.copy(
            stepAside = listOf("com.example.game"),
            rings = OneHandedSetup.Default.rings.map { ring ->
                if (ring.id == OneHandedSetup.SYSTEM_RING_ID) {
                    ring.copy(hold = "action:lock-screen")
                } else {
                    ring
                }
            },
        )
        val back = OneHandedSetup.fromJson(setup.toJson())

        assertEquals(listOf("com.example.game"), back.stepAside)
        assertEquals(
            "action:lock-screen",
            back.rings.first { it.id == OneHandedSetup.SYSTEM_RING_ID }.hold,
        )
        assertTrue(back.ignoredFields.isEmpty())
    }

    @Test
    fun `a setup without either field still opens the ring it always did`() {
        val back = OneHandedSetup.fromJson(OneHandedSetup.Default.toJson())
        assertTrue(back.stepAside.isEmpty())
        assertTrue(back.rings.all { it.hold.isBlank() })
        assertEquals(OneHandedSetup.PRIMARY_RING_ID, back.primaryRingId)
    }
}

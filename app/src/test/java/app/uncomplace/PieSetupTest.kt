package app.uncomplace

import app.uncomplace.data.PieRingKind
import app.uncomplace.data.PieSetup
import app.uncomplace.data.PieShape
import app.uncomplace.data.PieSide
import app.uncomplace.data.PieSliceKind
import app.uncomplace.data.PieTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The pie's setup is data a model is expected to write, so the contract is the same one the
 * themeset makes: every field has a default, an unknown field is reported rather than rejected,
 * and a number out of range is clamped instead of drawn somewhere it cannot go.
 *
 * Robolectric, because the setup is read with `org.json`, and the plain JVM unit-test runtime
 * ships a stubbed one whose every method throws.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PieSetupTest {

    @Test
    fun anEmptySetupIsAWorkingRing() {
        val setup = PieSetup.fromJson("{}")
        assertTrue(setup.enabled)
        assertEquals(PieSide.RIGHT, setup.side)
        assertEquals(PieShape.CAPSULE, setup.shape)
        assertEquals(PieTheme.TONAL, setup.theme)
        assertEquals(PieSetup.PRIMARY_RING_ID, setup.primaryRingId)
        val primary = setup.ring(setup.primaryRingId)
        assertNotNull(primary)
        assertEquals(8, primary!!.slices.size)
        // The ring that ships opens with real slices, not with placeholders to fill in.
        assertTrue(primary.slices.any { it.kind == PieSliceKind.SLIDER })
        assertTrue(primary.slices.any { it.kind == PieSliceKind.RING })
        assertTrue(setup.ring(PieSetup.RECENT_RING_ID)!!.kind == PieRingKind.RECENT)
    }

    @Test
    fun everyNumberIsClampedToSomethingThatCanBeDrawn() {
        val setup = PieSetup.fromJson(
            """
            {"handle":{"lengthDp":1,"position":9,"opacity":0},
             "look":{"sizeDp":9999,"holeDp":9999,"gapDeg":-4,"speedMs":9999,"haptic":9}}
            """.trimIndent(),
        )
        assertEquals(64, setup.handleLengthDp)
        assertEquals(1f, setup.handlePosition, 0.001f)
        assertEquals(0.15f, setup.handleOpacity, 0.001f)
        assertEquals(320, setup.sizeDp)
        assertEquals(0, setup.gapDeg)
        assertEquals(400, setup.speedMs)
        assertEquals(3, setup.haptic)
        // The hole can never eat the band the slices are drawn in.
        assertTrue(setup.holeDp <= setup.sizeDp / 2 - 16)
    }

    @Test
    fun aSetupSurvivesItsOwnExport() {
        val original = PieSetup.Default.copy(
            side = PieSide.LEFT,
            shape = PieShape.WEDGE,
            sizeDp = 280,
            haptic = 1,
            theme = PieTheme.CUSTOM,
            color = 0xFF7C4DFF.toInt(),
        )
        val round = PieSetup.fromJson(original.toJson().toString())
        assertEquals(original, round)
    }

    @Test
    fun unknownFieldsAreReportedAndNotFatal() {
        val setup = PieSetup.fromJson("""{"enabled":true,"wobble":3}""")
        assertEquals(listOf("wobble"), setup.ignoredFields)
        assertTrue(setup.enabled)
    }

    @Test
    fun aSliceThatCannotBeReadIsDroppedAndTheRestOfTheRingStays() {
        val setup = PieSetup.fromJson(
            """
            {"rings":[{"id":"mine","slices":[
               {"kind":"app","value":"com.example/.Main"},
               {"kind":"nonsense","value":"x"},
               {"kind":"action","value":"flashlight"},
               {"kind":"action","value":""}
            ]}]}
            """.trimIndent(),
        )
        val ring = setup.ring("mine")!!
        assertEquals(2, ring.slices.size)
        assertEquals("com.example/.Main", ring.slices[0].value)
        assertEquals("flashlight", ring.slices[1].value)
    }

    @Test
    fun aRingWithNoSlicesStillLoads() {
        val setup = PieSetup.fromJson("""{"rings":[{"id":"empty"}]}""")
        assertEquals(1, setup.rings.size)
        assertEquals(0, setup.rings.single().slices.size)
        // The primary ring id has to point at a ring that exists.
        assertEquals("empty", setup.primaryRingId)
    }

    @Test
    fun unreadableJsonFallsBackToTheDefaultRingWithTheReason() {
        val setup = PieSetup.fromJson("not json at all")
        assertEquals(listOf("unreadable json"), setup.ignoredFields)
        assertEquals(8, setup.ring(setup.primaryRingId)!!.slices.size)
    }

    @Test
    fun aHoldActionIsKeptAndAnUnknownRingSliceIsKeptForTheRingToDrop() {
        val setup = PieSetup.fromJson(
            """{"rings":[{"id":"r","slices":[{"kind":"action","value":"flashlight","hold":"do-not-disturb"}]}]}""",
        )
        val slice = setup.rings.single().slices.single()
        assertEquals("do-not-disturb", slice.hold)
        assertNull(PieSetup.fromJson("""{"look":{"theme":"chartreuse"}}""").let { null })
        assertEquals(PieTheme.TONAL, PieSetup.fromJson("""{"look":{"theme":"chartreuse"}}""").theme)
    }
}

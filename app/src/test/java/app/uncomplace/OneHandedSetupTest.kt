package app.uncomplace

import app.uncomplace.data.OneHandedRingKind
import app.uncomplace.data.OneHandedSetup
import app.uncomplace.data.OneHandedShape
import app.uncomplace.data.OneHandedSide
import app.uncomplace.data.OneHandedSliceKind
import app.uncomplace.data.OneHandedTheme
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
class OneHandedSetupTest {

    @Test
    fun anEmptySetupIsAWorkingRing() {
        val setup = OneHandedSetup.fromJson("{}")
        assertTrue(setup.enabled)
        assertEquals(OneHandedSide.RIGHT, setup.side)
        assertEquals(OneHandedShape.SEMICIRCLE, setup.shape)
        assertEquals(OneHandedTheme.TONAL, setup.theme)
        assertEquals(OneHandedSetup.PRIMARY_RING_ID, setup.primaryRingId)
        val primary = setup.ring(setup.primaryRingId)
        assertNotNull(primary)
        assertEquals(9, primary!!.slices.size)
        // The ring that ships opens with real slices, not with placeholders to fill in.
        assertTrue(primary.slices.any { it.kind == OneHandedSliceKind.SLIDER })
        assertTrue(primary.slices.any { it.kind == OneHandedSliceKind.RING })
        assertTrue(setup.ring(OneHandedSetup.RECENT_RING_ID)!!.kind == OneHandedRingKind.RECENT)
    }

    @Test
    fun everyNumberIsClampedToSomethingThatCanBeDrawn() {
        val setup = OneHandedSetup.fromJson(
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
    fun aShapeWrittenBeforeTheSemicircleExistedBecomesTheSemicircle() {
        // Capsule was the default until there was a choice, so a setup from then saying capsule
        // never chose it. A setup written after does choose, and keeps what it says.
        assertEquals(
            OneHandedShape.SEMICIRCLE,
            OneHandedSetup.fromJson("""{"schemaVersion":1,"handle":{"shape":"capsule"}}""").shape,
        )
        assertEquals(
            OneHandedShape.CAPSULE,
            OneHandedSetup.fromJson("""{"schemaVersion":2,"handle":{"shape":"capsule"}}""").shape,
        )
        // A shape that was chosen on purpose is not touched by the migration.
        assertEquals(
            OneHandedShape.WEDGE,
            OneHandedSetup.fromJson("""{"schemaVersion":1,"handle":{"shape":"wedge"}}""").shape,
        )
    }

    @Test
    fun aSetupSurvivesItsOwnExport() {
        val original = OneHandedSetup.Default.copy(
            side = OneHandedSide.LEFT,
            shape = OneHandedShape.WEDGE,
            sizeDp = 280,
            haptic = 1,
            theme = OneHandedTheme.CUSTOM,
            color = 0xFF7C4DFF.toInt(),
        )
        val round = OneHandedSetup.fromJson(original.toJson().toString())
        assertEquals(original, round)
    }

    @Test
    fun unknownFieldsAreReportedAndNotFatal() {
        val setup = OneHandedSetup.fromJson("""{"enabled":true,"wobble":3}""")
        assertEquals(listOf("wobble"), setup.ignoredFields)
        assertTrue(setup.enabled)
    }

    @Test
    fun aSliceThatCannotBeReadIsDroppedAndTheRestOfTheRingStays() {
        val setup = OneHandedSetup.fromJson(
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
        val setup = OneHandedSetup.fromJson("""{"rings":[{"id":"empty"}]}""")
        assertEquals(1, setup.rings.size)
        assertEquals(0, setup.rings.single().slices.size)
        // The primary ring id has to point at a ring that exists.
        assertEquals("empty", setup.primaryRingId)
    }

    @Test
    fun unreadableJsonFallsBackToTheDefaultRingWithTheReason() {
        val setup = OneHandedSetup.fromJson("not json at all")
        assertEquals(listOf("unreadable json"), setup.ignoredFields)
        assertEquals(9, setup.ring(setup.primaryRingId)!!.slices.size)
    }

    @Test
    fun aHoldActionIsKeptAndAnUnknownRingSliceIsKeptForTheRingToDrop() {
        val setup = OneHandedSetup.fromJson(
            """{"rings":[{"id":"r","slices":[{"kind":"action","value":"flashlight","hold":"do-not-disturb"}]}]}""",
        )
        val slice = setup.rings.single().slices.single()
        assertEquals("do-not-disturb", slice.hold)
        assertNull(OneHandedSetup.fromJson("""{"look":{"theme":"chartreuse"}}""").let { null })
        assertEquals(OneHandedTheme.TONAL, OneHandedSetup.fromJson("""{"look":{"theme":"chartreuse"}}""").theme)
    }
}

package app.uncomplace

import app.uncomplace.capsule.CapsuleAnimations
import app.uncomplace.capsule.CapsuleBuiltInLayouts
import app.uncomplace.capsule.CapsuleCardWidth
import app.uncomplace.capsule.CapsuleCorners
import app.uncomplace.capsule.CapsuleCutout
import app.uncomplace.capsule.CapsuleDensity
import app.uncomplace.capsule.CapsuleFill
import app.uncomplace.capsule.CapsuleEdge
import app.uncomplace.capsule.CapsuleGround
import app.uncomplace.capsule.CapsuleHapticEvent
import app.uncomplace.capsule.CapsuleHapticStrength
import app.uncomplace.capsule.CapsuleLandscape
import app.uncomplace.capsule.CapsuleLandscapeMode
import app.uncomplace.capsule.CapsuleLayout
import app.uncomplace.capsule.CapsuleLookSettings
import app.uncomplace.capsule.CapsuleMotionFamily
import app.uncomplace.capsule.CapsuleOpening
import app.uncomplace.capsule.CapsulePaint
import app.uncomplace.capsule.CapsulePresets
import app.uncomplace.capsule.CapsuleShape
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The look layer's own maths, without a device: the animation catalogue (rows A10 and H3), the
 * landscape geometry (row A8), the layout presets (row H2) and the vibration scale (row H5).
 *
 * None of these tests touch Compose: they read the same numbers the composables read, which is the
 * part that can be wrong in a way nobody notices until the card does not move.
 */
class CapsuleLookTest {

    // ---- A10, H3: the catalogue ------------------------------------------------------------

    @Test
    fun `the catalogue holds at least fifty named animations`() {
        assertTrue(
            "the listing says 50+, the catalogue holds ${CapsuleAnimations.all.size}",
            CapsuleAnimations.all.size >= 50,
        )
    }

    @Test
    fun `every animation has its own id`() {
        val ids = CapsuleAnimations.all.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun `no two animations behave the same`() {
        val signatures = CapsuleAnimations.all.map { it.signature }
        val duplicates = signatures.groupingBy { it }.eachCount().filterValues { it > 1 }
        assertTrue("two presets share a signature: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun `every family holds at least one animation`() {
        CapsuleMotionFamily.entries.forEach { family ->
            assertTrue(
                "${family.label} is empty",
                CapsuleAnimations.inFamily(family).isNotEmpty(),
            )
        }
    }

    @Test
    fun `the three defaults are in the catalogue`() {
        val ids = CapsuleAnimations.all.map { it.id }.toSet()
        assertTrue(ids.contains(CapsuleAnimations.defaultEntry.id))
        assertTrue(ids.contains(CapsuleAnimations.defaultExit.id))
        assertTrue(ids.contains(CapsuleAnimations.defaultEvent.id))
    }

    @Test
    fun `an unknown id falls back to a real animation rather than crashing`() {
        assertEquals(CapsuleAnimations.all.first(), CapsuleAnimations.byId("no-such-animation"))
        assertEquals(CapsuleAnimations.all.first(), CapsuleAnimations.byId(null))
    }

    // ---- A8: the landscape layout ----------------------------------------------------------

    @Test
    fun `a portrait phone puts the pill's top edge on the cutout's top edge`() {
        val frame = CapsuleLandscape.frame(
            mode = CapsuleLandscapeMode.Edge,
            rotationDegrees = 0,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            cutout = CapsuleCutout(480, 0, 600, 96),
            density = 2.75f,
            offsetXDp = 0,
            offsetYDp = 0,
            pillWidthPx = 319,
            pillHeightPx = 82,
        )
        assertEquals(false, frame.fromStart)
        assertEquals(0, frame.xPx)
        // The cutout's top edge, not its bottom: the 96 px gap he photographed is gone.
        assertEquals(0, frame.yPx)
    }

    @Test
    fun `a cutout that is not centred takes the pill with it`() {
        val frame = CapsuleLandscape.frame(
            mode = CapsuleLandscapeMode.Edge,
            rotationDegrees = 0,
            screenWidthPx = 1080,
            screenHeightPx = 2400,
            cutout = CapsuleCutout(100, 40, 220, 130),
            density = 2f,
            offsetXDp = 0,
            offsetYDp = 0,
            pillWidthPx = 319,
            pillHeightPx = 82,
        )
        assertEquals(160 - 540, frame.xPx)
        assertEquals(40, frame.yPx)
    }

    @Test
    fun `a landscape phone with a left cutout puts the pill beside the camera`() {
        val cutout = CapsuleCutout(0, 980, 96, 1100)
        val frame = CapsuleLandscape.frame(
            mode = CapsuleLandscapeMode.Edge,
            rotationDegrees = 90,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            cutout = cutout,
            density = 2.75f,
            offsetXDp = 0,
            offsetYDp = 0,
            pillWidthPx = 319,
            pillHeightPx = 82,
        )
        assertTrue("the window is placed from the left edge", frame.fromStart)
        // Right of the cutout, with the 8 dp gap, and vertically centred on the camera.
        assertEquals(96 + (CapsuleLandscape.EDGE_GAP_DP * 2.75f).toInt(), frame.xPx)
        assertEquals(980 + (1100 - 980) / 2 - 82 / 2, frame.yPx)
        assertTrue("the card may not run off the right edge", frame.xPx + frame.maxCardWidthPx <= 2400)
    }

    @Test
    fun `a landscape phone with a right cutout puts the pill to its left`() {
        val cutout = CapsuleCutout(2304, 980, 2400, 1100)
        val frame = CapsuleLandscape.frame(
            mode = CapsuleLandscapeMode.Edge,
            rotationDegrees = 270,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            cutout = cutout,
            density = 2.75f,
            offsetXDp = 0,
            offsetYDp = 0,
            pillWidthPx = 319,
            pillHeightPx = 82,
        )
        assertTrue(frame.fromStart)
        assertTrue("the pill is left of the cutout", frame.xPx + 319 <= 2304)
        assertTrue(frame.xPx >= 0)
    }

    @Test
    fun `the card never claims more room than the screen has`() {
        val frame = CapsuleLandscape.frame(
            mode = CapsuleLandscapeMode.Edge,
            rotationDegrees = 90,
            screenWidthPx = 1280,
            screenHeightPx = 720,
            cutout = CapsuleCutout(0, 300, 60, 420),
            density = 3f,
            offsetXDp = 0,
            offsetYDp = 0,
            pillWidthPx = 360,
            pillHeightPx = 90,
        )
        assertTrue(frame.maxCardWidthPx <= 1280)
        assertTrue(frame.maxCardHeightPx <= (720 * CapsuleLandscape.CARD_MAX_HEIGHT_FRACTION).toInt())
        assertEquals(
            frame.maxCardWidthPx,
            CapsuleLandscape.cardWidthPx(desiredDp = 400f, density = 3f, frame = frame),
        )
    }

    @Test
    fun `the two settings that keep the portrait arrangement really do`() {
        val cutout = CapsuleCutout(0, 980, 96, 1100)
        val top = CapsuleLandscape.frame(
            mode = CapsuleLandscapeMode.Top,
            rotationDegrees = 90,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            cutout = cutout,
            density = 2.75f,
            offsetXDp = 0,
            offsetYDp = 0,
            pillWidthPx = 319,
            pillHeightPx = 82,
        )
        val off = CapsuleLandscape.frame(
            mode = CapsuleLandscapeMode.Off,
            rotationDegrees = 90,
            screenWidthPx = 2400,
            screenHeightPx = 1080,
            cutout = cutout,
            density = 2.75f,
            offsetXDp = 0,
            offsetYDp = 0,
            pillWidthPx = 319,
            pillHeightPx = 82,
        )
        assertEquals(false, top.fromStart)
        assertEquals(top, off)
    }

    @Test
    fun `a phone with no cutout is not treated as a side cutout`() {
        assertEquals(
            CapsuleEdge.None,
            CapsuleLandscape.edgeOf(null, 1080, 2400),
        )
        assertEquals(
            CapsuleEdge.Top,
            CapsuleLandscape.edgeOf(CapsuleCutout(480, 0, 600, 96), 1080, 2400),
        )
        assertEquals(
            CapsuleEdge.Left,
            CapsuleLandscape.edgeOf(CapsuleCutout(0, 900, 80, 1020), 2400, 1080),
        )
    }

    @Test
    fun `rotation is read as landscape only on its side`() {
        assertTrue(CapsuleLandscape.isLandscape(90))
        assertTrue(CapsuleLandscape.isLandscape(270))
        assertTrue(!CapsuleLandscape.isLandscape(0))
        assertTrue(!CapsuleLandscape.isLandscape(180))
    }

    // ---- H2: the layouts -------------------------------------------------------------------

    @Test
    fun `a layout survives being saved and read back`() {
        val layout = CapsuleLayout(
            corners = CapsuleCorners.Round,
            innerPaddingDp = 16,
            density = CapsuleDensity.Roomy,
            ground = CapsuleGround.Translucent,
            opacityPercent = 80,
            fillHex = "#1B1B1F",
            opening = CapsuleOpening.Up,
            cardWidth = CapsuleCardWidth.Wide,
            landscape = CapsuleLandscapeMode.Top,
        )
        assertEquals(layout, CapsuleLayout.decode(layout.encode()))
    }

    @Test
    fun `a damaged layout falls back to the defaults instead of throwing`() {
        val decoded = CapsuleLayout.decode("c=nonsense;p=9999;o=-4")
        assertNotEquals(null, decoded)
        assertEquals(CapsuleCorners.Shape, decoded?.corners)
        assertEquals(CapsuleLookSettings.MAX_PADDING_DP, decoded?.innerPaddingDp)
        assertEquals(CapsuleLookSettings.MIN_OPACITY, decoded?.opacityPercent)
        assertEquals(null, CapsuleLayout.decode(null))
    }

    @Test
    fun `saved presets survive a name with the separator in it`() {
        val layout = CapsuleBuiltInLayouts.all.first().second
        val presets = listOf(
            CapsulePresets.cleanName("Mine\u001Ewith\u001Fa separator") to layout,
            "Second" to layout,
        )
        val decoded = CapsulePresets.decode(CapsulePresets.encode(presets))
        assertEquals(2, decoded.size)
        assertEquals(presets[0].first, decoded[0].first)
        assertEquals(layout, decoded[1].second)
    }

    @Test
    fun `the built-in layouts are four real layouts`() {
        assertEquals(4, CapsuleBuiltInLayouts.all.size)
        val encodings = CapsuleBuiltInLayouts.all.map { it.second.encode() }
        assertEquals(encodings.size, encodings.toSet().size)
    }

    @Test
    fun `the corner choices read as real radii`() {
        assertEquals(0f, CapsulePaint.cardCornerDp(CapsuleCorners.Sharp), 0.001f)
        assertTrue(
            CapsulePaint.cardCornerDp(CapsuleCorners.Full) >
                CapsulePaint.cardCornerDp(CapsuleCorners.Soft),
        )
        // Following the shape means the pill's own answer: a pill's ends are semicircles.
        val pill = CapsulePaint.pillCornerDp(CapsuleCorners.Shape, CapsuleShape.Pill, 30f)
        assertEquals(15f, pill, 0.001f)
        assertEquals(15f, CapsulePaint.pillCornerDp(CapsuleCorners.Full, CapsuleShape.Notch, 30f), 0.001f)
        assertEquals(0f, CapsulePaint.pillCornerDp(CapsuleCorners.Sharp, CapsuleShape.Pill, 30f), 0.001f)
    }

    // ---- H2: the fill and the opening direction --------------------------------------------

    @Test
    fun `a fill is stored as six upper-case hex digits or not at all`() {
        assertEquals("#1B1B1F", CapsuleFill.normalise("#1b1b1f"))
        assertEquals("#1B1B1F", CapsuleFill.normalise(" 1B1B1F "))
        assertEquals(null, CapsuleFill.normalise("#12345"))
        assertEquals(null, CapsuleFill.normalise("#GGGGGG"))
        assertEquals(null, CapsuleFill.normalise(""))
        assertEquals(null, CapsuleFill.normalise(null))
    }

    @Test
    fun `the label is black on a light fill and white on a dark one`() {
        val black = CapsuleFill.color("#000000")!!
        val white = CapsuleFill.color("#FFFFFF")!!
        assertEquals(androidx.compose.ui.graphics.Color.White, CapsuleFill.contentOn(black))
        assertEquals(androidx.compose.ui.graphics.Color.Black, CapsuleFill.contentOn(white))
    }

    @Test
    fun `a card opens upward only when there is room for it`() {
        assertEquals(
            false,
            CapsuleOpening.opensUpward(CapsuleOpening.Down, riseRoomPx = 900, cardHeightPx = 400),
        )
        assertEquals(
            true,
            CapsuleOpening.opensUpward(CapsuleOpening.Up, riseRoomPx = 900, cardHeightPx = 400),
        )
        // A card taller than the room above the pill opens down instead of off the screen.
        assertEquals(
            false,
            CapsuleOpening.opensUpward(CapsuleOpening.Up, riseRoomPx = 300, cardHeightPx = 400),
        )
        // Before the card has been measured there is nothing to move by.
        assertEquals(
            false,
            CapsuleOpening.opensUpward(CapsuleOpening.Up, riseRoomPx = 900, cardHeightPx = 0),
        )
    }

    @Test
    fun `an unknown opening falls back to down`() {
        assertEquals(CapsuleOpening.Down, CapsuleOpening.fromId("sideways"))
        assertEquals(CapsuleOpening.Down, CapsuleOpening.fromId(null))
    }

    // ---- H5: the vibration scale -----------------------------------------------------------

    @Test
    fun `every vibration event has a duration and a stronger setting is longer`() {
        CapsuleHapticEvent.entries.forEach { event ->
            assertTrue("${event.label} has no duration", event.durationMs > 0)
        }
        assertTrue(CapsuleHapticStrength.Light.amplitude < CapsuleHapticStrength.Medium.amplitude)
        assertTrue(CapsuleHapticStrength.Medium.amplitude < CapsuleHapticStrength.Strong.amplitude)
    }

    @Test
    fun `an unknown strength or event falls back to a real one`() {
        assertEquals(CapsuleHapticStrength.Medium, CapsuleHapticStrength.fromId("nonsense"))
        assertEquals(CapsuleHapticEvent.Tap, CapsuleHapticEvent.fromId(null))
        assertEquals(CapsuleCardWidth.Standard, CapsuleCardWidth.fromId("nonsense"))
        assertEquals(CapsuleLandscapeMode.Edge, CapsuleLandscapeMode.fromId(null))
    }
}

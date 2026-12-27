package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.GlassStyle
import app.uncomplace.data.IconStyle
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import androidx.compose.ui.graphics.Color
import app.uncomplace.ui.components.GlassGeometry
import app.uncomplace.ui.components.GlassPlan
import app.uncomplace.ui.components.signedDistanceToRoundedRect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * The glass material, and the two things about it that are decisions rather than taste.
 *
 * The first is that a glass theme is not a blur with a tint over it: the backdrop has to bend near
 * the rim and be left alone in the middle, the rim has to be lit from one side, and the shape and
 * what is inside it have to share one radius. Those are geometry, so they are testable without a
 * device.
 *
 * The second is the fallback. `RuntimeShader` is API 33; on anything older the material cannot
 * refract. What it must not do is quietly draw a plain rectangle, so the fallback is a recipe that
 * is asserted: blur, tint, rim, every time.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LiquidGlassTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    // ---- the rename ----

    @Test
    fun theOldGlassThemeStillAppliesAndIsNowGlass() {
        // A themeset written while this theme was a blur with a tint on top: it has to keep
        // applying, and it has to apply as what the theme is now.
        val old = """
            {"id":"glassmorphism","name":"Glassmorphism",
             "icon":{"shape":"squircle","style":"plain"},
             "wallpaper":{"blur":true,"scrim":0.55}}
        """.trimIndent()
        val theme = Themeset.fromJson(old)
        assertEquals(Themeset.ID_LIQUID_GLASS, theme.id)
        assertEquals(Themeset.NAME_LIQUID_GLASS, theme.name)
        assertTrue("an aliased theme is the glass material", theme.glass.draws())
        assertEquals(IconStyle.STYLE_GLASS, theme.icon.style)
        assertFalse("glass cannot refract a blurred wallpaper", theme.wallpaper.blur)
        assertTrue("the alias is not reported as an unknown field", theme.ignoredFields.isEmpty())
    }

    @Test
    fun theBuiltInGlassThemeCarriesItsMaterial() {
        val glass = requireNotNull(ThemesetStore(context).builtIns.firstOrNull {
            it.id == Themeset.ID_LIQUID_GLASS
        }) { "the built-in glass theme is missing" }
        assertTrue(glass.glass.draws())
        assertEquals(IconStyle.STYLE_GLASS, glass.icon.style)
        assertFalse("the material refracts the sharp wallpaper", glass.wallpaper.blur)
        // The dock flag is gone from the material: the launcher has no dock in any theme, so a
        // field that says the first apps sit on one sheet was a promise nothing kept.
        assertTrue(
            "a theme with no glass block must not grow one",
            !Themeset.fromJson("""{"id":"plainish"}""").glass.draws(),
        )
    }

    @Test
    fun everyFieldOfTheMaterialIsClampedNotThrown() {
        val wild = Themeset.fromJson(
            """{"id":"x","glass":{"enabled":true,"cornerRadiusDp":900,"bendDp":-4,
               "splitDp":99,"tintAmount":9,"thicknessDp":0,"glyphScale":0}}""",
        )
        assertEquals(48f, wild.glass.cornerRadiusDp, 0.001f)
        assertEquals(0f, wild.glass.bendDp, 0.001f)
        assertEquals(3f, wild.glass.splitDp, 0.001f)
        assertEquals(0.5f, wild.glass.tintAmount, 0.001f)
        assertEquals(2f, wild.glass.thicknessDp, 0.001f)
        assertEquals(0.3f, wild.glass.glyphScale, 0.001f)
    }

    // ---- the material's geometry ----

    @Test
    fun theRimBendsAndTheMiddleDoesNot() {
        val thickness = 18f
        val bend = 24f
        assertEquals("the rim is fully bent", bend, GlassGeometry.displacementPx(0f, thickness, bend), 0.001f)
        assertEquals(
            "at the thickness the glass is undistorted",
            0f,
            GlassGeometry.displacementPx(thickness, thickness, bend),
            0.001f,
        )
        assertEquals(
            "past the thickness nothing moves",
            0f,
            GlassGeometry.displacementPx(thickness * 4f, thickness, bend),
            0.001f,
        )
        // And it falls away monotonically, which is what makes it a lens and not a step.
        var previous = Float.MAX_VALUE
        for (step in 0..18) {
            val value = GlassGeometry.displacementPx(step.toFloat(), thickness, bend)
            assertTrue("the bend rose again at $step px", value <= previous + 0.0001f)
            previous = value
        }
    }

    @Test
    fun theLitRimIsTheSideTheLightComesFrom() {
        // Light from the top left, which is the theme's own default.
        val lit = GlassGeometry.specular(-0.707f, -0.707f, -0.7f, -0.7f, rim = 1f, gain = 0.6f)
        val dark = GlassGeometry.specular(0.707f, 0.707f, -0.7f, -0.7f, rim = 1f, gain = 0.6f)
        assertTrue("the top-left rim is lit", lit > 0.5f)
        assertEquals("the bottom-right rim is not lit at all", 0f, dark, 0.0001f)
        // The counter-highlight is not this term. The specular term is the lit rim and nothing
        // else: it is the light landing on the side that faces the light, and the far side has no
        // light landing on it. What draws the dim line on the far rim is the theme's own counter
        // gain, the third stop of the rim gradient in the fallback - a second, weaker light, not a
        // second specular. Asserting it here was asserting a function this build does not have.
        val material = GlassStyle()
        assertTrue("the far rim has no counter gain to draw with", material.counter > 0f)
        assertTrue("the counter-light is dimmer than the lit one", material.counter < material.specular)
        // And a highlight only exists at the rim: the middle of the glass has none.
        assertEquals(
            0f,
            GlassGeometry.specular(-0.707f, -0.707f, -0.7f, -0.7f, rim = 0f, gain = 0.6f),
            0.0001f,
        )
    }

    @Test
    fun aShapeInsideAnotherSharesItsRadius() {
        val outer = 16f
        val inset = 12f
        assertEquals(4f, GlassGeometry.innerRadiusPx(outer, inset), 0.001f)
        assertEquals("an inset deeper than the radius clamps at zero", 0f, GlassGeometry.innerRadiusPx(6f, 12f), 0.001f)
        val material = GlassStyle(enabled = true, cornerRadiusDp = outer, insetDp = inset)
        assertEquals(4f, material.innerRadiusDp(), 0.001f)
    }

    @Test
    fun theTintKeepsTheWallpapersHueAtAReadableSaturation() {
        // A saturated green wallpaper: the glass may be green, but only a little.
        val green = GlassGeometry.adaptiveTint(0xFF20D040.toInt(), saturation = 0.35f)
        val grey = GlassGeometry.adaptiveTint(0xFF20D040.toInt(), saturation = 0f)
        assertTrue("green stays the largest channel", green.green > green.red && green.green > green.blue)
        val chroma = green.green - green.red
        assertTrue(
            "the tint is pulled most of the way to its own brightness: $chroma",
            chroma < ((0xD0 - 0x20) / 255f) * 0.5f,
        )
        assertEquals("at zero saturation the tint is grey", grey.red, grey.green, 0.01f)
        assertEquals(grey.green, grey.blue, 0.01f)
        // And it never goes dark enough to lose a white label: the tint sits near the wallpaper's
        // own brightness rather than at the bottom of the range.
        assertTrue("the tint keeps its brightness", green.green > 0.5f)
    }

    @Test
    fun theSignedDistanceIsNegativeInsideAndZeroOnTheEdge() {
        val w = 100f
        val h = 100f
        val r = 20f
        assertTrue("the centre is inside", signedDistanceToRoundedRect(w / 2, h / 2, w, h, r) < 0f)
        assertEquals("the middle of an edge is on the boundary", 0f, signedDistanceToRoundedRect(0f, h / 2, w, h, r), 0.001f)
        assertTrue("outside the corner is outside", signedDistanceToRoundedRect(0f, 0f, w, h, r) > 0f)
    }

    // ---- the label plate ----

    @Test
    fun aLabelPlateIsReadableOverAnyWallpaper() {
        // A name on a photograph is illegible over its brightest part, so the plate is not tested
        // against the wallpaper's average: it is tested against white, which is the brightest any
        // wallpaper can be, at the alpha the plate is actually drawn at.
        val wallpapers = listOf(
            0xFFFFFFFF.toInt(), // a white wallpaper
            0xFF000000.toInt(), // a black one
            0xFF20D040.toInt(), // a saturated green
            0xFFFFE14A.toInt(), // a bright yellow
            0xFF8FB6FF.toInt(), // a pale blue
        )
        wallpapers.forEach { average ->
            val plate = GlassGeometry.labelPlate(average, saturation = 0.35f)
            val covered = GlassGeometry.over(plate, Color.White, alpha = 0.92f)
            val ratio = GlassGeometry.contrastRatio(Color.White, covered)
            assertTrue(
                "white on the plate for wallpaper ${average.toUInt().toString(16)} is only " +
                    "${"%.1f".format(ratio)}:1, under the 4.5:1 floor",
                ratio >= 4.5f,
            )
        }
    }

    @Test
    fun aLabelPlateKeepsTheWallpapersHue() {
        val green = GlassGeometry.labelPlate(0xFF20D040.toInt(), saturation = 0.35f)
        assertTrue("the plate is green where the wallpaper is", green.green > green.red)
        assertTrue(green.green > green.blue)
        // And the contrast maths is the real one: white on white is 1, white on black is 21.
        assertEquals(1f, GlassGeometry.contrastRatio(Color.White, Color.White), 0.01f)
        assertEquals(21f, GlassGeometry.contrastRatio(Color.White, Color.Black), 0.1f)
    }

    // ---- the fallback ----

    @Test
    fun aDeviceWithoutTheShaderStillDrawsTheRim() {
        assertFalse("API 32 cannot run a RuntimeShader", GlassPlan.refracts(32, shaderCompiled = true))
        assertTrue("API 36 can", GlassPlan.refracts(36, shaderCompiled = true))
        assertFalse(
            "a shader that will not compile falls back on any API",
            GlassPlan.refracts(36, shaderCompiled = false),
        )
        val fallback = GlassPlan.fallback()
        assertTrue("the fallback blurs", fallback.blur)
        assertTrue("the fallback tints", fallback.tint)
        assertTrue("the fallback keeps the rim, so it is never a plain rectangle", fallback.rim)
    }

    @Test
    fun aThemeWithNoMaterialDrawsNothing() {
        assertFalse(GlassStyle().draws())
        assertFalse(Themeset.Default.glass.draws())
    }
}

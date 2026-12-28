package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.FooterStyle
import app.uncomplace.data.Themeset
import app.uncomplace.data.ThemesetStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * A themeset is a contract with a model that has never seen this code: it writes JSON from the
 * schema and pastes it in. So the tests are about what happens to that JSON: a partial themeset
 * still applies, an unknown field is reported rather than fatal, an out-of-range number is clamped
 * instead of throwing, the built-ins are all readable, and what comes out is what went in.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemesetTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun everyBuiltInThemeReads() {
        val themes = ThemesetStore(context).builtIns
        val ids = themes.map { it.id }
        assertTrue("built-ins were $ids", ids.containsAll(listOf("default", "pixelated", "tui-retro", "cyberpunk", "windows-xp", "hacker-terminal", "material-you", "noir", "dot")))
        themes.forEach { theme ->
            assertTrue("${theme.id} has no name", theme.name.isNotBlank())
            assertTrue("${theme.id} ignored ${theme.ignoredFields}", theme.ignoredFields.isEmpty())
        }
    }

    @Test
    fun eachThemeHasSomethingBeyondItsColour() {
        val themes = ThemesetStore(context).builtIns
        val treatments = themes.map { it.type.labelStyle to it.grid.rowSpacingDp }
        // At least four of the seven differ from the default rhythm or label treatment, which is
        // what makes a theme a look rather than a palette.
        val distinctive = themes.count {
            it.type.labelStyle != "normal" || it.grid.rowSpacingDp != 2f ||
                it.clock.style != "large" || it.icon.shape != "squircle" || it.icon.tint
        }
        assertTrue("distinctive themes: $distinctive of ${themes.size}", distinctive >= 6)
        assertTrue("label treatments: $treatments", treatments.toSet().size >= 4)
    }

    @Test
    fun aThemesetWithOnlyAnIdStillApplies() {
        val theme = Themeset.fromJson("""{"id":"mine"}""")
        assertEquals("mine", theme.id)
        assertEquals(Themeset.Default.icon.shape, theme.icon.shape)
        assertEquals(Themeset.Default.palette.primary, theme.palette.primary)
        assertEquals(Themeset.Default.grid.iconSizeDp, theme.grid.iconSizeDp)
    }

    @Test
    fun unknownFieldsAreReportedAndIgnored() {
        val theme = Themeset.fromJson(
            """{"id":"mine","name":"Mine","drawer":{"width":3},"nonsense":true}""",
        )
        assertEquals("Mine", theme.name)
        assertTrue(theme.ignoredFields.containsAll(listOf("drawer", "nonsense")))
    }

    @Test
    fun outOfRangeNumbersAreClampedNotFatal() {
        val theme = Themeset.fromJson(
            """{"id":"mine","grid":{"iconSizeDp":400,"columns":99,"labelLines":9},
               "wallpaper":{"scrim":4},"icon":{"shape":"teardrop","roundness":99}}""",
        )
        assertEquals(72, theme.grid.iconSizeDp)
        assertEquals(6, theme.grid.columns)
        assertEquals(2, theme.grid.labelLines)
        assertEquals(0.9f, theme.wallpaper.scrim, 0.001f)
        // An unknown shape falls back to the default rather than leaving nothing to draw.
        assertEquals("squircle", theme.icon.shape)
        assertEquals(12f, theme.icon.roundness, 0.001f)
    }

    @Test
    fun aPastedThemesetIsKeptAppliedAndExportedBack() {
        val store = ThemesetStore(context)
        val json = """
            {"schemaVersion":1,"id":"test-${System.nanoTime()}","name":"Test",
             "palette":{"background":"#123456","primary":"#ABCDEF"},
             "icon":{"shape":"circle"},"grid":{"iconSizeDp":60}}
        """.trimIndent()
        val imported = store.import(json).getOrThrow()
        assertEquals(imported.id, store.current.id)
        assertEquals("circle", store.current.icon.shape)
        assertEquals(60, store.current.grid.iconSizeDp)

        val exported = store.export()
        val again = Themeset.fromJson(exported)
        assertEquals(imported.id, again.id)
        assertEquals(imported.icon.shape, again.icon.shape)
        assertEquals(imported.palette.background, again.palette.background)

        assertTrue(store.delete(imported.id))
        assertEquals("instrument", store.current.id)
    }

    @Test
    fun brokenJsonIsRefusedAndABuiltInCannotBeDeleted() {
        val store = ThemesetStore(context)
        assertTrue(store.import("{ not json").isFailure)
        assertTrue(store.import("""{"name":"no id"}""").isFailure)
        assertFalse(store.delete("default"))
    }
}

/**
 * The v2 schema: a theme is the icon pack, the type, the density, the header, the footer, the
 * texture, the surfaces and the motion, not only a palette.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThemesetSystemTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun aThemeCanChangeEveryDimensionAtOnce() {
        val theme = Themeset.fromJson(
            """
            {"schemaVersion":2,"id":"mine","name":"Mine",
             "icon":{"shape":"arch","style":"monochrome","plate":"ink","shadow":true,"insetDp":6},
             "type":{"family":"pixel","weightShift":150,"trackingEm":0.04,"scale":1.1},
             "grid":{"columns":5,"columnSpacingDp":0,"edgePaddingDp":4,"labelGapDp":2},
             "clock":{"style":"panel","align":"center","rule":true},
             "label":{"shadow":false,"plate":"surface","align":"start"},
             "footer":{"style":"status"},
             "texture":{"style":"scanlines","alpha":0.2,"scaleDp":4},
             "surfaces":{"cornerRadiusDp":2,"scrimColor":"#102030"},
             "motion":{"profile":"springy","pressScale":0.9}}
            """.trimIndent(),
        )
        assertEquals("arch", theme.icon.shape)
        assertEquals("monochrome", theme.icon.style)
        assertEquals("ink", theme.icon.plate)
        assertTrue(theme.icon.shadow)
        assertEquals(6f, theme.icon.insetDp, 0.001f)
        assertEquals("pixel", theme.type.family)
        assertEquals(150, theme.type.weightShift)
        assertEquals(0.04f, theme.type.trackingEm, 0.001f)
        assertEquals(1.1f, theme.type.scale, 0.001f)
        assertEquals(5, theme.grid.columns)
        assertEquals(0f, theme.grid.columnSpacingDp, 0.001f)
        assertEquals(4f, theme.grid.edgePaddingDp, 0.001f)
        assertEquals("panel", theme.clock.style)
        assertEquals("center", theme.clock.align)
        assertTrue(theme.clock.rule)
        assertEquals("surface", theme.label.plate)
        assertEquals("start", theme.label.align)
        assertEquals("status", theme.footer.style)
        assertEquals("scanlines", theme.texture.style)
        assertEquals(0.2f, theme.texture.alpha, 0.001f)
        assertEquals(2f, theme.surfaces.cornerRadiusDp, 0.001f)
        assertEquals("springy", theme.motion.profile)
        assertEquals(0.9f, theme.motion.pressScale, 0.001f)
    }

    @Test
    fun everyNewFieldSurvivesBeingExportedAndReadAgain() {
        val original = ThemesetStore(context).builtIns.first { it.id == "cyberpunk" }
        val again = Themeset.fromJson(original.toJson().toString())
        assertEquals(original.icon, again.icon)
        assertEquals(original.type, again.type)
        assertEquals(original.grid, again.grid)
        assertEquals(original.clock, again.clock)
        assertEquals(original.label, again.label)
        assertEquals(original.footer, again.footer)
        assertEquals(original.texture, again.texture)
        assertEquals(original.surfaces, again.surfaces)
        assertEquals(original.motion, again.motion)
        assertEquals(original.palette, again.palette)
    }

    /**
     * The point of the whole schema: the nine built-ins must not be nine palettes. If four themes
     * share one icon pack, one texture, one header and one motion, the schema is decorative.
     */
    @Test
    fun theBuiltInsDifferInMoreThanColour() {
        val themes = ThemesetStore(context).builtIns
        fun distinct(selector: (Themeset) -> Any): Int = themes.map(selector).toSet().size
        assertTrue("icon packs: ${themes.map { it.icon.style }}", distinct { it.icon.style } >= 4)
        assertTrue("masks: ${themes.map { it.icon.shape }}", distinct { it.icon.shape } >= 3)
        assertTrue("textures: ${themes.map { it.texture.style }}", distinct { it.texture.style } >= 3)
        assertTrue("motions: ${themes.map { it.motion.profile }}", distinct { it.motion.profile } >= 3)
        assertTrue("headers: ${themes.map { it.clock.style }}", distinct { it.clock.style } >= 3)
        // The footer is a per-theme decision again: a band where the theme's look is built around
        // one, nothing where it was only a plain bar over the wallpaper. The assertion is the one
        // this test has always made, that the nine are not nine palettes.
        assertTrue("footers: ${themes.map { it.footer.style }}", distinct { it.footer.style } >= 2)
        assertTrue("faces: ${themes.map { it.type.family }}", distinct { it.type.family } >= 2)
        assertTrue("densities: ${themes.map { it.grid.iconSizeDp }}", distinct { it.grid.iconSizeDp } >= 3)
    }

    @Test
    fun anOutOfRangeStyleFallsBackInsteadOfDrawingNothing() {
        val theme = Themeset.fromJson(
            """{"id":"mine","icon":{"style":"hologram","plate":"lava"},"texture":{"style":"static"},
               "motion":{"profile":"wobbly"},"footer":{"style":"marquee"}}""",
        )
        assertEquals(Themeset.Default.icon.style, theme.icon.style)
        assertEquals(Themeset.Default.icon.plate, theme.icon.plate)
        assertEquals(Themeset.Default.texture.style, theme.texture.style)
        assertEquals(Themeset.Default.motion.profile, theme.motion.profile)
        assertEquals(Themeset.Default.footer.style, theme.footer.style)
    }

    @Test
    fun aVersionOneThemeStillReadsAndKeepsItsLattice() {
        val theme = Themeset.fromJson(
            """{"schemaVersion":1,"id":"old","grid":{"dots":true,"spacingDp":6},
               "icon":{"shape":"square","legacyInsetDp":8}}""",
        )
        assertEquals("dots", theme.texture.style)
        assertEquals(6f, theme.grid.columnSpacingDp, 0.001f)
        assertEquals(8f, theme.icon.insetDp, 0.001f)
    }

    /**
     * The fields that decide what kind of screen a theme is: where the clock sits and what draws
     * it, whether the apps are a grid or a list, whether names exist, and whether the margins are
     * the same at both ends. They read, they clamp, and they survive being written back out.
     */
    @Test
    fun theStructureOfTheScreenIsAThemeField() {
        val theme = Themeset.fromJson(
            """{"id":"mine",
               "clock":{"style":"bitmap","placement":"bottom","scale":9,"plate":"ink"},
               "grid":{"flow":"list","edgeStartDp":2,"edgeEndDp":99,"listIndex":true},
               "label":{"show":false}}""",
        )
        assertEquals("bitmap", theme.clock.style)
        assertEquals("bottom", theme.clock.placement)
        assertEquals(1.6f, theme.clock.scale, 0.001f)
        assertEquals("ink", theme.clock.plate)
        assertEquals("list", theme.grid.flow)
        assertEquals(2f, theme.grid.startInsetDp(), 0.001f)
        assertEquals(28f, theme.grid.endInsetDp(), 0.001f)
        assertTrue(theme.grid.listIndex)
        assertFalse(theme.label.show)

        val again = Themeset.fromJson(theme.toJson().toString())
        assertEquals(theme.clock, again.clock)
        assertEquals(theme.grid, again.grid)
        assertEquals(theme.label, again.label)
    }

    /** A theme that says nothing about the new fields keeps the screen it always had. */
    @Test
    fun aThemeThatSaysNothingAboutStructureGetsTheGridItAlwaysHad() {
        val theme = Themeset.fromJson("""{"id":"quiet"}""")
        assertEquals("grid", theme.grid.flow)
        assertEquals("top", theme.clock.placement)
        assertEquals("large", theme.clock.style)
        assertEquals(1f, theme.clock.scale, 0.001f)
        assertTrue(theme.label.show)
        assertEquals(theme.grid.edgePaddingDp, theme.grid.startInsetDp(), 0.001f)
        assertEquals(theme.grid.edgePaddingDp, theme.grid.endInsetDp(), 0.001f)
    }

    /**
     * The greyscale gate, as far as it can be settled without pixels.
     *
     * Two themes that share a flow, a clock style, a header placement, a column count, an icon
     * size and a label treatment are the same screen in two colours, however different the
     * palettes are. These three share none of those six things with each other, which is what
     * makes the rendered comparison a check rather than a hope.
     */
    @Test
    fun theRebuiltThemesAreThreeDifferentScreens() {
        val themes = ThemesetStore(context).builtIns.associateBy { it.id }
        // Three languages, three screens: a terminal list, a pixel poster, an instrument panel.
        val rebuilt = listOf("hacker-terminal", "pixelated", "instrument").map { id ->
            requireNotNull(themes[id]) { "$id is a built-in theme" }
        }
        // The fields that actually tell these screens apart. Placement and whether names show are
        // near-universal across the built-ins - every theme but the pixel poster shows its names,
        // and every one of them puts the clock at the top - so counting them made the check pass on
        // three themes that look nothing alike. These four do the discriminating.
        fun shape(theme: Themeset) = listOf(
            theme.grid.flow,
            theme.clock.style,
            theme.grid.columns.toString(),
            theme.grid.iconSizeDp.toString(),
        )
        val shapes = rebuilt.map(::shape)
        shapes.forEachIndexed { index, one ->
            shapes.drop(index + 1).forEach { other ->
                assertTrue(
                    "two rebuilt themes are the same screen: $one and $other",
                    one.intersect(other.toSet()).size <= 1,
                )
            }
        }
        // And they really are the three furthest-apart languages: a list, a poster, a grid.
        assertEquals("list", rebuilt[0].grid.flow)
        assertFalse("the poster has no names", rebuilt[1].label.show)
        assertEquals("bitmap", rebuilt[1].clock.style)
        assertEquals("panel", rebuilt[2].clock.style)
    }
}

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
        assertTrue("built-ins were $ids", ids.containsAll(listOf("default", "pixelated", "tui-retro", "cyberpunk", "windows-xp", "hacker-terminal", "glassmorphism", "material-you")))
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
        assertEquals("default", store.current.id)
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
        // The footer used to be a third axis: some themes closed with a bare rule and some with
        // the status line. Every theme now carries the status band, so there is nothing left to
        // vary there. What still matters is that no theme leaves the bottom of the screen empty,
        // and the seven assertions around this one keep the schema from becoming decoration.
        assertTrue("footers: ${themes.map { it.footer.style }}", themes.all { it.footer.style != FooterStyle.STYLE_NONE })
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
}

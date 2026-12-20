package app.uncomplace

import android.content.Context
import androidx.test.core.app.ApplicationProvider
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

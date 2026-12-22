package app.uncomplace

import app.uncomplace.data.OneHandedEdge
import app.uncomplace.data.OneHandedForms
import app.uncomplace.data.OneHandedHole
import app.uncomplace.data.OneHandedOutline
import app.uncomplace.data.OneHandedRingTheme
import app.uncomplace.data.OneHandedTile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ring's form, without a device.
 *
 * The point of this file is one rule: a theme is a form, not a paint job. A theme that changes
 * nothing but colours is exactly what he has called out twice — ten themes with one layout is ten
 * paint jobs — so every theme that is not the shipped one has to move at least two things about how
 * the ring is drawn, and the failure names the theme that fell short.
 */
class OneHandedLookTest {

    @Test
    fun `every theme but the shipped one changes the ring's form, not only its colours`() {
        OneHandedRingTheme.entries.forEach { theme ->
            if (theme == OneHandedRingTheme.EXPRESSIVE) return@forEach
            val differences = OneHandedForms.of(theme).differencesFrom(OneHandedForms.expressive)
            assertTrue(
                "${theme.label} changes only ${differences.size} of the ring's form " +
                    "($differences); a theme that recolours is a paint job",
                differences.size >= 2,
            )
        }
    }

    @Test
    fun `the shipped theme is the ring as it has always been drawn`() {
        assertEquals(
            emptyList<String>(),
            OneHandedForms.of(OneHandedRingTheme.EXPRESSIVE)
                .differencesFrom(OneHandedForms.expressive),
        )
    }

    @Test
    fun `monolith is one stone, with no tiles and no gaps`() {
        val form = OneHandedForms.of(OneHandedRingTheme.MONOLITH)
        assertEquals(0f, form.gapScale, 0.0001f)
        assertEquals(OneHandedTile.NONE, form.tile)
        // Filled, not cut: a cut-out middle put the label on the wallpaper, and dark ink on a dark
        // wallpaper is not a label. The stone carries its own ink.
        assertEquals(OneHandedHole.FILLED, form.hole)
        assertEquals(OneHandedEdge.HAIRLINE, form.edge)
        assertTrue("a monolith does not whisper", form.labelBold && form.labelCaps)
    }

    @Test
    fun `glass is a pane, no tiles, a rim, and a middle you can see through`() {
        val form = OneHandedForms.of(OneHandedRingTheme.GLASS)
        assertEquals(OneHandedTile.NONE, form.tile)
        assertEquals(OneHandedEdge.HAIRLINE, form.edge)
        assertEquals(OneHandedOutline.NONE, form.outline)
        assertEquals(OneHandedHole.FILLED, form.hole)
    }

    @Test
    fun `retro is printed, every wedge is outlined in ink on a paper ground`() {
        val form = OneHandedForms.of(OneHandedRingTheme.RETRO)
        assertEquals(OneHandedOutline.INK, form.outline)
        assertTrue("the ink needs room at each end of a wedge", form.gapScale > 1f)
        assertEquals(OneHandedTile.NONE, form.tile)
        assertTrue(form.outlineWidthDp > 0f)
    }

    /**
     * The middle disc's radius. The shipped ring floats its middle inside the band; a theme that
     * says its middle is one piece with its band takes the whole of the band's inner radius.
     */
    @Test
    fun `a theme whose middle is one piece with its band takes the whole inner radius`() {
        assertEquals(0.5f, OneHandedForms.expressive.holeDiscScale, 0.0001f)
        listOf(
            OneHandedRingTheme.MONOLITH,
            OneHandedRingTheme.GLASS,
            OneHandedRingTheme.RETRO,
            OneHandedRingTheme.NOIR,
            OneHandedRingTheme.DOT,
        ).forEach { theme ->
            assertEquals(
                "${theme.label} floats its middle inside its band",
                1f,
                OneHandedForms.of(theme).holeDiscScale,
                0.0001f,
            )
        }
    }

    @Test
    fun `a label is set in the case its theme asks for`() {
        assertEquals("media volume", OneHandedForms.expressive.label("media volume"))
        assertEquals("MEDIA VOLUME", OneHandedForms.monolith.label("media volume"))
    }

    @Test
    fun `theme ids are unique and an unknown id is the shipped theme`() {
        val ids = OneHandedRingTheme.entries.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
        assertEquals(OneHandedRingTheme.EXPRESSIVE, OneHandedRingTheme.fromId("not-a-theme"))
        assertEquals(OneHandedRingTheme.EXPRESSIVE, OneHandedRingTheme.fromId(null))
        assertEquals(OneHandedRingTheme.RETRO, OneHandedRingTheme.fromId("retro"))
        assertEquals(OneHandedRingTheme.NOIR, OneHandedRingTheme.fromId("noir"))
        assertEquals(OneHandedRingTheme.DOT, OneHandedRingTheme.fromId("dot"))
    }
}

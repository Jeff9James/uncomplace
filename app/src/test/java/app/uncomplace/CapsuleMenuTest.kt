package app.uncomplace

import app.uncomplace.capsule.CapsuleHalo
import app.uncomplace.capsule.CapsuleMenu
import app.uncomplace.capsule.MenuApp
import app.uncomplace.capsule.MenuEntry
import app.uncomplace.capsule.QuickNote
import app.uncomplace.capsule.QuickNotes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** The notch menu, the scratch notes and the halo's maths, without a device. */
class CapsuleMenuTest {

    private val phone = MenuApp("com.android.dialer/.DialerActivity", "Phone")
    private val camera = MenuApp("com.sec.android.app.camera/.Camera", "Camera")
    private val maps = MenuApp("com.google.android.apps.maps/.MapsActivity", "Maps")

    @Test
    fun `an app is added once, in the order it was added`() {
        var entries = CapsuleMenu.addApp(emptyList(), phone)
        entries = CapsuleMenu.addApp(entries, camera)
        entries = CapsuleMenu.addApp(entries, phone)
        assertEquals(2, entries.size)
        assertEquals(phone, (entries.first() as MenuEntry.App).app)
        assertEquals(camera, (entries.last() as MenuEntry.App).app)
    }

    @Test
    fun `the menu stops at its ceiling`() {
        var entries: List<MenuEntry> = emptyList()
        repeat(CapsuleMenu.MAX_ENTRIES + 4) { index ->
            entries = CapsuleMenu.addApp(
                entries,
                MenuApp("com.example.app$index/.Main", "App $index"),
            )
        }
        assertEquals(CapsuleMenu.MAX_ENTRIES, entries.size)
    }

    @Test
    fun `removing a row takes only that row`() {
        val entries = CapsuleMenu.addApp(
            CapsuleMenu.addApp(emptyList(), phone),
            camera,
        )
        val next = CapsuleMenu.remove(entries, MenuEntry.App(phone).id)
        assertEquals(1, next.size)
        assertEquals(camera, (next.first() as MenuEntry.App).app)
    }

    @Test
    fun `a folder is made only from apps that are not in the menu yet`() {
        var entries = CapsuleMenu.addApp(emptyList(), phone)
        entries = CapsuleMenu.addFolder(entries, "f1", " Travel ", listOf(camera, phone))
        val folder = entries.last() as MenuEntry.Folder
        assertEquals("Travel", folder.name)
        assertEquals(listOf(camera), folder.apps)
    }

    @Test
    fun `a folder with nothing in it is not created`() {
        assertTrue(CapsuleMenu.addFolder(emptyList(), "f1", "Empty", emptyList()).isEmpty())
        assertTrue(
            CapsuleMenu.addFolder(
                CapsuleMenu.addApp(emptyList(), phone),
                "f1",
                "Same",
                listOf(phone),
            ).size == 1,
        )
    }

    @Test
    fun `moving an app into a folder takes it out of the top level`() {
        var entries = CapsuleMenu.addApp(emptyList(), phone)
        entries = CapsuleMenu.addApp(entries, camera)
        entries = CapsuleMenu.addFolder(entries, "f1", "Travel", listOf(maps))
        entries = CapsuleMenu.addToFolder(entries, "f1", phone)
        assertEquals(1, entries.count { it is MenuEntry.App })
        val folder = entries.first { it is MenuEntry.Folder } as MenuEntry.Folder
        assertEquals(listOf(maps, phone), folder.apps)
    }

    @Test
    fun `an app is never in two folders at once`() {
        var entries = CapsuleMenu.addFolder(emptyList(), "f1", "One", listOf(phone))
        entries = CapsuleMenu.addFolder(entries, "f2", "Two", listOf(camera))
        entries = CapsuleMenu.addToFolder(entries, "f2", phone)
        val one = entries.first { it is MenuEntry.Folder && it.folderId == "f1" } as MenuEntry.Folder
        val two = entries.first { it is MenuEntry.Folder && it.folderId == "f2" } as MenuEntry.Folder
        assertTrue(one.apps.isEmpty())
        assertEquals(listOf(camera, phone), two.apps)
    }

    @Test
    fun `the menu survives a name with a tab, a newline, a comma and a semicolon`() {
        val awkward = MenuApp(
            "com.example.a b/.Main",
            "Tab\there\nand,comma;semicolon",
        )
        val entries = CapsuleMenu.addFolder(
            emptyList(),
            "f1",
            "Odd\tname\nhere",
            listOf(awkward),
        )
        assertEquals(entries, CapsuleMenu.decode(CapsuleMenu.encode(entries)))
    }

    @Test
    fun `a line the decoder cannot read is skipped, never guessed at`() {
        assertTrue(CapsuleMenu.decode("nonsense\n\n").isEmpty())
        assertTrue(CapsuleMenu.decode(null).isEmpty())
        val encoded = CapsuleMenu.encode(listOf(MenuEntry.App(phone)))
        assertEquals(1, CapsuleMenu.decode(encoded + "\nbroken").size)
    }

    @Test
    fun `text that is only whitespace is not a note`() {
        assertTrue(QuickNotes.add(emptyList(), "n1", "   \n  ", 1L).isEmpty())
    }

    @Test
    fun `notes are newest first and stop at the ceiling`() {
        var notes: List<QuickNote> = emptyList()
        repeat(QuickNotes.MAX_NOTES + 3) { index ->
            notes = QuickNotes.add(notes, "n$index", "note $index", index.toLong())
        }
        assertEquals(QuickNotes.MAX_NOTES, notes.size)
        assertEquals("n${QuickNotes.MAX_NOTES + 2}", notes.first().id)
    }

    @Test
    fun `editing a note to nothing deletes it`() {
        val notes = QuickNotes.add(emptyList(), "n1", "buy milk", 1L)
        assertTrue(QuickNotes.update(notes, "n1", "  ").isEmpty())
        assertEquals("buy milk and bread", QuickNotes.update(notes, "n1", " buy milk and bread ").first().text)
    }

    @Test
    fun `the first line of a note is the one that shows`() {
        val note = QuickNote("n1", "\n\nfirst line\nsecond", 1L)
        assertEquals("first line", QuickNotes.firstLine(note))
        assertEquals(10, QuickNotes.firstLine(QuickNote("n2", "0123456789abcdef", 1L), limit = 10).length)
    }

    @Test
    fun `notes survive a round trip`() {
        val notes = QuickNotes.add(emptyList(), "n1", "line one\nline two\ttabbed", 42L)
        assertEquals(notes, QuickNotes.decode(QuickNotes.encode(notes)))
    }

    @Test
    fun `the halo is centred on the cutout and clears it`() {
        val ring = CapsuleHalo.ring(500, 10, 560, 70, density = 2.75f)
        assertEquals(530f, ring!!.leftPx + ring.sizePx / 2f, 1f)
        assertEquals(40f, ring.topPx + ring.sizePx / 2f, 1f)
        // The cutout is 60px across, so its radius is 30; the ring's radius is outside that.
        assertTrue(ring.radiusPx > 30f)
        assertTrue(ring.radiusPx >= 30f + CapsuleHalo.GAP_DP * 2.75f)
        assertTrue(ring.strokePx > 0f)
    }

    @Test
    fun `a device with no cutout gets no ring`() {
        assertNull(CapsuleHalo.ring(0, 0, 0, 0, density = 3f))
        assertNull(CapsuleHalo.ring(500, 10, 500, 70, density = 3f))
    }

    @Test
    fun `the ring fills from nothing to a full circle`() {
        assertEquals(0f, CapsuleHalo.sweepDegrees(0), 0.001f)
        assertEquals(180f, CapsuleHalo.sweepDegrees(50), 0.001f)
        assertEquals(360f, CapsuleHalo.sweepDegrees(100), 0.001f)
        assertEquals(360f, CapsuleHalo.sweepDegrees(140), 0.001f)
        assertEquals(0f, CapsuleHalo.sweepDegrees(-5), 0.001f)
    }

    @Test
    fun `the halo's window is big enough for the glow`() {
        val ring = CapsuleHalo.ring(500, 10, 560, 70, density = 2.75f)!!
        val reach = ring.radiusPx + ring.strokePx / 2f + ring.strokePx * CapsuleHalo.GLOW_STROKES
        assertTrue(abs(ring.sizePx / 2f - reach) <= 1f)
    }
}

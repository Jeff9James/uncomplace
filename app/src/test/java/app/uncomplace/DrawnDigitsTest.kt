package app.uncomplace

import app.uncomplace.ui.components.AsciiDigits
import app.uncomplace.ui.components.BlockDigits
import app.uncomplace.ui.components.SegmentDigits
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The digits the drawn clocks are made of.
 *
 * A clock drawn out of a table is only as good as the table, and a table that is one row short
 * shows up on a phone as a digit with its bottom missing. These assertions are the check a
 * screenshot cannot give: every glyph is the size the drawing code assumes, every lit cell is
 * inside the box, and the two digits a reader can confuse with an empty display are not empty.
 */
class DrawnDigitsTest {

    @Test
    fun everyBlockDigitIsSevenRowsOfFiveCells() {
        assertEquals(10, BlockDigits.characters().size)
        ('0'..'9').forEach { digit ->
            val rows = BlockDigits.glyph(digit)
            assertEquals("$digit rows", BlockDigits.ROWS, rows.size)
            rows.forEach { row ->
                assertEquals("$digit row width", BlockDigits.COLUMNS, row.length)
                assertTrue("$digit has a mark outside the box: $row", row.all { it == '#' || it == '.' })
            }
            assertTrue("$digit draws nothing", rows.any { it.contains('#') })
        }
    }

    /** A digit is a shape, not a rectangle: no two digits are the same marks. */
    @Test
    fun noTwoBlockDigitsAreTheSameShape() {
        val shapes = ('0'..'9').map { BlockDigits.glyph(it) }
        assertEquals(10, shapes.toSet().size)
    }

    @Test
    fun aCharacterTheBlockClockCannotDrawIsBlankRatherThanBroken() {
        val rows = BlockDigits.glyph('X')
        assertEquals(BlockDigits.ROWS, rows.size)
        assertFalse(rows.any { it.contains('#') })
        assertFalse(BlockDigits.isLit('X', 0, 0))
    }

    @Test
    fun everyAsciiDigitIsThreeLinesOfThreeCharacters() {
        assertEquals(12, AsciiDigits.characters().size)
        AsciiDigits.characters().forEach { char ->
            val rows = AsciiDigits.glyph(char)
            assertEquals("$char rows", AsciiDigits.ROWS, rows.size)
            rows.forEach { row ->
                assertEquals("$char row width", AsciiDigits.COLUMNS, row.length)
            }
        }
    }

    /** The block the terminal clock draws is three lines, and the colon is one of them. */
    @Test
    fun theAsciiClockIsThreeLinesOfTheWholeTime() {
        val lines = AsciiDigits.lines("9:41")
        assertEquals(3, lines.size)
        assertEquals(AsciiDigits.COLUMNS * 4, lines.first().length)
        assertTrue("the colon is not drawn", lines[1].contains('.'))
    }

    @Test
    fun everySegmentDigitLightsOnlyTheSegmentsItHas() {
        assertEquals(10, SegmentDigits.characters().size)
        // Zero is the ring without the middle bar; eight is all seven; one is the right side.
        assertEquals(0b0111111, SegmentDigits.segments('0'))
        assertEquals(0b1111111, SegmentDigits.segments('8'))
        assertEquals(0b0000110, SegmentDigits.segments('1'))
        assertFalse("zero has no middle bar", SegmentDigits.isLit('0', 6))
        assertTrue("eight has a middle bar", SegmentDigits.isLit('8', 6))
        assertFalse("one has no top bar", SegmentDigits.isLit('1', 0))
    }

    @Test
    fun aSegmentOutsideTheSevenIsNotLit() {
        assertFalse(SegmentDigits.isLit('8', -1))
        assertFalse(SegmentDigits.isLit('8', 7))
    }
}

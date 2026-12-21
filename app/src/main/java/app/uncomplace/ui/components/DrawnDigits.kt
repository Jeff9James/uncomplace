package app.uncomplace.ui.components

/**
 * The digits a drawn clock is made of.
 *
 * Three of the clock styles do not set the time in a typeface at all: `bitmap` draws it as
 * blocks, `ascii` draws it in characters, and `hairline` draws it as thin segments. Each of them
 * needs the same thing, which is a table of which marks are lit for which digit, and that table
 * is data: it is checked by a unit test rather than by looking at a screenshot, so a digit that
 * is one row short is a failing test and not a smudge on somebody's phone.
 *
 * Everything here is pure: no Compose, no Android, so the tables can be asserted directly.
 */
object BlockDigits {

    /** A block digit is five cells across and seven tall. */
    const val COLUMNS = 5
    const val ROWS = 7

    /** The marks that are lit, row by row, `#` lit and `.` dark. */
    private val GLYPHS: Map<Char, List<String>> = mapOf(
        '0' to listOf(
            ".###.",
            "#...#",
            "#..##",
            "#.#.#",
            "##..#",
            "#...#",
            ".###.",
        ),
        '1' to listOf(
            "..#..",
            ".##..",
            "..#..",
            "..#..",
            "..#..",
            "..#..",
            ".###.",
        ),
        '2' to listOf(
            ".###.",
            "#...#",
            "....#",
            "...#.",
            "..#..",
            ".#...",
            "#####",
        ),
        '3' to listOf(
            "#####",
            "...#.",
            "..#..",
            "...#.",
            "....#",
            "#...#",
            ".###.",
        ),
        '4' to listOf(
            "...#.",
            "..##.",
            ".#.#.",
            "#..#.",
            "#####",
            "...#.",
            "...#.",
        ),
        '5' to listOf(
            "#####",
            "#....",
            "####.",
            "....#",
            "....#",
            "#...#",
            ".###.",
        ),
        '6' to listOf(
            "..##.",
            ".#...",
            "#....",
            "####.",
            "#...#",
            "#...#",
            ".###.",
        ),
        '7' to listOf(
            "#####",
            "....#",
            "...#.",
            "..#..",
            ".#...",
            ".#...",
            ".#...",
        ),
        '8' to listOf(
            ".###.",
            "#...#",
            "#...#",
            ".###.",
            "#...#",
            "#...#",
            ".###.",
        ),
        '9' to listOf(
            ".###.",
            "#...#",
            "#...#",
            ".####",
            "....#",
            "...#.",
            ".##..",
        ),
    )

    /** The rows of one character, or seven empty rows for anything this clock cannot draw. */
    fun glyph(char: Char): List<String> = GLYPHS[char] ?: List(ROWS) { ".".repeat(COLUMNS) }

    /** True when the cell at [column], [row] is lit. Out of range is dark, never a crash. */
    fun isLit(char: Char, column: Int, row: Int): Boolean {
        val rows = glyph(char)
        if (row !in rows.indices) return false
        return rows[row].getOrNull(column) == '#'
    }

    /** Every character the block clock can draw. */
    fun characters(): Set<Char> = GLYPHS.keys
}

/**
 * The same digits in characters, three rows tall, for the terminal clock.
 *
 * This is the classic terminal time: each digit is three characters wide and three rows tall, so
 * a time is a block of text a monospaced face lines up by itself. The colon is a dot on the
 * middle row, which is what a terminal would have drawn.
 */
/**
 * Seven segments, for the hairline clock: which of the seven are lit for each digit.
 *
 * Bit order is the standard one, clockwise from the top: a top, b top right, c bottom right,
 * d bottom, e bottom left, f top left, and g across the middle.
 */
object SegmentDigits {

    const val COUNT = 7

    private val MASKS: Map<Char, Int> = mapOf(
        '0' to 0b0111111,
        '1' to 0b0000110,
        '2' to 0b1011011,
        '3' to 0b1001111,
        '4' to 0b1100110,
        '5' to 0b1101101,
        '6' to 0b1111101,
        '7' to 0b0000111,
        '8' to 0b1111111,
        '9' to 0b1101111,
    )

    fun segments(char: Char): Int = MASKS[char] ?: 0

    fun isLit(char: Char, segment: Int): Boolean {
        if (segment !in 0 until COUNT) return false
        return (segments(char) shr segment) and 1 == 1
    }

    fun characters(): Set<Char> = MASKS.keys

    /**
     * Where a digit's ink actually falls across its box, in the same units as the box.
     *
     * A one is only the right-hand verticals, so its ink sits against the right edge of a full
     * width box: advancing by the full box leaves a hole where its empty left half is, and the
     * time reads as "9:4 1" with a stray bar. Advancing by the ink instead, plus one fixed gap,
     * makes every digit sit the same distance from its neighbour whatever shape it is.
     *
     * Returns null for a character with no lit segment at all.
     */
    fun inkSpan(char: Char, width: Float, stroke: Float, inset: Float): Pair<Float, Float>? {
        var left = Float.MAX_VALUE
        var right = -Float.MAX_VALUE
        fun add(from: Float, to: Float) {
            if (from < left) left = from
            if (to > right) right = to
        }
        val half = stroke / 2f
        if (isLit(char, 0) || isLit(char, 3) || isLit(char, 6)) add(inset, width - inset)
        if (isLit(char, 1) || isLit(char, 2)) add(width - half, width + half)
        if (isLit(char, 4) || isLit(char, 5)) add(-half, half)
        return if (right <= left) null else left to right
    }
}

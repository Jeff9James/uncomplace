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
object AsciiDigits {

    /** A character-clock digit is seven characters across and five lines tall. */
    const val ROWS = 5
    const val COLUMNS = 7

    /**
     * The glyphs, as a terminal banner draws them: every digit is the same seven characters wide
     * and the same five lines tall, so the time has one baseline and one rhythm.
     *
     * The three-line tables that terminals used to print are the reason this clock was unreadable:
     * an underscore sits at the bottom of its line box, so a three-line digit's top bar lands a
     * third of the way down and its bottom bar lands on the baseline, and the digits read as
     * different heights of the same shape. Five lines leave room for a top bar, a middle bar and a
     * bottom bar that are actually at the top, the middle and the bottom.
     */
    private val GLYPHS: Map<Char, List<String>> = mapOf(
        '0' to listOf(
            "  ___  ",
            " / _ \\ ",
            "| | | |",
            "| |_| |",
            " \\___/ ",
        ),
        '1' to listOf(
            "  _    ",
            " / |   ",
            " | |   ",
            " | |   ",
            " |_|   ",
        ),
        '2' to listOf(
            "  ___  ",
            " |__ \\ ",
            "   / / ",
            "  / /_ ",
            " |____|",
        ),
        '3' to listOf(
            "  ___  ",
            " |__ \\ ",
            "   _) |",
            "  __/ /",
            " |___/ ",
        ),
        '4' to listOf(
            "  _  _ ",
            " | || |",
            " | || |",
            " |__  |",
            "    |_|",
        ),
        '5' to listOf(
            "  ___  ",
            " | __| ",
            " | _|  ",
            " | |___",
            " |____|",
        ),
        '6' to listOf(
            "   __  ",
            "  / /  ",
            " | |   ",
            " | |__ ",
            "  \\___|",
        ),
        '7' to listOf(
            " _____ ",
            "|___  |",
            "   / / ",
            "  / /  ",
            " /_/   ",
        ),
        '8' to listOf(
            "  ___  ",
            " ( _ ) ",
            " / _ \\ ",
            "| (_) |",
            " \\___/ ",
        ),
        '9' to listOf(
            "  ___  ",
            " / _ \\ ",
            "| (_) |",
            " \\__, |",
            "   /_/ ",
        ),
        ':' to listOf(
            "       ",
            "   _   ",
            "  (_)  ",
            "   _   ",
            "  (_)  ",
        ),
        ' ' to listOf(
            "       ",
            "       ",
            "       ",
            "       ",
            "       ",
        ),
    )

    fun glyph(char: Char): List<String> = GLYPHS[char] ?: List(ROWS) { " ".repeat(COLUMNS) }

    fun characters(): Set<Char> = GLYPHS.keys

    /** The whole time as five lines of text, ready for a monospaced face. */
    fun lines(text: String): List<String> = (0 until ROWS).map { row ->
        text.map { glyph(it)[row] }.joinToString("")
    }
}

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
}

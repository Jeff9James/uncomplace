package app.uncomplace.capsule.cards

/**
 * The symbologies a card can carry.
 *
 * These are the four a loyalty card actually uses at a till. A 2D code (QR, Aztec, PDF417) is not
 * here: each of those needs its own error-correction encoder, and a half-correct QR scans nowhere
 * and looks like a bug in the card rather than a missing feature. The row is recorded as not built
 * in docs/CAPSULE-CARDS.md.
 */
enum class BarcodeFormat(
    val id: String,
    val label: String,
    val digitsOnly: Boolean,
    val lengths: Set<Int> = emptySet(),
) {
    Code128("code128", "Code 128", digitsOnly = false),
    Ean13("ean13", "EAN-13", digitsOnly = true, lengths = setOf(13)),
    Ean8("ean8", "EAN-8", digitsOnly = true, lengths = setOf(8)),
    UpcA("upca", "UPC-A", digitsOnly = true, lengths = setOf(12)),
    ;

    companion object {
        fun fromId(id: String?): BarcodeFormat = entries.firstOrNull { it.id == id } ?: Code128
    }
}

/** One card's code: which symbology, and the number it encodes. */
data class BarcodeSpec(val format: BarcodeFormat, val value: String)

/**
 * The encoders. Pure: no Android, no drawing, so the part that decides whether a card scans at a
 * till is tested on the JVM rather than on a phone.
 *
 * The output is a module string, one character per module, `1` for a bar and `0` for a space. The
 * quiet zone is the drawing's business (the card pads it), not the encoder's.
 */
object Barcodes {

    /** Code 128's stop symbol: six elements and the final two-module bar, 13 modules in all. */
    const val STOP = "1100011101011"

    /**
     * A Code 128 card wider than this is refused: the bars get thinner than a scanner resolves,
     * and a barcode that cannot be read is worse than one the person is told to shorten.
     */
    const val MAX_CODE128_CHARS = 30

    private const val START_A = 103
    private const val START_B = 104
    private const val START_C = 105

    /** EAN's three digit encodings, seven modules each. */
    private val L = arrayOf(
        "0001101", "0011001", "0010011", "0111101", "0100011",
        "0110001", "0101111", "0111011", "0110111", "0001011",
    )
    private val G = arrayOf(
        "0100111", "0110011", "0011011", "0100001", "0011101",
        "0111001", "0000101", "0010001", "0001001", "0010111",
    )
    private val R = arrayOf(
        "1110010", "1100110", "1101100", "1000010", "1011100",
        "1001110", "1010000", "1000100", "1001000", "1110100",
    )

    /** The first EAN-13 digit is not drawn; it picks L or G for each of the six that follow. */
    private val PARITY = arrayOf(
        "LLLLLL", "LLGLGG", "LLGGLG", "LLGGGL", "LGLLGG",
        "LGGLLG", "LGGGLL", "LGLGLG", "LGLGGL", "LGGLGL",
    )

    /** Why a card cannot be drawn, or null when it can. The reason is shown, not swallowed. */
    fun validate(spec: BarcodeSpec): String? {
        val value = spec.value.trim()
        if (value.isEmpty()) return "A card needs a number to encode"
        if (spec.format.digitsOnly) {
            if (!value.all { it in '0'..'9' }) return "${spec.format.label} holds digits only"
            if (value.length !in spec.format.lengths) {
                val wanted = spec.format.lengths.joinToString(" or ")
                return "${spec.format.label} is $wanted digits, and this is ${value.length}"
            }
            val expected = checkDigit(value.dropLast(1))
            val actual = value.last() - '0'
            if (expected != actual) {
                return "The check digit is $actual; ${spec.format.label} needs $expected"
            }
            return null
        }
        val bad = value.firstOrNull { it.code < 32 || it.code > 126 }
        if (bad != null) {
            return "Code 128 here holds printable ASCII; character ${bad.code} is not one of them"
        }
        if (value.length > MAX_CODE128_CHARS) {
            return "Keep a Code 128 card to $MAX_CODE128_CHARS characters so the bars stay wide " +
                "enough to scan"
        }
        return null
    }

    /** The modules for a card, or an empty string when [validate] refuses it. */
    fun symbols(spec: BarcodeSpec): String {
        if (validate(spec) != null) return ""
        val value = spec.value.trim()
        return when (spec.format) {
            BarcodeFormat.Code128 -> code128(value)
            BarcodeFormat.Ean13 -> ean13(value)
            BarcodeFormat.Ean8 -> ean8(value)
            // A UPC-A is an EAN-13 whose first digit is zero: the same 95 modules, no extra bar.
            BarcodeFormat.UpcA -> ean13("0$value")
        }
    }

    /**
     * The EAN check digit for the body of a code: every second digit from the right counts three
     * times, the rest once, and the check digit is what takes the total to a multiple of ten.
     */
    fun checkDigit(body: String): Int {
        var sum = 0
        body.reversed().forEachIndexed { index, digit ->
            sum += (digit - '0') * (if (index % 2 == 0) 3 else 1)
        }
        return (10 - sum % 10) % 10
    }

    /**
     * The Code 128 symbols for a value, checksum included: start code, the data, the check symbol.
     *
     * Subset C is used for an even run of four or more digits, because two digits per symbol is
     * what makes a long card number short enough to scan; everything else uses subset B, which
     * covers printable ASCII.
     */
    fun code128Codes(value: String): IntArray {
        val digits = value.isNotEmpty() && value.all { it in '0'..'9' }
        val useC = digits && value.length >= 4 && value.length % 2 == 0
        val codes = ArrayList<Int>(value.length + 3)
        codes += if (useC) START_C else START_B
        if (useC) {
            var index = 0
            while (index < value.length) {
                codes += value.substring(index, index + 2).toInt()
                index += 2
            }
        } else {
            value.forEach { codes += it.code - 32 }
        }
        var weighted = codes[0]
        for (position in 1 until codes.size) weighted += codes[position] * position
        codes += weighted % 103
        return codes.toIntArray()
    }

    fun code128(value: String): String {
        val symbols = StringBuilder()
        code128Codes(value).forEach { symbols.append(pattern(it)) }
        symbols.append(STOP)
        return symbols.toString()
    }

    /** 95 modules: guard, six digits with their parity, centre guard, six digits, guard. */
    fun ean13(value: String): String {
        val parity = PARITY[value[0] - '0']
        val symbols = StringBuilder(95)
        symbols.append("101")
        for (index in 1..6) {
            val digit = value[index] - '0'
            symbols.append(if (parity[index - 1] == 'L') L[digit] else G[digit])
        }
        symbols.append("01010")
        for (index in 7..12) symbols.append(R[value[index] - '0'])
        symbols.append("101")
        return symbols.toString()
    }

    /** 67 modules: guard, four L digits, centre guard, four R digits, guard. */
    fun ean8(value: String): String {
        val symbols = StringBuilder(67)
        symbols.append("101")
        for (index in 0..3) symbols.append(L[value[index] - '0'])
        symbols.append("01010")
        for (index in 4..7) symbols.append(R[value[index] - '0'])
        symbols.append("101")
        return symbols.toString()
    }

    /** One symbol, expanded from its six element widths into eleven modules. */
    fun pattern(code: Int): String {
        val widths = Code128Table.WIDTHS[code]
        val symbols = StringBuilder(11)
        var bar = true
        widths.forEach { width ->
            repeat(width - '0') { symbols.append(if (bar) '1' else '0') }
            bar = !bar
        }
        return symbols.toString()
    }

    /** The number as it is printed under the bars: long values grouped so a person can read it. */
    fun displayValue(spec: BarcodeSpec): String {
        val value = spec.value.trim()
        if (value.length <= 8) return value
        return value.chunked(4).joinToString(" ")
    }
}

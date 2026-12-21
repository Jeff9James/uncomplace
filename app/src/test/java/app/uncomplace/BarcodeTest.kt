package app.uncomplace

import app.uncomplace.capsule.cards.BarcodeFormat
import app.uncomplace.capsule.cards.BarcodeSpec
import app.uncomplace.capsule.cards.Barcodes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The four encoders, without a device.
 *
 * A barcode that does not scan looks exactly like a barcode, which is why these values are checked
 * against the published symbology tables rather than against whatever this code happens to
 * produce: the guards where the standard puts them, the check digit the standard asks for, and the
 * parity pattern that carries an EAN-13's first digit.
 */
class BarcodeTest {

    private val ean13 = BarcodeSpec(BarcodeFormat.Ean13, "5901234123457")

    @Test
    fun `an ean13 code is 95 modules with its guards where the standard puts them`() {
        val modules = Barcodes.symbols(ean13)
        assertEquals(95, modules.length)
        assertEquals("101", modules.substring(0, 3))
        assertEquals("01010", modules.substring(45, 50))
        assertEquals("101", modules.substring(92, 95))
    }

    @Test
    fun `the ean check digit is what takes the weighted sum to a multiple of ten`() {
        assertEquals(7, Barcodes.checkDigit("590123412345"))
        assertEquals(8, Barcodes.checkDigit("123456789012"))
    }

    @Test
    fun `an ean13 whose check digit is wrong is refused with the digit it needs`() {
        val wrong = BarcodeSpec(BarcodeFormat.Ean13, "5901234123456")
        val reason = Barcodes.validate(wrong)
        assertNotNull(reason)
        assertTrue(reason!!.contains("needs 7"))
        assertEquals("", Barcodes.symbols(wrong))
    }

    @Test
    fun `the first digit chooses L and G for the six after it`() {
        // 5901234123457: first digit 5, so the parity pattern is LGGLLG.
        val left = Barcodes.symbols(ean13).substring(3, 45)
        val expected = "0001011" + // 9, L
            "0100111" + // 0, G
            "0110011" + // 1, G
            "0010011" + // 2, L
            "0111101" + // 3, L
            "0011101" // 4, G
        assertEquals(expected, left)
    }

    @Test
    fun `a upc-a is the same bars as an ean13 with a leading zero`() {
        val upc = BarcodeSpec(BarcodeFormat.UpcA, "036000291452")
        val asEan = BarcodeSpec(BarcodeFormat.Ean13, "0036000291452")
        assertEquals(Barcodes.symbols(asEan), Barcodes.symbols(upc))
        assertEquals(95, Barcodes.symbols(upc).length)
    }

    @Test
    fun `an ean8 code is 67 modules with a centre guard`() {
        val modules = Barcodes.symbols(BarcodeSpec(BarcodeFormat.Ean8, "96385074"))
        assertEquals(67, modules.length)
        assertEquals("01010", modules.substring(31, 36))
    }

    @Test
    fun `code 128 opens with start B and closes with the stop symbol`() {
        val modules = Barcodes.symbols(BarcodeSpec(BarcodeFormat.Code128, "ABC"))
        assertTrue(modules.startsWith("11010010000"))
        assertTrue(modules.endsWith(Barcodes.STOP))
        // Start, three data symbols and the check symbol are 11 modules each; the stop is 13.
        assertEquals(5 * 11 + 13, modules.length)
    }

    @Test
    fun `the code 128 check symbol is the weighted sum modulo 103`() {
        // 104 (start B) + 33*1 + 34*2 + 35*3 = 310, and 310 % 103 = 1.
        assertEquals(listOf(104, 33, 34, 35, 1), Barcodes.code128Codes("ABC").toList())
    }

    @Test
    fun `an even run of four digits uses subset C, two digits a symbol`() {
        // 105 (start C) + 12*1 + 34*2 = 185, and 185 % 103 = 82.
        assertEquals(listOf(105, 12, 34, 82), Barcodes.code128Codes("1234").toList())
    }

    @Test
    fun `a code 128 card too long to scan is refused`() {
        val long = BarcodeSpec(BarcodeFormat.Code128, "A".repeat(Barcodes.MAX_CODE128_CHARS + 1))
        assertNotNull(Barcodes.validate(long))
        assertNull(Barcodes.validate(BarcodeSpec(BarcodeFormat.Code128, "A".repeat(20))))
    }

    @Test
    fun `a card with no number is refused`() {
        assertNotNull(Barcodes.validate(BarcodeSpec(BarcodeFormat.Code128, "   ")))
    }
}

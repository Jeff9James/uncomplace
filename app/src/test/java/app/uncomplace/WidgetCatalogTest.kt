package app.uncomplace

import app.uncomplace.ui.widgets.sizeLabel
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The size label is what tells a user a widget is a 3x1 strip or a 3x3 block before they place it,
 * so the arithmetic has to match what every other launcher shows for the same provider.
 */
class WidgetCatalogTest {

    @Test
    fun commonSizesReadTheWayTheyDoEverywhereElse() {
        assertEquals("1x1", sizeLabel(40, 40))
        assertEquals("3x1", sizeLabel(180, 40))
        assertEquals("3x3", sizeLabel(180, 180))
        assertEquals("4x2", sizeLabel(250, 110))
        assertEquals("2x2", sizeLabel(110, 110))
    }

    @Test
    fun aProviderThatDeclaresNothingGetsADashNotAnInventedSize() {
        assertEquals("-", sizeLabel(0, 0))
        assertEquals("-", sizeLabel(-1, 100))
    }
}

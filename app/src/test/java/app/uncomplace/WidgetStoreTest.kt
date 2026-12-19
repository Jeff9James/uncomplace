package app.uncomplace

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.PlacedWidget
import app.uncomplace.data.WidgetStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Widgets are ids the system binds plus a place to draw them. If the store forgets an id the
 * widget is orphaned in the system and the user has to add it again; if it invents one, the
 * launcher asks the system to draw something that does not exist. Stacks add a second promise:
 * the order and the widget showing have to survive a restart, and a widget has to be able to
 * leave a stack again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun widgetsSurviveARestartAndKeepTheirSurface() {
        val store = WidgetStore(context)
        store.add(widget(11, "Clock"))
        store.add(widget(12, "Notes"), onDrawer = true)

        val reloaded = WidgetStore(context)
        assertEquals(1, reloaded.onHome().size)
        assertEquals(1, reloaded.onDrawer().size)
        assertEquals("Clock", reloaded.onHome().single().active?.label)
        assertEquals(12, reloaded.onDrawer().single().active?.appWidgetId)
    }

    @Test
    fun aStackKeepsItsOrderAndTheWidgetShowing() {
        val store = WidgetStore(context)
        store.add(widget(21, "Clock"))
        val slotId = store.slots.single().id
        store.addToStack(slotId, widget(22, "Weather"))
        store.addToStack(slotId, widget(23, "Notes"))
        store.setActive(slotId, 2)

        val reloaded = WidgetStore(context).slots.single()
        assertEquals(3, reloaded.widgets.size)
        assertTrue(reloaded.isStack)
        assertEquals(2, reloaded.activeIndex)
        assertEquals("Notes", reloaded.active?.label)
        assertEquals(listOf(21, 22, 23), reloaded.widgets.map { it.appWidgetId })
    }

    @Test
    fun reorderingAndPullingOutArePersisted() {
        val store = WidgetStore(context)
        store.add(widget(31, "Clock"))
        val slotId = store.slots.single().id
        store.addToStack(slotId, widget(32, "Weather"))
        store.reorder(slotId, from = 1, to = 0)

        assertEquals(
            listOf(32, 31),
            WidgetStore(context).slots.single().widgets.map { it.appWidgetId },
        )

        store.pullOut(32)
        val reloaded = WidgetStore(context)
        assertEquals(2, reloaded.slots.size)
        assertEquals(listOf(31), reloaded.onHome().single { it.active?.appWidgetId == 31 }
            .widgets.map { it.appWidgetId })
        assertTrue(reloaded.slots.any { it.widgets.singleOrNull()?.appWidgetId == 32 })
    }

    @Test
    fun removingTheLastWidgetOfASlotRemovesTheSlot() {
        val store = WidgetStore(context)
        store.add(widget(41, "Clock"))
        store.remove(41)
        assertEquals(emptyList<Int>(), WidgetStore(context).slots.map { it.active!!.appWidgetId })
    }

    @Test
    fun addingTheSameIdTwiceDoesNotDuplicateIt() {
        val store = WidgetStore(context)
        store.add(widget(51, "Clock"))
        val slotId = store.slots.single().id
        store.add(widget(51, "Clock"), onDrawer = true)
        store.addToStack(slotId, widget(51, "Clock"))
        assertEquals(1, WidgetStore(context).slots.size)
        assertEquals(1, WidgetStore(context).slots.single().widgets.size)
    }

    @Test
    fun widgetsFromBeforeStacksBecomeSlotsOfOne() {
        val legacy = """
            [{"id":61,"provider":"app.uncomplace.test/Clock","label":"Clock","onDrawer":false},
             {"id":62,"provider":"app.uncomplace.test/Notes","label":"Notes","onDrawer":true}]
        """.trimIndent()
        context.getSharedPreferences("uncomplace.settings", Context.MODE_PRIVATE)
            .edit()
            .putString("placedWidgets", legacy)
            .remove("widgetSlots")
            .commit()

        val reloaded = WidgetStore(context)
        assertEquals(2, reloaded.slots.size)
        assertEquals("Clock", reloaded.onHome().single().active?.label)
        assertEquals("Notes", reloaded.onDrawer().single().active?.label)
    }

    private fun widget(id: Int, label: String) = PlacedWidget(
        appWidgetId = id,
        provider = ComponentName("app.uncomplace.test", label),
        label = label,
    )
}

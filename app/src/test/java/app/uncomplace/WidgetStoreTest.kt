package app.uncomplace

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.PlacedWidget
import app.uncomplace.data.WidgetStore
import app.uncomplace.data.WidgetSurface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Widgets are ids the system binds plus a place to draw them. If the store forgets an id the
 * widget is orphaned in the system and the user has to add it again; if it invents one, the
 * launcher asks the system to draw something that does not exist.
 *
 * A slot also belongs to a surface now: the home screen and the lock screen each hold their own,
 * and a slot written before the lock screen existed has to read back as a home slot rather than
 * appearing on the lock screen or disappearing. Stacks add a further promise: the order and the
 * widget showing have to survive a restart, and a widget has to be able to leave a stack again.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun oneAddPlacesAWidgetOnEverySurfaceAndSurvivesARestart() {
        val store = WidgetStore(context)
        store.add(widget(11, "Clock"))

        val reloaded = WidgetStore(context)
        assertEquals(1, reloaded.slots.size)
        assertEquals("Clock", reloaded.slots.single().active?.label)
        assertEquals(11, reloaded.slots.single().active?.appWidgetId)
    }

    @Test
    fun theOrderOfWidgetsIsWhatIsPersisted() {
        val store = WidgetStore(context)
        store.add(widget(11, "Clock"))
        store.add(widget(12, "Weather"))
        store.add(widget(13, "Notes"))

        store.moveSlot(from = 2, to = 0)

        val reloaded = WidgetStore(context)
        assertEquals(listOf(13, 11, 12), reloaded.slots.map { it.active!!.appWidgetId })
    }

    @Test
    fun aMoveOutOfRangeChangesNothing() {
        val store = WidgetStore(context)
        store.add(widget(11, "Clock"))
        store.add(widget(12, "Weather"))

        store.moveSlot(from = 0, to = 5)
        store.moveSlot(from = -1, to = 1)
        store.moveSlot(from = 1, to = 1)

        assertEquals(listOf(11, 12), WidgetStore(context).slots.map { it.active!!.appWidgetId })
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
    fun reorderingAStackAndPullingAWidgetOutArePersisted() {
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
        assertEquals(
            listOf(31),
            reloaded.slots.single { slot -> slot.widgets.any { it.appWidgetId == 31 } }
                .widgets.map { it.appWidgetId },
        )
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
        store.add(widget(51, "Clock"))
        store.addToStack(slotId, widget(51, "Clock"))
        assertEquals(1, WidgetStore(context).slots.size)
        assertEquals(1, WidgetStore(context).slots.single().widgets.size)
    }

    /**
     * Two formats came before this one: a flat list of widgets, then slots that each remembered
     * which surface they were on. Both are read, and neither is written again, so an update never
     * throws anyone's widgets away.
     */
    @Test
    fun widgetsFromOlderFormatsBecomeSlotsOfOne() {
        val beforeStacks = """
            [{"id":61,"provider":"app.uncomplace.test/Clock","label":"Clock","onDrawer":false},
             {"id":62,"provider":"app.uncomplace.test/Notes","label":"Notes","onDrawer":true}]
        """.trimIndent()
        context.getSharedPreferences("uncomplace.settings", Context.MODE_PRIVATE)
            .edit()
            .putString("placedWidgets", beforeStacks)
            .remove("widgetSlots")
            .commit()

        val reloaded = WidgetStore(context)
        assertEquals(2, reloaded.slots.size)
        assertEquals(listOf(61, 62), reloaded.slots.map { it.active!!.appWidgetId })
    }

    @Test
    fun aSlotThatRememberedItsSurfaceStillLoads() {
        val withSurface = """
            [{"id":"aaaa1111","active":0,"onDrawer":true,"widgets":[
                {"id":71,"provider":"app.uncomplace.test/Clock","label":"Clock","onDrawer":true}]}]
        """.trimIndent()
        context.getSharedPreferences("uncomplace.settings", Context.MODE_PRIVATE)
            .edit()
            .putString("widgetSlots", withSurface)
            .remove("placedWidgets")
            .commit()

        val reloaded = WidgetStore(context)
        assertEquals(1, reloaded.slots.size)
        assertEquals("Clock", reloaded.slots.single().active?.label)
    }

    private fun widget(id: Int, label: String) = PlacedWidget(
        appWidgetId = id,
        provider = ComponentName("app.uncomplace.test", label),
        label = label,
    )

    @Test
    fun aLockSlotAndAHomeSlotAreSeparateSurfaces() {
        val store = WidgetStore(context)
        store.add(widget(21, "Lock clock"), WidgetSurface.LOCK)
        store.add(widget(22, "Home clock"), WidgetSurface.HOME)

        val reloaded = WidgetStore(context)
        assertEquals(
            listOf(21),
            reloaded.slotsOn(WidgetSurface.LOCK).map { it.active!!.appWidgetId },
        )
        assertEquals(
            listOf(22),
            reloaded.slotsOn(WidgetSurface.HOME).map { it.active!!.appWidgetId },
        )
    }

    @Test
    fun aSlotWrittenBeforeTheLockScreenExistedReadsBackAsHome() {
        context.getSharedPreferences("uncomplace.settings", Context.MODE_PRIVATE)
            .edit()
            .putString(
                "widgetSlots",
                """[{"id":"abcd1234","active":0,"widgets":[{"id":31,"provider":"com.example/.Clock","label":"Clock"}]}]""",
            )
            .commit()

        val store = WidgetStore(context)
        assertEquals(1, store.slotsOn(WidgetSurface.HOME).size)
        assertEquals(0, store.slotsOn(WidgetSurface.LOCK).size)
    }

    @Test
    fun aSlotCanMoveToTheOtherSurface() {
        val store = WidgetStore(context)
        store.add(widget(41, "Clock"))
        val slotId = store.slots.single().id

        store.moveToSurface(slotId, WidgetSurface.LOCK)

        val reloaded = WidgetStore(context)
        assertEquals(1, reloaded.slotsOn(WidgetSurface.LOCK).size)
        assertEquals(0, reloaded.slotsOn(WidgetSurface.HOME).size)
    }

    private fun widget(id: Int, label: String) = PlacedWidget(
        appWidgetId = id,
        provider = ComponentName("com.example", "Clock"),
        label = label,
    )
}

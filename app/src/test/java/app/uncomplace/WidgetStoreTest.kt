package app.uncomplace

import android.content.ComponentName
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.uncomplace.data.PlacedWidget
import app.uncomplace.data.WidgetStore
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Widgets are ids the system binds plus a place to draw them. If the store forgets an id the
 * widget is orphaned in the system and the user has to add it again; if it invents one, the
 * launcher asks the system to draw something that does not exist.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetStoreTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Test
    fun widgetsSurviveARestartAndKeepTheirSurface() {
        val store = WidgetStore(context)
        store.add(PlacedWidget(11, provider("Clock"), "Clock", onDrawer = false))
        store.add(PlacedWidget(12, provider("Notes"), "Notes", onDrawer = true))

        val reloaded = WidgetStore(context)
        assertEquals(2, reloaded.widgets.size)
        assertEquals(listOf(11), reloaded.onHome().map { it.appWidgetId })
        assertEquals(listOf(12), reloaded.onDrawer().map { it.appWidgetId })
        assertEquals("Clock", reloaded.onHome().single().label)
    }

    @Test
    fun movingAndRemovingArePersisted() {
        val store = WidgetStore(context)
        store.add(PlacedWidget(21, provider("Weather"), "Weather", onDrawer = false))

        store.setOnDrawer(21, true)
        assertEquals(listOf(21), WidgetStore(context).onDrawer().map { it.appWidgetId })

        store.remove(21)
        assertEquals(emptyList<Int>(), WidgetStore(context).widgets.map { it.appWidgetId })
    }

    @Test
    fun addingTheSameIdTwiceDoesNotDuplicateIt() {
        val store = WidgetStore(context)
        store.add(PlacedWidget(31, provider("Clock"), "Clock", onDrawer = false))
        store.add(PlacedWidget(31, provider("Clock"), "Clock", onDrawer = true))
        assertEquals(1, WidgetStore(context).widgets.size)
        assertEquals(true, WidgetStore(context).widgets.single().onDrawer)
    }

    private fun provider(name: String) = ComponentName("app.uncomplace.test", name)
}

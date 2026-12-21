package app.uncomplace.data

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** One widget the launcher hosts. */
data class PlacedWidget(
    val appWidgetId: Int,
    val provider: ComponentName,
    val label: String,
)

/**
 * Where a widget lives. A launcher has more than one surface that can hold one, and a widget
 * belongs to exactly one of them: the lock screen is not a second copy of the home screen.
 */
enum class WidgetSurface {
    HOME,
    LOCK,
}

/**
 * A place that holds one widget or a stack of them.
 *
 * A stack is several widgets in one slot: one showing, the rest behind it, swiped through. The
 * slot keeps its order and which one is showing, so a stack comes back the way it was left after
 * a reboot, and it is a normal slot of one before anything is added to it.
 *
 * There is no surface on a slot. One add puts a widget on the home screen and on the app drawer
 * together; whether either surface shows widgets at all is a setting, not a property of the
 * widget.
 */
data class WidgetSlot(
    val id: String,
    val widgets: List<PlacedWidget>,
    val activeIndex: Int,
    val surface: WidgetSurface = WidgetSurface.HOME,
) {
    val isStack: Boolean get() = widgets.size > 1
    val active: PlacedWidget? get() = widgets.getOrNull(activeIndex.coerceIn(0, widgets.lastIndex))
}

/**
 * The widgets this launcher hosts, where each one lives, and which of a stack is showing.
 *
 * The app widget id is what the system binds; it is the only thing that must never be invented or
 * lost, because a lost id leaves the widget orphaned in the system and an invented one asks the
 * system to draw something that does not exist.
 */
class WidgetStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var slots by mutableStateOf(read())
        private set

    /** The slots of one surface, in the order they are shown on it. */
    fun slotsOn(surface: WidgetSurface): List<WidgetSlot> =
        slots.filter { slot -> slot.surface == surface }

    /** A new slot holding one widget, on the surface it was added to. */
    fun add(widget: PlacedWidget, surface: WidgetSurface = WidgetSurface.HOME) {
        if (slots.any { slot -> slot.widgets.any { it.appWidgetId == widget.appWidgetId } }) return
        slots = slots + WidgetSlot(
            id = newId(),
            widgets = listOf(widget),
            activeIndex = 0,
            surface = surface,
        )
        write()
    }

    /** Add a widget to an existing slot, which turns a single widget into a stack. */
    fun addToStack(slotId: String, widget: PlacedWidget) {
        if (slots.any { slot -> slot.widgets.any { it.appWidgetId == widget.appWidgetId } }) return
        slots = slots.map { slot ->
            if (slot.id == slotId) slot.copy(widgets = slot.widgets + widget) else slot
        }
        write()
    }

    fun remove(appWidgetId: Int) {
        slots = slots.mapNotNull { slot ->
            val remaining = slot.widgets.filterNot { it.appWidgetId == appWidgetId }
            when {
                remaining.isEmpty() -> null
                else -> slot.copy(
                    widgets = remaining,
                    activeIndex = slot.activeIndex.coerceIn(0, remaining.lastIndex),
                )
            }
        }
        write()
    }

    /** Drag to reorder: the slot at [from] takes the place of the slot at [to]. */
    fun moveSlot(from: Int, to: Int) {
        if (from == to || from !in slots.indices || to !in slots.indices) return
        val reordered = slots.toMutableList()
        val moved = reordered.removeAt(from)
        reordered.add(to, moved)
        slots = reordered
        write()
    }

    /** Which of a stack is showing, after a swipe. */
    fun setActive(slotId: String, index: Int) {
        slots = slots.map { slot ->
            if (slot.id == slotId) {
                slot.copy(activeIndex = index.coerceIn(0, slot.widgets.lastIndex))
            } else {
                slot
            }
        }
        write()
    }

    fun reorder(slotId: String, from: Int, to: Int) {
        slots = slots.map { slot ->
            if (slot.id != slotId) return@map slot
            val widgets = slot.widgets.toMutableList()
            if (from !in widgets.indices || to !in widgets.indices) return@map slot
            val moved = widgets.removeAt(from)
            widgets.add(to, moved)
            slot.copy(widgets = widgets, activeIndex = to)
        }
        write()
    }

    /** Move a slot to the other surface, keeping its widgets and its order among them. */
    fun moveToSurface(slotId: String, surface: WidgetSurface) {
        slots = slots.map { slot -> if (slot.id == slotId) slot.copy(surface = surface) else slot }
        write()
    }

    /** Take a widget out of its stack and give it a slot of its own, on the same surface. */
    fun pullOut(appWidgetId: Int) {
        val source = slots.firstOrNull { slot -> slot.widgets.any { it.appWidgetId == appWidgetId } }
            ?: return
        if (source.widgets.size < 2) return
        val widget = source.widgets.first { it.appWidgetId == appWidgetId }
        val trimmed = source.copy(
            widgets = source.widgets.filterNot { it.appWidgetId == appWidgetId },
            activeIndex = 0,
        )
        slots = slots.map { if (it.id == source.id) trimmed else it } +
            WidgetSlot(newId(), listOf(widget), 0, source.surface)
        write()
    }

    private fun newId(): String = UUID.randomUUID().toString().take(8)

    private fun read(): List<WidgetSlot> {
        prefs.getString(KEY_SLOTS, null)?.let { raw ->
            return runCatching { parseSlots(JSONArray(raw)) }.getOrDefault(emptyList())
        }
        // The format before stacks: a flat list of widgets, each of which becomes a slot of one.
        val legacy = prefs.getString(KEY_LEGACY_WIDGETS, null) ?: return emptyList()
        return runCatching { parseSlots(JSONArray(legacy)) }.getOrDefault(emptyList())
    }

    /**
     * Reads the current format, and the older flat list of widgets from before stacks existed,
     * which becomes one slot per widget so an update does not throw anyone's widgets away.
     */
    private fun parseSlots(array: JSONArray): List<WidgetSlot> {
        val slots = ArrayList<WidgetSlot>(array.length())
        for (index in 0 until array.length()) {
            val entry = array.optJSONObject(index) ?: continue
            val widgetsArray = entry.optJSONArray("widgets")
            if (widgetsArray == null) {
                val widget = parseWidget(entry) ?: continue
                slots += WidgetSlot(newId(), listOf(widget), 0, surfaceOf(entry.optString("surface")))
                continue
            }
            val widgets = (0 until widgetsArray.length()).mapNotNull { position ->
                widgetsArray.optJSONObject(position)?.let { parseWidget(it) }
            }
            if (widgets.isEmpty()) continue
            slots += WidgetSlot(
                id = entry.optString("id").ifBlank { newId() },
                widgets = widgets,
                activeIndex = entry.optInt("active").coerceIn(0, widgets.lastIndex),
                // Every slot written before the lock screen existed is a home-screen slot.
                surface = surfaceOf(entry.optString("surface")),
            )
        }
        return slots
    }

    private fun parseWidget(entry: JSONObject): PlacedWidget? {
        val component = ComponentName.unflattenFromString(entry.optString("provider"))
            ?: return null
        return PlacedWidget(
            appWidgetId = entry.optInt("id"),
            provider = component,
            label = entry.optString("label"),
        )
    }

    private fun write() {
        val array = JSONArray()
        slots.forEach { slot ->
            val widgets = JSONArray()
            slot.widgets.forEach { widget ->
                widgets.put(
                    JSONObject()
                        .put("id", widget.appWidgetId)
                        .put("provider", widget.provider.flattenToString())
                        .put("label", widget.label),
                )
            }
            array.put(
                JSONObject()
                    .put("id", slot.id)
                    .put("active", slot.activeIndex)
                    .put("surface", slot.surface.name.lowercase())
                    .put("widgets", widgets),
            )
        }
        prefs.edit().putString(KEY_SLOTS, array.toString()).apply()
    }

    private fun surfaceOf(raw: String): WidgetSurface =
        WidgetSurface.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) }
            ?: WidgetSurface.HOME

    private companion object {
        const val PREFS = "uncomplace.settings"
        const val KEY_SLOTS = "widgetSlots"

        /** The format before stacks; read once, then never written again. */
        const val KEY_LEGACY_WIDGETS = "placedWidgets"
    }
}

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
 * A place on a surface that holds one widget or a stack of them.
 *
 * A stack is several widgets in one slot: one showing, the rest behind it, swiped through. The
 * slot keeps its order and which one is showing, so a stack comes back the way it was left after
 * a reboot, and it is a normal slot of one before anything is added to it.
 */
data class WidgetSlot(
    val id: String,
    val widgets: List<PlacedWidget>,
    val activeIndex: Int,
    val onDrawer: Boolean,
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

    fun onHome(): List<WidgetSlot> = slots.filterNot { it.onDrawer }

    fun onDrawer(): List<WidgetSlot> = slots.filter { it.onDrawer }

    /** A new slot holding one widget. */
    fun add(widget: PlacedWidget, onDrawer: Boolean = false) {
        if (slots.any { slot -> slot.widgets.any { it.appWidgetId == widget.appWidgetId } }) return
        slots = slots + WidgetSlot(
            id = newId(),
            widgets = listOf(widget),
            activeIndex = 0,
            onDrawer = onDrawer,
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

    fun moveToSurface(slotId: String, onDrawer: Boolean) {
        slots = slots.map { slot ->
            if (slot.id == slotId) slot.copy(onDrawer = onDrawer) else slot
        }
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
            WidgetSlot(newId(), listOf(widget), 0, source.onDrawer)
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
                slots += WidgetSlot(newId(), listOf(widget), 0, entry.optBoolean("onDrawer"))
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
                onDrawer = entry.optBoolean("onDrawer"),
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
                    .put("onDrawer", slot.onDrawer)
                    .put("widgets", widgets),
            )
        }
        prefs.edit().putString(KEY_SLOTS, array.toString()).apply()
    }

    private companion object {
        const val PREFS = "uncomplace.settings"
        const val KEY_SLOTS = "widgetSlots"

        /** The format before stacks; read once, then never written again. */
        const val KEY_LEGACY_WIDGETS = "placedWidgets"
    }
}

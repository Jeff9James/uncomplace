package app.uncomplace.data

import android.content.ComponentName
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import org.json.JSONArray
import org.json.JSONObject

/** One widget the user has put on a surface. */
data class PlacedWidget(
    val appWidgetId: Int,
    val provider: ComponentName,
    val label: String,
    val onDrawer: Boolean,
)

/**
 * The widgets this launcher hosts, and where each one lives.
 *
 * A widget is an app widget id plus the provider it came from. The id is what the system binds;
 * the provider is only there so a list can be drawn without asking the system again, and so a
 * widget whose app has been uninstalled can be recognised and dropped.
 */
class WidgetStore(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    var widgets by mutableStateOf(read())
        private set

    fun add(widget: PlacedWidget) {
        widgets = widgets.filterNot { it.appWidgetId == widget.appWidgetId } + widget
        write()
    }

    fun remove(appWidgetId: Int) {
        widgets = widgets.filterNot { it.appWidgetId == appWidgetId }
        write()
    }

    fun setOnDrawer(appWidgetId: Int, onDrawer: Boolean) {
        widgets = widgets.map {
            if (it.appWidgetId == appWidgetId) it.copy(onDrawer = onDrawer) else it
        }
        write()
    }

    fun onHome(): List<PlacedWidget> = widgets.filterNot { it.onDrawer }

    fun onDrawer(): List<PlacedWidget> = widgets.filter { it.onDrawer }

    private fun read(): List<PlacedWidget> {
        val raw = prefs.getString(KEY_WIDGETS, null) ?: return emptyList()
        return runCatching {
            val array = JSONArray(raw)
            (0 until array.length()).mapNotNull { index ->
                val entry = array.optJSONObject(index) ?: return@mapNotNull null
                val flat = entry.optString("provider")
                val component = ComponentName.unflattenFromString(flat) ?: return@mapNotNull null
                PlacedWidget(
                    appWidgetId = entry.optInt("id"),
                    provider = component,
                    label = entry.optString("label"),
                    onDrawer = entry.optBoolean("onDrawer"),
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun write() {
        val array = JSONArray()
        widgets.forEach { widget ->
            array.put(
                JSONObject()
                    .put("id", widget.appWidgetId)
                    .put("provider", widget.provider.flattenToString())
                    .put("label", widget.label)
                    .put("onDrawer", widget.onDrawer),
            )
        }
        prefs.edit().putString(KEY_WIDGETS, array.toString()).apply()
    }

    private companion object {
        const val PREFS = "uncomplace.settings"
        const val KEY_WIDGETS = "placedWidgets"
    }
}

package app.uncomplace.ui.theme

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import org.json.JSONObject

/**
 * A themeset, as far as the type system needs it: the icon tile corner radius and the Allo
 * ROND value that follows it. Both numbers live in the themeset JSON, so a new theme changes
 * the geometry and the type's roundness together without touching type code.
 */
data class ThemeDefinition(
    val id: String,
    val name: String,
    val tileCornerRadiusDp: Float,
    val roundness: Int,
) {
    companion object {
        /** Used when no themeset is readable, so the launcher always has a sane geometry. */
        val Default = ThemeDefinition(
            id = "default",
            name = "Default",
            tileCornerRadiusDp = 24f,
            roundness = 50,
        )
    }
}

val LocalThemeDefinition = staticCompositionLocalOf { ThemeDefinition.Default }

/**
 * Reads every themeset JSON under `assets/themes`. Each file is one theme: `id`, `name`,
 * `tileCornerRadiusDp` and `roundness` (the ROND axis, 0 sharp to 100 round).
 */
class ThemeRepository(private val context: Context) {

    fun loadAll(): List<ThemeDefinition> = runCatching {
        context.assets.list(THEMES_DIR)
            .orEmpty()
            .filter { it.endsWith(".json") }
            .mapNotNull { fileName -> read(fileName) }
            .sortedBy { it.id }
    }.getOrDefault(emptyList())

    fun loadDefault(): ThemeDefinition =
        loadAll().firstOrNull { it.id == "default" } ?: ThemeDefinition.Default

    private fun read(fileName: String): ThemeDefinition? = runCatching {
        val text = context.assets.open("$THEMES_DIR/$fileName")
            .use { stream -> stream.readBytes().toString(Charsets.UTF_8) }
        val json = JSONObject(text)
        ThemeDefinition(
            id = json.getString("id"),
            name = json.getString("name"),
            tileCornerRadiusDp = json.getDouble("tileCornerRadiusDp").toFloat(),
            roundness = json.getInt("roundness").coerceIn(0, 100),
        )
    }.getOrNull()

    private companion object {
        const val THEMES_DIR = "themes"
    }
}

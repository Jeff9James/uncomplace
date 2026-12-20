package app.uncomplace.data

import android.content.Context
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONArray
import org.json.JSONObject

/**
 * A themeset: the launcher's whole look as data.
 *
 * Everything here is a field with a default, so a themeset that only says `{"id":"mine"}` still
 * applies and still works: every missing value falls back, every unknown value is ignored rather
 * than rejected, and a value out of range is clamped. That is what makes it safe for a model to
 * write one from a paragraph of prose with nothing but the schema in front of it.
 */
data class Themeset(
    val id: String,
    val name: String,
    val icon: IconStyle,
    val palette: Palette,
    val type: TypeStyle,
    val grid: GridStyle,
    val clock: ClockStyle,
    val widgets: WidgetStyle,
    val wallpaper: WallpaperStyle,
    /** Fields present in the JSON that this build does not know about. Reported, never fatal. */
    val ignoredFields: List<String> = emptyList(),
) {
    /** The same themeset back out as JSON, so what he exports is what a model can read again. */
    fun toJson(): JSONObject = JSONObject()
        .put("schemaVersion", SCHEMA_VERSION)
        .put("id", id)
        .put("name", name)
        .put("icon", JSONObject()
            .put("shape", icon.shape)
            .put("roundness", icon.roundness.toDouble())
            .put("cornerRadiusDp", icon.cornerRadiusDp.toDouble())
            .put("legacyInsetDp", icon.legacyInsetDp.toDouble())
            .put("tint", icon.tint))
        .put("palette", JSONObject()
            .put("mode", palette.mode)
            .put("background", palette.background.toHex())
            .put("surface", palette.surface.toHex())
            .put("onSurface", palette.onSurface.toHex())
            .put("primary", palette.primary.toHex())
            .put("onPrimary", palette.onPrimary.toHex()))
        .put("type", JSONObject()
            .put("roundness", type.roundness)
            .put("labelStyle", type.labelStyle))
        .put("grid", JSONObject()
            .put("columns", grid.columns)
            .put("iconSizeDp", grid.iconSizeDp)
            .put("labelLines", grid.labelLines)
            .put("tileCornerRadiusDp", grid.tileCornerRadiusDp.toDouble())
            .put("spacingDp", grid.spacingDp.toDouble())
            .put("rowSpacingDp", grid.rowSpacingDp.toDouble()))
        .put("clock", JSONObject()
            .put("style", clock.style)
            .put("showDate", clock.showDate))
        .put("widgets", JSONObject()
            .put("cornerRadiusDp", widgets.cornerRadiusDp.toDouble())
            .put("showStackDots", widgets.showStackDots))
        .put("wallpaper", JSONObject()
            .put("blur", wallpaper.blur)
            .put("scrim", wallpaper.scrim.toDouble()))

    companion object {
        const val SCHEMA_VERSION = 1

        /** The schema itself, in words a model can be handed. Shipped in the app and the repo. */
        val SCHEMA_DOC = """
            {
              "schemaVersion": 1,
              "id": "string, required, unique",
              "name": "string, shown in the picker",
              "icon": {
                "shape": "squircle | rounded | circle | square",
                "roundness": "1-12, squircle only, 4 is the default squircle",
                "cornerRadiusDp": "0-48, rounded only",
                "legacyInsetDp": "0-16, margin for artwork that has its own padding",
                "tint": "true draws icons in the theme's primary colour"
              },
              "palette": {
                "mode": "static | dynamic (dynamic follows the wallpaper, Android 12+)",
                "background": "#RRGGBB", "surface": "#RRGGBB", "onSurface": "#RRGGBB",
                "primary": "#RRGGBB", "onPrimary": "#RRGGBB"
              },
              "type": { "roundness": "0-100, the Allo ROND axis",
                        "labelStyle": "normal | mono | upper | wide" },
              "grid": {
                "columns": "0 = automatic, else 3-6",
                "iconSizeDp": "40-72", "labelLines": "1-2",
                "tileCornerRadiusDp": "0-48", "spacingDp": "0-16",
                "rowSpacingDp": "0-24"
              },
              "clock": { "style": "large | compact | mono", "showDate": true },
              "widgets": { "cornerRadiusDp": "0-32", "showStackDots": true },
              "wallpaper": { "blur": true, "scrim": "0.0-0.9" }
            }
        """.trimIndent()

        /**
         * Reads a themeset, filling every gap with a default and collecting what it could not use.
         * A themeset that fails to parse entirely comes back as [Default] with the reason in
         * [ignoredFields], so a bad paste can never leave the launcher without a look.
         */
        fun fromJson(text: String, fallback: Themeset = Default): Themeset = runCatching {
            fromJson(JSONObject(text), fallback)
        }.getOrElse { fallback.copy(ignoredFields = listOf("unreadable json")) }

        fun fromJson(json: JSONObject, fallback: Themeset = Default): Themeset {
            val ignored = ArrayList<String>()
            val known = setOf(
                "schemaVersion", "id", "name", "icon", "palette", "type",
                "grid", "clock", "widgets", "wallpaper",
            )
            json.keys().forEach { key -> if (key !in known) ignored += key }

            val icon = json.optJSONObject("icon")
            val palette = json.optJSONObject("palette")
            val type = json.optJSONObject("type")
            val grid = json.optJSONObject("grid")
            val clock = json.optJSONObject("clock")
            val widgets = json.optJSONObject("widgets")
            val wallpaper = json.optJSONObject("wallpaper")

            return Themeset(
                id = json.optString("id").ifBlank { fallback.id },
                name = json.optString("name").ifBlank { json.optString("id").ifBlank { fallback.name } },
                icon = IconStyle(
                    shape = icon?.optString("shape")?.takeIf { it in IconStyle.SHAPES }
                        ?: fallback.icon.shape,
                    roundness = icon.optDoubleOr("roundness", fallback.icon.roundness.toDouble())
                        .toFloat().coerceIn(1f, 12f),
                    cornerRadiusDp = icon.optDoubleOr(
                        "cornerRadiusDp",
                        fallback.icon.cornerRadiusDp.toDouble(),
                    ).toFloat().coerceIn(0f, 48f),
                    legacyInsetDp = icon.optDoubleOr(
                        "legacyInsetDp",
                        fallback.icon.legacyInsetDp.toDouble(),
                    ).toFloat().coerceIn(0f, 16f),
                    tint = icon?.optBoolean("tint") ?: fallback.icon.tint,
                ),
                palette = Palette(
                    mode = palette?.optString("mode")?.takeIf { it == "dynamic" || it == "static" }
                        ?: fallback.palette.mode,
                    background = palette.optColor("background", fallback.palette.background),
                    surface = palette.optColor("surface", fallback.palette.surface),
                    onSurface = palette.optColor("onSurface", fallback.palette.onSurface),
                    primary = palette.optColor("primary", fallback.palette.primary),
                    onPrimary = palette.optColor("onPrimary", fallback.palette.onPrimary),
                ),
                type = TypeStyle(
                    roundness = (type?.optInt("roundness") ?: fallback.type.roundness)
                        .coerceIn(0, 100),
                    labelStyle = type?.optString("labelStyle")
                        ?.takeIf { it in TypeStyle.LABEL_STYLES } ?: fallback.type.labelStyle,
                ),
                grid = GridStyle(
                    columns = (grid?.optInt("columns") ?: fallback.grid.columns)
                        .let { if (it == 0) 0 else it.coerceIn(3, 6) },
                    iconSizeDp = (grid?.optInt("iconSizeDp") ?: fallback.grid.iconSizeDp)
                        .coerceIn(40, 72),
                    labelLines = (grid?.optInt("labelLines") ?: fallback.grid.labelLines)
                        .coerceIn(1, 2),
                    tileCornerRadiusDp = grid.optDoubleOr(
                        "tileCornerRadiusDp",
                        fallback.grid.tileCornerRadiusDp.toDouble(),
                    ).toFloat().coerceIn(0f, 48f),
                    spacingDp = grid.optDoubleOr("spacingDp", fallback.grid.spacingDp.toDouble())
                        .toFloat().coerceIn(0f, 16f),
                    rowSpacingDp = grid.optDoubleOr(
                        "rowSpacingDp",
                        fallback.grid.rowSpacingDp.toDouble(),
                    ).toFloat().coerceIn(0f, 24f),
                ),
                clock = ClockStyle(
                    style = clock?.optString("style")
                        ?.takeIf { it in ClockStyle.STYLES } ?: fallback.clock.style,
                    showDate = clock?.optBoolean("showDate") ?: fallback.clock.showDate,
                ),
                widgets = WidgetStyle(
                    cornerRadiusDp = widgets.optDoubleOr(
                        "cornerRadiusDp",
                        fallback.widgets.cornerRadiusDp.toDouble(),
                    ).toFloat().coerceIn(0f, 32f),
                    showStackDots = widgets?.optBoolean("showStackDots")
                        ?: fallback.widgets.showStackDots,
                ),
                wallpaper = WallpaperStyle(
                    blur = wallpaper?.optBoolean("blur") ?: fallback.wallpaper.blur,
                    scrim = wallpaper.optDoubleOr("scrim", fallback.wallpaper.scrim.toDouble())
                        .toFloat().coerceIn(0f, 0.9f),
                ),
                ignoredFields = ignored,
            )
        }

        val Default = Themeset(
            id = "default",
            name = "Default",
            icon = IconStyle(),
            palette = Palette(),
            type = TypeStyle(),
            grid = GridStyle(),
            clock = ClockStyle(),
            widgets = WidgetStyle(),
            wallpaper = WallpaperStyle(),
        )
    }
}

data class IconStyle(
    val shape: String = "squircle",
    val roundness: Float = 4f,
    val cornerRadiusDp: Float = 16f,
    val legacyInsetDp: Float = 4f,
    val tint: Boolean = false,
) {
    companion object {
        val SHAPES = setOf("squircle", "rounded", "circle", "square")
    }
}

data class Palette(
    val mode: String = "static",
    val background: Color = Color(0xFF101014),
    val surface: Color = Color(0xFF1B1A20),
    val onSurface: Color = Color(0xFFEDEBF1),
    val primary: Color = Color(0xFFFF9E64),
    val onPrimary: Color = Color(0xFF3A1A05),
)

data class TypeStyle(
    val roundness: Int = 50,
    /** How app names are set: normal, mono, upper, or wide (letter-spaced). */
    val labelStyle: String = "normal",
) {
    companion object {
        val LABEL_STYLES = setOf("normal", "mono", "upper", "wide")
    }
}

data class GridStyle(
    val columns: Int = 0,
    val iconSizeDp: Int = 52,
    val labelLines: Int = 2,
    val tileCornerRadiusDp: Float = 24f,
    val spacingDp: Float = 2f,
    /** Space between rows of the grid: the theme's rhythm. */
    val rowSpacingDp: Float = 2f,
)

data class ClockStyle(val style: String = "large", val showDate: Boolean = true) {
    companion object {
        val STYLES = setOf("large", "compact", "mono")
    }
}

data class WidgetStyle(val cornerRadiusDp: Float = 0f, val showStackDots: Boolean = true)

data class WallpaperStyle(val blur: Boolean = true, val scrim: Float = 0.35f)

/**
 * A double that falls back when the key is missing or not a number.
 *
 * `JSONObject.optDouble(key)` returns NaN for a missing key, not null, so a themeset that leaves
 * a number out would otherwise carry NaN into the model and fail to be written back out.
 */
private fun JSONObject?.optDoubleOr(key: String, fallback: Double): Double {
    if (this == null || !has(key)) return fallback
    val value = optDouble(key)
    return if (value.isNaN() || value.isInfinite()) fallback else value
}

/** Parses "#RRGGBB" or "#AARRGGBB"; anything else falls back rather than throwing. */
private fun JSONObject?.optColor(key: String, fallback: Color): Color {
    if (this == null) return fallback
    val raw = optString(key)
    if (raw.isBlank()) return fallback
    val hex = raw.removePrefix("#")
    val value = hex.toLongOrNull(16) ?: return fallback
    return when (hex.length) {
        6 -> Color(value or 0xFF000000)
        8 -> Color(value)
        else -> fallback
    }
}

private fun Color.toHex(): String = "#%08X".format(toArgb())

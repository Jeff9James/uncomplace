package app.uncomplace.data

import app.uncomplace.patterns.Patterns

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener

/**
 * What a pasted block asked the launcher to do.
 *
 * A block is one JSON object, and there are exactly two of them: a themeset, which creates or
 * updates a theme by its id, and a delete, which removes one. That is the whole API: no MCP, no
 * CLI, no key, nothing to install. A model writes the object from the schema, it is pasted into
 * the theme screen, and it is read here.
 */
sealed interface ThemeBlock {
    /** Create or update: the id decides which. */
    data class Upsert(val themeset: Themeset) : ThemeBlock

    /** Remove a theme that was pasted in earlier. A built-in cannot be deleted. */
    data class Delete(val id: String) : ThemeBlock
}

/** One thing that is wrong with a block, or one thing the reader had to decide. */
data class ThemeFinding(val where: String, val detail: String) {
    /** "grid.iconSizeDp: 400 is outside 40 to 72; used 72", or just the detail when it is the whole block. */
    fun text(): String = if (where.isBlank()) detail else "$where: $detail"
}

/**
 * What reading a block found.
 *
 * [errors] are fatal: the block is not applied, and each one says exactly why. [notes] are not:
 * they say what the app did instead of what was asked, so a model can be told what to change and
 * the user is never surprised by a theme that quietly became something else.
 */
data class ThemeReport(
    val errors: List<ThemeFinding> = emptyList(),
    val notes: List<ThemeFinding> = emptyList(),
) {
    val ok: Boolean get() = errors.isEmpty()

    fun errorLines(): List<String> = errors.map { it.text() }

    fun noteLines(): List<String> = notes.map { it.text() }
}

/** A read block and what reading it found. [block] is null when the block was refused. */
data class ThemePaste(val block: ThemeBlock?, val report: ThemeReport) {
    val ok: Boolean get() = block != null && report.ok
}

/**
 * Reads a pasted block, and says exactly why when it cannot.
 *
 * Nothing here throws: a paste that is not JSON, is the wrong kind of JSON, or asks for something
 * this build does not do comes back as a [ThemePaste] with no block and one error naming the
 * problem and where it is.
 */
object ThemeBlocks {

    /** The id rule, so a model can write one that will be accepted the first time. */
    val ID_PATTERN = Patterns.THEME_BLOCK_ID

    /** The action a block can carry instead of being a themeset. */
    const val ACTION_DELETE = "delete"

    /**
     * Reads [text]. [builtIns] are the ids that ship with the app: they can be updated by a paste
     * but not created and not deleted, because a built-in is how the launcher gets back to a look
     * it knows.
     */
    fun read(text: String, builtIns: Set<String> = emptySet()): ThemePaste {
        if (text.isBlank()) return refuse("", "nothing was pasted")
        val value = try {
            valueOf(text)
        } catch (e: JSONException) {
            return refuse("", "the JSON could not be read: ${e.message ?: "it is not valid JSON"}")
        }
        if (value is JSONArray) {
            return refuse("", "a block is one JSON object, and a JSON array was pasted")
        }
        if (value !is JSONObject) {
            return refuse("", "a block is one JSON object, and ${describe(value)} was pasted")
        }
        return if (value.has("action")) readAction(value, builtIns) else readThemeset(value, builtIns)
    }

    /**
     * The schema to hand a model: the themeset itself, then the two blocks that are not themesets.
     * The app shows this and copies it, so the words a model needs are never more than one tap
     * away from the screen the JSON goes into.
     */
    fun schema(): String = """
        A theme is one JSON object. Paste it: it is validated, previewed as a home screen, and
        applied, and Undo puts the last one back.

        Create a theme: paste a themeset with an "id" nothing else uses.
        Update a theme: paste a themeset with the id of a theme that already exists; it replaces it.
        Read a theme: copy any row on the theme screen, or "Copy this themeset" for the one in force.
        Delete a theme: {"action":"delete","id":"the-id"} - a theme that ships with the app stays.

        ${Themeset.SCHEMA_DOC}
    """.trimIndent()

    private fun readAction(json: JSONObject, builtIns: Set<String>): ThemePaste {
        val raw = json.opt("action")
        if (raw !is String) {
            return refuse("action", "action must be a word, and ${describe(raw)} was pasted")
        }
        if (raw.trim().lowercase() != ACTION_DELETE) {
            return refuse("action", "\"$raw\" is not an action this build knows; the only one is \"$ACTION_DELETE\"")
        }
        val id = json.opt("id")
        if (id !is String || id.isBlank()) {
            return refuse("id", "deleting a theme needs its \"id\"")
        }
        if (id.trim().lowercase() in builtIns) {
            return refuse("id", "\"${id.trim()}\" ships with the app and cannot be deleted")
        }
        return ThemePaste(ThemeBlock.Delete(id.trim()), ThemeReport())
    }

    private fun readThemeset(json: JSONObject, builtIns: Set<String>): ThemePaste {
        val rawId = json.opt("id")
        if (rawId == null) {
            return refuse("id", "a theme needs an \"id\"; it is what the app stores it under")
        }
        if (rawId !is String) {
            return refuse("id", "id must be text, and ${describe(rawId)} was pasted")
        }
        val id = rawId.trim().lowercase()
        if (id.isEmpty()) return refuse("id", "\"id\" is empty")
        if (!ID_PATTERN.matches(id)) {
            return refuse(
                "id",
                "\"$id\" is not an id this app can store; use up to 64 lowercase letters, digits, " +
                    "dots, dashes and underscores, starting with a letter or a digit",
            )
        }
        if (id in builtIns) {
            return refuse(
                "id",
                "\"$id\" is a theme that ships with the app; give yours another id, such as \"$id-mine\"",
            )
        }
        val errors = ArrayList<ThemeFinding>()
        val notes = ArrayList<ThemeFinding>()
        json.keys().forEach { key ->
            if (key !in TOP_FIELDS) note(notes, "", "unknown field \"$key\" is ignored")
        }
        schemaVersion(json, notes)
        nameField(json, notes)

        val icon = section(json, "icon", errors)
        val palette = section(json, "palette", errors)
        val type = section(json, "type", errors)
        val grid = section(json, "grid", errors)
        val clock = section(json, "clock", errors)
        val widgets = section(json, "widgets", errors)
        val wallpaper = section(json, "wallpaper", errors)
        val label = section(json, "label", errors)
        val footer = section(json, "footer", errors)
        val texture = section(json, "texture", errors)
        val surfaces = section(json, "surfaces", errors)
        val motion = section(json, "motion", errors)
        val home = section(json, "home", errors)
        val glass = section(json, "glass", errors)
        if (!errors.isEmpty()) {
            return ThemePaste(null, ThemeReport(errors, notes))
        }

        val theme = Themeset.fromJson(json)
        val parsed = theme.copy(id = id)

        unknownFields(icon, "icon", ICON_FIELDS, notes)
        enumField(icon, "icon", "shape", IconStyle.SHAPES, parsed.icon.shape, notes)
        numberField(icon, "icon", "roundness", 1.0, 12.0, parsed.icon.roundness, notes)
        numberField(icon, "icon", "cornerRadiusDp", 0.0, 48.0, parsed.icon.cornerRadiusDp, notes)
        numberField(icon, "icon", "insetDp", 0.0, 16.0, parsed.icon.insetDp, notes)
        numberField(icon, "icon", "legacyInsetDp", 0.0, 16.0, parsed.icon.insetDp, notes)
        enumField(icon, "icon", "style", IconStyle.STYLES, parsed.icon.style, notes)
        numberField(icon, "icon", "pixelCells", 6.0, 24.0, parsed.icon.pixelCells.toDouble(), notes)
        boolField(icon, "icon", "tint", parsed.icon.tint, notes)
        enumField(icon, "icon", "plate", IconStyle.PLATES, parsed.icon.plate, notes)
        numberField(icon, "icon", "plateCornerRadiusDp", 0.0, 48.0, parsed.icon.plateCornerRadiusDp, notes)
        boolField(icon, "icon", "shadow", parsed.icon.shadow, notes)

        unknownFields(palette, "palette", PALETTE_FIELDS, notes)
        enumField(palette, "palette", "mode", setOf("static", "dynamic"), parsed.palette.mode, notes)
        COLOURS.forEach { key -> colourField(palette, "palette", key, notes) }
        if (palette != null && palette.has("light")) {
            val light = palette.optJSONObject("light")
            if (light == null) {
                note(notes, "palette.light", "must be an object with the five colours; it was ignored")
            } else {
                unknownFields(light, "palette.light", PALETTE_FIELDS, notes)
                enumField(light, "palette.light", "mode", setOf("static", "dynamic"), parsed.paletteLight?.mode ?: parsed.palette.mode, notes)
                COLOURS.forEach { key -> colourField(light, "palette.light", key, notes) }
            }
        }

        unknownFields(type, "type", TYPE_FIELDS, notes)
        numberField(type, "type", "roundness", 0.0, 100.0, parsed.type.roundness, notes)
        enumField(type, "type", "labelStyle", TypeStyle.LABEL_STYLES, parsed.type.labelStyle, notes)
        enumField(type, "type", "family", TypeStyle.FAMILIES, parsed.type.family, notes)
        numberField(type, "type", "weightShift", -200.0, 200.0, parsed.type.weightShift.toDouble(), notes)
        numberField(type, "type", "trackingEm", -0.02, 0.12, parsed.type.trackingEm.toDouble(), notes)
        numberField(type, "type", "scale", 0.85, 1.15, parsed.type.scale.toDouble(), notes)

        unknownFields(grid, "grid", GRID_FIELDS, notes)
        enumField(grid, "grid", "flow", GridStyle.FLOWS, parsed.grid.flow, notes)
        columnsField(grid, parsed.grid.columns, notes)
        numberField(grid, "grid", "iconSizeDp", 40.0, 72.0, parsed.grid.iconSizeDp, notes)
        numberField(grid, "grid", "labelLines", 1.0, 2.0, parsed.grid.labelLines, notes)
        numberField(grid, "grid", "tileCornerRadiusDp", 0.0, 48.0, parsed.grid.tileCornerRadiusDp, notes)
        numberField(grid, "grid", "columnSpacingDp", 0.0, 24.0, parsed.grid.columnSpacingDp, notes)
        numberField(grid, "grid", "spacingDp", 0.0, 16.0, parsed.grid.columnSpacingDp, notes)
        numberField(grid, "grid", "rowSpacingDp", 0.0, 28.0, parsed.grid.rowSpacingDp, notes)
        numberField(grid, "grid", "edgePaddingDp", 0.0, 28.0, parsed.grid.edgePaddingDp, notes)
        numberField(grid, "grid", "edgeStartDp", 0.0, 28.0, parsed.grid.startInsetDp(), notes)
        numberField(grid, "grid", "edgeEndDp", 0.0, 28.0, parsed.grid.endInsetDp(), notes)
        numberField(grid, "grid", "labelGapDp", 0.0, 20.0, parsed.grid.labelGapDp, notes)
        boolField(grid, "grid", "listIndex", parsed.grid.listIndex, notes)
        boolField(grid, "grid", "dots", parsed.texture.style == TextureStyle.STYLE_DOTS, notes)

        unknownFields(clock, "clock", CLOCK_FIELDS, notes)
        enumField(clock, "clock", "style", ClockStyle.STYLES, parsed.clock.style, notes)
        enumField(clock, "clock", "placement", ClockStyle.PLACEMENTS, parsed.clock.placement, notes)
        numberField(clock, "clock", "scale", 0.6, 1.6, parsed.clock.scale.toDouble(), notes)
        enumField(clock, "clock", "plate", ClockStyle.PLATES, parsed.clock.plate, notes)
        boolField(clock, "clock", "showDate", parsed.clock.showDate, notes)
        enumField(clock, "clock", "align", ClockStyle.ALIGNS, parsed.clock.align, notes)
        boolField(clock, "clock", "rule", parsed.clock.rule, notes)

        unknownFields(widgets, "widgets", WIDGET_FIELDS, notes)
        numberField(widgets, "widgets", "cornerRadiusDp", 0.0, 32.0, parsed.widgets.cornerRadiusDp, notes)
        boolField(widgets, "widgets", "showStackDots", parsed.widgets.showStackDots, notes)

        unknownFields(wallpaper, "wallpaper", WALLPAPER_FIELDS, notes)
        unknownFields(label, "label", LABEL_FIELDS, notes)
        boolField(label, "label", "show", parsed.label.show, notes)
        boolField(label, "label", "shadow", parsed.label.shadow, notes)
        enumField(label, "label", "plate", LabelStyle.PLATES, parsed.label.plate, notes)
        enumField(label, "label", "align", LabelStyle.ALIGNS, parsed.label.align, notes)

        unknownFields(footer, "footer", FOOTER_FIELDS, notes)
        enumField(footer, "footer", "style", FooterStyle.STYLES, parsed.footer.style, notes)

        unknownFields(texture, "texture", TEXTURE_FIELDS, notes)
        enumField(texture, "texture", "style", TextureStyle.STYLES, parsed.texture.style, notes)
        numberField(texture, "texture", "alpha", 0.0, 0.35, parsed.texture.alpha.toDouble(), notes)
        numberField(texture, "texture", "scaleDp", 4.0, 32.0, parsed.texture.scaleDp.toDouble(), notes)

        unknownFields(surfaces, "surfaces", SURFACE_FIELDS, notes)
        numberField(surfaces, "surfaces", "cornerRadiusDp", 0.0, 32.0, parsed.surfaces.cornerRadiusDp.toDouble(), notes)
        colourField(surfaces, "surfaces", "scrimColor", notes)

        unknownFields(motion, "motion", MOTION_FIELDS, notes)
        enumField(motion, "motion", "profile", MotionStyle.PROFILES, parsed.motion.profile, notes)
        numberField(motion, "motion", "pressScale", 0.88, 1.0, parsed.motion.pressScale.toDouble(), notes)

        unknownFields(glass, "glass", GLASS_FIELDS, notes)
        boolField(glass, "glass", "enabled", parsed.glass.enabled, notes)
        numberField(glass, "glass", "blurDp", 0.0, 48.0, parsed.glass.blurDp.toDouble(), notes)
        colourField(glass, "glass", "tint", notes)
        colourField(glass, "glass", "fallback", notes)

        unknownFields(home, "home", HOME_FIELDS, notes)
        enumField(home, "home", "layout", HomeStyle.LAYOUTS, parsed.home.layout, notes)
        boolField(wallpaper, "wallpaper", "blur", parsed.wallpaper.blur, notes)
        boolField(wallpaper, "wallpaper", "solid", parsed.wallpaper.solid, notes)
        numberField(wallpaper, "wallpaper", "scrim", 0.0, 0.9, parsed.wallpaper.scrim, notes)

        return ThemePaste(ThemeBlock.Upsert(parsed), ThemeReport(emptyList(), notes))
    }

    private fun valueOf(text: String): Any? {
        val tokener = JSONTokener(text)
        val value = tokener.nextValue()
        if (value == null || value == JSONObject.NULL) throw JSONException("it is empty")
        if (tokener.nextClean() != END) {
            throw JSONException("there is more text after the object; a block is exactly one JSON object")
        }
        return value
    }

    private fun schemaVersion(json: JSONObject, notes: MutableList<ThemeFinding>) {
        if (!json.has("schemaVersion")) return
        val raw = json.opt("schemaVersion")
        if (raw !is Number) {
            note(notes, "schemaVersion", "must be a number, and ${describe(raw)} was pasted; this build writes ${Themeset.SCHEMA_VERSION}")
            return
        }
        val version = raw.toInt()
        if (version > Themeset.SCHEMA_VERSION) {
            note(
                notes,
                "schemaVersion",
                "written for schema $version and this build reads ${Themeset.SCHEMA_VERSION}; " +
                    "fields it does not know are ignored",
            )
        }
    }

    private fun nameField(json: JSONObject, notes: MutableList<ThemeFinding>) {
        if (!json.has("name")) return
        val raw = json.opt("name")
        if (raw !is String) {
            note(notes, "name", "must be text, and ${describe(raw)} was pasted; the id is shown instead")
        } else if (raw.isBlank()) {
            note(notes, "name", "is empty; the id is shown instead")
        }
    }

    private fun columnsField(grid: JSONObject?, used: Int, notes: MutableList<ThemeFinding>) {
        if (grid == null || !grid.has("columns")) return
        val raw = grid.opt("columns")
        if (raw !is Number) {
            note(notes, "grid.columns", "must be a number, and ${describe(raw)} was pasted; used $used")
            return
        }
        val value = raw.toInt()
        if (value != 0 && value !in 3..6) {
            note(notes, "grid.columns", "$value is not 0 (automatic) or 3 to 6; used $used")
        }
    }

    private fun enumField(
        obj: JSONObject?,
        section: String,
        key: String,
        options: Set<String>,
        used: String,
        notes: MutableList<ThemeFinding>,
    ) {
        if (obj == null || !obj.has(key)) return
        val raw = obj.opt(key)
        val listed = options.joinToString(", ")
        if (raw !is String) {
            note(notes, "$section.$key", "must be one of $listed, and ${describe(raw)} was pasted; used \"$used\"")
            return
        }
        if (raw !in options) {
            note(notes, "$section.$key", "\"$raw\" is not one of $listed; used \"$used\"")
        }
    }

    private fun numberField(
        obj: JSONObject?,
        section: String,
        key: String,
        min: Double,
        max: Double,
        used: Number,
        notes: MutableList<ThemeFinding>,
    ) {
        if (obj == null || !obj.has(key)) return
        val raw = obj.opt(key)
        if (raw !is Number) {
            note(notes, "$section.$key", "must be a number, and ${describe(raw)} was pasted; used ${number(used)}")
            return
        }
        val value = raw.toDouble()
        if (value.isNaN() || value < min || value > max) {
            note(notes, "$section.$key", "${number(raw)} is outside ${number(min)} to ${number(max)}; used ${number(used)}")
        }
    }

    private fun boolField(
        obj: JSONObject?,
        section: String,
        key: String,
        used: Boolean,
        notes: MutableList<ThemeFinding>,
    ) {
        if (obj == null || !obj.has(key)) return
        if (obj.opt(key) !is Boolean) {
            note(notes, "$section.$key", "must be true or false, and ${describe(obj.opt(key))} was pasted; used $used")
        }
    }

    private fun colourField(obj: JSONObject?, section: String, key: String, notes: MutableList<ThemeFinding>) {
        if (obj == null || !obj.has(key)) return
        val raw = obj.opt(key)
        if (raw !is String) {
            note(notes, "$section.$key", "must be a colour, and ${describe(raw)} was pasted; the colour already in force was kept")
            return
        }
        val hex = raw.removePrefix("#")
        val readable = (hex.length == 6 || hex.length == 8) && hex.toLongOrNull(16) != null
        if (!readable) {
            note(notes, "$section.$key", "\"$raw\" is not a colour like #RRGGBB; the colour already in force was kept")
        }
    }

    private fun unknownFields(
        obj: JSONObject?,
        section: String,
        known: Set<String>,
        notes: MutableList<ThemeFinding>,
    ) {
        if (obj == null) return
        obj.keys().forEach { key ->
            if (key !in known) note(notes, "", "unknown field \"$section.$key\" is ignored")
        }
    }

    private fun section(json: JSONObject, name: String, errors: MutableList<ThemeFinding>): JSONObject? {
        if (!json.has(name)) return null
        val value = json.optJSONObject(name)
        if (value == null) {
            errors += ThemeFinding(name, "must be an object, and ${describe(json.opt(name))} was pasted")
        }
        return value
    }

    private fun note(notes: MutableList<ThemeFinding>, where: String, detail: String) {
        notes += ThemeFinding(where, detail)
    }

    private fun refuse(where: String, detail: String): ThemePaste =
        ThemePaste(null, ThemeReport(errors = listOf(ThemeFinding(where, detail))))

    private fun describe(value: Any?): String = when (value) {
        null, JSONObject.NULL -> "nothing"
        is String -> "the text \"$value\""
        is Number -> "the number ${number(value)}"
        is Boolean -> "the word $value"
        is JSONArray -> "a list"
        is JSONObject -> "an object"
        else -> "a ${value.javaClass.simpleName}"
    }

    private fun number(value: Number): String {
        val asDouble = value.toDouble()
        return if (asDouble == asDouble.toLong().toDouble()) asDouble.toLong().toString() else asDouble.toString()
    }

    private const val END = '\u0000'

    private val TOP_FIELDS = setOf(
        "schemaVersion", "id", "name", "icon", "palette", "type", "grid", "clock", "label",
        "footer", "texture", "surfaces", "widgets", "wallpaper", "motion", "home", "glass",
    )
    private val ICON_FIELDS = setOf(
        "shape", "roundness", "cornerRadiusDp", "insetDp", "legacyInsetDp", "style", "pixelCells",
        "tint", "plate", "plateCornerRadiusDp", "shadow",
    )
    private val PALETTE_FIELDS = setOf(
        "mode", "background", "surface", "onSurface", "primary", "onPrimary", "secondary",
        "tertiary", "light",
    )
    private val TYPE_FIELDS = setOf(
        "roundness", "labelStyle", "family", "weightShift", "trackingEm", "scale",
    )
    private val GRID_FIELDS = setOf(
        "flow", "columns", "iconSizeDp", "labelLines", "tileCornerRadiusDp", "columnSpacingDp",
        "spacingDp", "rowSpacingDp", "edgePaddingDp", "edgeStartDp", "edgeEndDp", "labelGapDp",
        "listIndex", "dots",
    )
    private val CLOCK_FIELDS = setOf("style", "placement", "scale", "plate", "showDate", "align", "rule")
    private val LABEL_FIELDS = setOf("show", "shadow", "plate", "align")
    private val FOOTER_FIELDS = setOf("style")
    private val TEXTURE_FIELDS = setOf("style", "alpha", "scaleDp")
    private val SURFACE_FIELDS = setOf("cornerRadiusDp", "scrimColor")
    private val MOTION_FIELDS = setOf("profile", "pressScale")
    private val HOME_FIELDS = setOf("layout")
    private val GLASS_FIELDS = setOf("enabled", "blurDp", "tint", "fallback")
    private val WIDGET_FIELDS = setOf("cornerRadiusDp", "showStackDots")
    private val WALLPAPER_FIELDS = setOf("blur", "solid", "scrim")
    private val COLOURS = listOf(
        "background", "surface", "onSurface", "primary", "onPrimary", "secondary", "tertiary",
    )
}

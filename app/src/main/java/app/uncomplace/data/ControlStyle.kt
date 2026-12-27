package app.uncomplace.data

import org.json.JSONObject

/**
 * Every component in the app that a theme has to have an opinion about.
 *
 * This list is the contract. A themeset is not a home screen with a palette: it is the material,
 * the type and the control language of the whole app, and a control that no theme describes is a
 * control that quietly falls back to Material and looks like it wandered in from another app.
 * `ControlContractTest` walks this list against every built-in theme and fails on a gap, so adding
 * a control next month means adding a rule for it in every theme or the build says so.
 */
enum class Control(val id: String, val label: String) {
    TOP_BAR("topBar", "Top bar"),
    SETTINGS_HUB_ROW("settingsHubRow", "Settings hub row"),
    SETTINGS_ROW("settingsRow", "Settings row with description"),
    TOGGLE("toggle", "Toggle"),
    SLIDER_RAIL("sliderRail", "Slider rail"),
    SLIDER_KNOB("sliderKnob", "Slider knob"),
    SEGMENTED_CHIPS("segmentedChips", "Segmented chips"),
    PRIMARY_BUTTON("primaryButton", "Primary button"),
    SECONDARY_BUTTON("secondaryButton", "Secondary button"),
    BANNER("banner", "Banner"),
    DIALOG("dialog", "Dialog"),
    SHEET("sheet", "Sheet"),
    APP_TILE("appTile", "App tile"),
    APP_LABEL("appLabel", "App label"),
    CLOCK("clock", "Clock"),
    DRAWER_ROW("drawerRow", "Drawer row"),
    ICON_BUTTON("iconButton", "Round icon button"),
    PERMISSION_ROW("permissionRow", "Permission row with state"),
    ROW_ACTION("rowAction", "Action inside a row"),
    TOAST("toast", "Toast"),

    // What main added after the contract was written: the band at the foot of the home screen,
    // the one-handed layer and its ring, the live-content block, and the second line of an app's
    // name. Each is a component a theme has to have an opinion about, or it falls back to Material.
    FOOTER_BAND("footerBand", "Footer status band"),
    ONE_HANDED_LAYER("oneHandedLayer", "One-handed layer"),
    ONE_HANDED_RING("oneHandedRing", "One-handed ring"),
    LIVE_BLOCK("liveBlock", "Live content block"),
    APP_LABEL_LINE("appLabelSecondLine", "Second line of an app name"),
    ;

    companion object {
        val BY_ID: Map<String, Control> = entries.associateBy { it.id }
    }
}

/**
 * What one theme says one control is made of.
 *
 * Every field is a word from a closed set, so a rule is a sentence a person can read and a test can
 * check: a surface, an edge, a light, a shadow, a tint, a shape, a radius, a height, an inset and a
 * type role. Nothing here is a colour: the colours come from the palette and, for glass, from the
 * wallpaper behind the control.
 */
data class ControlRule(
    /** What the control is made of: the theme's material, its panel, or nothing at all. */
    val surface: String = SURFACE_NONE,
    /** How its edge is drawn: a lit rim, a hairline rule, a bracketed border, a hard border. */
    val edge: String = EDGE_NONE,
    /** Where its light comes from: one direction across the whole app, or nowhere. */
    val light: String = LIGHT_NONE,
    /** What it casts: a contact shadow, a hard offset block, or nothing. */
    val shadow: String = SHADOW_NONE,
    /** Where its colour comes from: the wallpaper behind it, the palette, the accent, or the ink. */
    val tint: String = TINT_NONE,
    val shape: String = SHAPE_ROUNDED,
    val radiusDp: Float = 16f,
    /** The control's own height. Zero means it is as tall as its content. */
    val heightDp: Float = 48f,
    /** The padding between the control's edge and its content. */
    val insetDp: Float = 12f,
    /** The type ramp role its label is set in. */
    val type: String = "body",
) {
    /** This rule with every field [base] has and this one does not, taken from [base]. */
    fun over(base: ControlRule): ControlRule = ControlRule(
        surface = surface.ifBlank { base.surface },
        edge = edge.ifBlank { base.edge },
        light = light.ifBlank { base.light },
        shadow = shadow.ifBlank { base.shadow },
        tint = tint.ifBlank { base.tint },
        shape = shape.ifBlank { base.shape },
        radiusDp = if (radiusDp.isNaN()) base.radiusDp else radiusDp,
        heightDp = if (heightDp.isNaN()) base.heightDp else heightDp,
        insetDp = if (insetDp.isNaN()) base.insetDp else insetDp,
        type = type.ifBlank { base.type },
    )

    fun toJson(): JSONObject = JSONObject()
        .put("surface", surface)
        .put("edge", edge)
        .put("light", light)
        .put("shadow", shadow)
        .put("tint", tint)
        .put("shape", shape)
        .put("radiusDp", radiusDp.toDouble())
        .put("heightDp", heightDp.toDouble())
        .put("insetDp", insetDp.toDouble())
        .put("type", type)

    companion object {
        const val SURFACE_GLASS = "glass"
        const val SURFACE_PANEL = "panel"
        const val SURFACE_TERMINAL = "terminal"
        const val SURFACE_BLOCK = "block"
        const val SURFACE_NONE = "none"
        val SURFACES = setOf(SURFACE_GLASS, SURFACE_PANEL, SURFACE_TERMINAL, SURFACE_BLOCK, SURFACE_NONE)

        const val EDGE_RIM = "rim"
        const val EDGE_RULE = "rule"
        const val EDGE_BRACKET = "bracket"
        const val EDGE_BORDER = "border"
        const val EDGE_NONE = "none"
        val EDGES = setOf(EDGE_RIM, EDGE_RULE, EDGE_BRACKET, EDGE_BORDER, EDGE_NONE)

        const val LIGHT_DIRECTIONAL = "directional"
        const val LIGHT_FLAT = "flat"
        const val LIGHT_NONE = "none"
        val LIGHTS = setOf(LIGHT_DIRECTIONAL, LIGHT_FLAT, LIGHT_NONE)

        const val SHADOW_CONTACT = "contact"
        const val SHADOW_HARD = "hard"
        const val SHADOW_NONE = "none"
        val SHADOWS = setOf(SHADOW_CONTACT, SHADOW_HARD, SHADOW_NONE)

        const val TINT_ADAPTIVE = "adaptive"
        const val TINT_SURFACE = "surface"
        const val TINT_ACCENT = "accent"
        const val TINT_INK = "ink"
        const val TINT_NONE = "none"
        val TINTS = setOf(TINT_ADAPTIVE, TINT_SURFACE, TINT_ACCENT, TINT_INK, TINT_NONE)

        const val SHAPE_CAPSULE = "capsule"
        const val SHAPE_ROUNDED = "rounded"
        const val SHAPE_SQUARE = "square"
        const val SHAPE_CUT = "cut"
        val SHAPES = setOf(SHAPE_CAPSULE, SHAPE_ROUNDED, SHAPE_SQUARE, SHAPE_CUT)
    }
}

/**
 * What a theme does to the page behind a dialog or a sheet.
 *
 * A modal that does not separate itself from the page is two things competing for the same
 * attention, and every theme answers this in its own language rather than sharing one grey scrim:
 * glass takes the light away, a terminal goes darker, a poster takes a second impression.
 */
data class Modal(
    val scrim: String = SCRIM_DIM,
    val amount: Float = 0.45f,
    val note: String = "",
) {
    fun toJson(): JSONObject = JSONObject()
        .put("scrim", scrim)
        .put("amount", amount.toDouble())
        .put("note", note)

    companion object {
        const val SCRIM_DIM = "dim"
        const val SCRIM_DARKER = "darker"
        const val SCRIM_HATCH = "hatch"
        const val SCRIM_FROST = "frost"
        const val SCRIM_SCANLINE = "scanline"
        const val SCRIM_VIGNETTE = "vignette"
        const val SCRIM_VEIL = "veil"
        const val SCRIM_GRID = "grid"
        const val SCRIM_STRIPE = "stripe"

        // Added with Noir and Dot, which are new themes and are not allowed to borrow another
        // theme's modal: a monochrome photograph is lit through a blind, and a dot theme is print.
        const val SCRIM_BLINDS = "blinds"
        const val SCRIM_HALFTONE = "halftone"

        /**
         * Every way this build can take the page back behind a modal.
         *
         * One treatment per theme rather than one grey at nine opacities: a dark page and a cream
         * page do not lose their light the same way, and a theme whose modal is a second impression
         * on paper is not the same modal as one that frosts the glass. Each one is drawn in
         * [app.uncomplace.ui.components.ControlScrim].
         */
        val SCRIMS = setOf(
            SCRIM_DIM, SCRIM_DARKER, SCRIM_HATCH, SCRIM_FROST, SCRIM_SCANLINE, SCRIM_VIGNETTE,
            SCRIM_VEIL, SCRIM_GRID, SCRIM_STRIPE, SCRIM_BLINDS, SCRIM_HALFTONE,
        )

        fun fromJson(json: JSONObject?, fallback: Modal = Modal()): Modal {
            if (json == null) return fallback
            val scrim = json.optString("scrim").takeIf { it in SCRIMS } ?: fallback.scrim
            val amount = json.optDouble("amount").let {
                if (it.isNaN() || it.isInfinite()) fallback.amount else it.toFloat()
            }.coerceIn(0f, 1f)
            return Modal(scrim = scrim, amount = amount, note = json.optString("note", fallback.note))
        }
    }
}

/**
 * A theme's control language: one rule per control, and the rule every other control falls back to.
 *
 * The fallback exists so a themeset a model writes from a paragraph still applies to every control;
 * it is not a licence for a built-in theme to leave a control out. [gaps] is what the test reads.
 */
data class Controls(
    val default: ControlRule = ControlRule(),
    val rules: Map<String, ControlRule> = emptyMap(),
    /** What happens to the page behind a modal. Part of the contract, not a per-screen decision. */
    val modal: Modal = Modal(),
) {
    /** The rule in force for [control]: its own, or the theme's default. */
    fun of(control: Control): ControlRule = rules[control.id] ?: default

    /** True when the theme names this control itself rather than falling back. */
    fun declares(control: Control): Boolean = rules.containsKey(control.id)

    /** The controls this theme says nothing about. Empty for a built-in theme. */
    fun gaps(): List<Control> = Control.entries.filterNot { declares(it) }

    fun toJson(): JSONObject {
        val json = JSONObject().put("default", default.toJson())
        rules.forEach { (id, rule) -> json.put(id, rule.toJson()) }
        json.put("modal", modal.toJson())
        return json
    }

    companion object {
        val EMPTY = Controls()

        /** Reads the block, filling every unstated field from the theme's own default rule. */
        fun fromJson(
            json: JSONObject?,
            fallback: Controls = EMPTY,
            ignored: MutableList<String>? = null,
        ): Controls {
            if (json == null) return fallback
            val base = ruleOf(json.optJSONObject("default"), fallback.default)
            val rules = LinkedHashMap<String, ControlRule>()
            json.keys().forEach { key ->
                if (key == "default" || key == "modal") return@forEach
                // A rule for a control this build does not have is ignored, and named in the
                // report rather than refusing the whole themeset. A dock rule and a search field
                // rule were both in the contract once and both are gone, and a themeset written
                // against them still has to apply: one dead key is not a broken theme.
                if (key !in Control.BY_ID) {
                    ignored?.add("controls." + key)
                    return@forEach
                }
                rules[key] = ruleOf(json.optJSONObject(key), base)
            }
            return Controls(default = base, rules = rules, modal = Modal.fromJson(json.optJSONObject("modal"), fallback.modal))
        }

        private fun ruleOf(json: JSONObject?, base: ControlRule): ControlRule {
            if (json == null) return base
            fun text(key: String, allowed: Set<String>, fallback: String): String =
                json.optString(key).takeIf { it in allowed } ?: fallback
            fun number(key: String, fallback: Float): Float {
                if (!json.has(key)) return fallback
                val value = json.optDouble(key)
                return if (value.isNaN() || value.isInfinite()) fallback else value.toFloat()
            }
            return ControlRule(
                surface = text("surface", ControlRule.SURFACES, base.surface),
                edge = text("edge", ControlRule.EDGES, base.edge),
                light = text("light", ControlRule.LIGHTS, base.light),
                shadow = text("shadow", ControlRule.SHADOWS, base.shadow),
                tint = text("tint", ControlRule.TINTS, base.tint),
                shape = text("shape", ControlRule.SHAPES, base.shape),
                radiusDp = number("radiusDp", base.radiusDp).coerceIn(0f, 48f),
                heightDp = number("heightDp", base.heightDp).coerceIn(0f, 400f),
                insetDp = number("insetDp", base.insetDp).coerceIn(0f, 48f),
                type = json.optString("type").ifBlank { base.type },
            )
        }
    }
}

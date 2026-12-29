package app.uncomplace.data

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import org.json.JSONObject

/**
 * A themeset: the launcher's whole look as data.
 *
 * A theme is not a palette. It is the icon pack (the mask, what the artwork is made of, the plate
 * behind it), the ground and ink it is printed on, the face and weight of the type, the density of
 * the grid, how names are set, what the header and the footer are, the texture behind everything,
 * the radii of the surfaces and how the launcher moves. Each of those is a field here, and each
 * field is read by the code that draws it: nothing in this file is decoration.
 *
 * Everything is a field with a default, so a themeset that only says `{"id":"mine"}` still
 * applies and still works: every missing value falls back, every unknown value is ignored rather
 * than rejected, and a value out of range is clamped. That is what makes it safe for a model to
 * write one from a paragraph of prose with nothing but the schema in front of it.
 */
data class Themeset(
    val id: String,
    val name: String,
    val icon: IconStyle,
    val palette: Palette,
    /**
     * The ground the theme uses when the phone is in light mode, when it has two.
     *
     * Some looks are two looks: a cream panel with black ink and a black panel with cream ink
     * are the same instrument, not two themes. A theme that carries a light palette follows the
     * phone's own setting instead of forcing one ground, and a theme with only one palette
     * ignores the setting entirely.
     */
    val paletteLight: Palette? = null,
    val type: TypeStyle,
    val grid: GridStyle,
    val clock: ClockStyle,
    val label: LabelStyle,
    val footer: FooterStyle,
    val texture: TextureStyle,
    val surfaces: SurfaceStyle,
    val widgets: WidgetStyle,
    val wallpaper: WallpaperStyle,
    val motion: MotionStyle,
    /**
     * How the home screen itself is laid out: a grid of icons, or the instrument panel, where the
     * readings are drawn blocks above the grid and the surface sits inside a frame.
     */
    val home: HomeStyle,
    /**
     * The glass the theme is made of, when it is made of one.
     *
     * This is the LiquidDroid glass: a recorded source layer, a lens over a blurred sample of it,
     * and a shine. The theme states only what the renderer needs to know - whether the theme is
     * glass, how much blur, and the two colours the panes fall back to - because the optics belong
     * to the vendored file and not to the theme.
     */
    val glass: GlassStyle = GlassStyle(),
    /**
     * The theme's control language: one rule for every control in the app. This is the difference
     * between a theme and a paint job, and `ControlContractTest` fails when a theme leaves one out.
     */
    val controls: Controls = Controls.EMPTY,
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
            .put("insetDp", icon.insetDp.toDouble())
            .put("style", icon.style)
            .put("pixelCells", icon.pixelCells)
            .put("tint", icon.tint)
            .put("plate", icon.plate)
            .put("plateCornerRadiusDp", icon.plateCornerRadiusDp.toDouble())
            .put("shadow", icon.shadow))
        .put("palette", palette.toJson().also { json ->
            paletteLight?.let { json.put("light", it.toJson()) }
        })
        .put("type", JSONObject()
            .put("roundness", type.roundness)
            .put("labelStyle", type.labelStyle)
            .put("family", type.family)
            .put("weightShift", type.weightShift)
            .put("trackingEm", type.trackingEm.toDouble())
            .put("scale", type.scale.toDouble())
            // The ramp is part of the theme, so it goes out the same way it came in: a theme
            // exported and pasted back has to set the same sizes, or the round trip loses the type.
            .put("ramp", JSONObject().also { ramp ->
                type.ramp.forEach { (role, size) -> ramp.put(role, size.toDouble()) }
            }))
        .put("grid", JSONObject()
            .put("flow", grid.flow)
            .put("columns", grid.columns)
            .put("iconSizeDp", grid.iconSizeDp)
            .put("labelLines", grid.labelLines)
            .put("tileCornerRadiusDp", grid.tileCornerRadiusDp.toDouble())
            .put("columnSpacingDp", grid.columnSpacingDp.toDouble())
            .put("rowSpacingDp", grid.rowSpacingDp.toDouble())
            .put("edgePaddingDp", grid.edgePaddingDp.toDouble())
            .put("labelGapDp", grid.labelGapDp.toDouble())
            .put("listIndex", grid.listIndex)
            .also { json ->
                // Only written when a theme actually breaks its own symmetry, so a theme that
                // has one margin exports one margin and nothing else.
                grid.edgeStartDp?.let { json.put("edgeStartDp", it.toDouble()) }
                grid.edgeEndDp?.let { json.put("edgeEndDp", it.toDouble()) }
            })
        .put("clock", JSONObject()
            .put("style", clock.style)
            .put("placement", clock.placement)
            .put("scale", clock.scale.toDouble())
            .put("plate", clock.plate)
            .put("showDate", clock.showDate)
            .put("align", clock.align)
            .put("rule", clock.rule))
        .put("label", JSONObject()
            .put("show", label.show)
            .put("shadow", label.shadow)
            .put("plate", label.plate)
            .put("align", label.align))
        .put("footer", JSONObject().put("style", footer.style))
        .put("texture", JSONObject()
            .put("style", texture.style)
            .put("alpha", texture.alpha.toDouble())
            .put("scaleDp", texture.scaleDp.toDouble()))
        .put("surfaces", JSONObject()
            .put("cornerRadiusDp", surfaces.cornerRadiusDp.toDouble())
            .put("scrimColor", surfaces.scrimColor.toHex()))
        .put("widgets", JSONObject()
            .put("cornerRadiusDp", widgets.cornerRadiusDp.toDouble())
            .put("showStackDots", widgets.showStackDots))
        .put("wallpaper", JSONObject()
            .put("blur", wallpaper.blur)
            .put("solid", wallpaper.solid)
            .put("scrim", wallpaper.scrim.toDouble()))
        .put(
            "glass",
            JSONObject()
                .put("enabled", glass.enabled)
                .put("blurDp", glass.blurDp.toDouble())
                .put("tint", glass.tint)
                .put("fallback", glass.fallback),
        )
        .put("motion", JSONObject()
            .put("profile", motion.profile)
            .put("pressScale", motion.pressScale.toDouble()))
        .put("home", JSONObject().put("layout", home.layout))
        .put("controls", controls.toJson())

    companion object {
        const val SCHEMA_VERSION = 3

        const val NAME_LIQUID_GLASS = "Liquid glass"

        /** The schema itself, in words a model can be handed. Shipped in the app and the repo. */
        val SCHEMA_DOC = """
            {
              "schemaVersion": 3,
              "id": "string, required, unique",
              "name": "string, shown in the picker",

              "icon": {
                "shape": "squircle | rounded | circle | square | arch | cut",
                "roundness": "2.1-12, squircle only; 4 is the default squircle, higher is squarer",
                "cornerRadiusDp": "0-48, rounded and cut only",
                "insetDp": "0-16, the margin a glyph's artwork keeps inside the mask",
                "style": "plain | monochrome | duotone | outline | pixel",
                "pixelCells": "6-24, the cells across a pixel-style icon",
                "tint": "true draws every icon in the theme's primary colour",
                "plate": "none | surface | ink | accent: what is painted behind a glyph",
                "plateCornerRadiusDp": "0-48",
                "shadow": "true lifts every icon off the ground"
              },

              "palette": {
                "mode": "static | dynamic (dynamic follows the wallpaper, Android 12+)",
                "background": "#RRGGBB", "surface": "#RRGGBB", "onSurface": "#RRGGBB",
                "primary": "#RRGGBB", "onPrimary": "#RRGGBB",
                "secondary": "#RRGGBB", "tertiary": "#RRGGBB",
                "light": "optional, the same fields: the ground used when the phone is in light mode"
              },

              "type": {
                "family": "allo | pixel (pixel is the dot-matrix face)",
                "roundness": "0-100, the Allo ROND axis",
                "labelStyle": "normal | mono | upper | wide",
                "weightShift": "-200 to 200, added to every role's weight",
                "trackingEm": "-0.02 to 0.12, added to every role's letter spacing",
                "scale": "0.85-1.15, multiplies every role's size",
                "ramp": "optional, a size in sp per role: display, title, sheetTitle, search, row, body, label, caption, section"
              },

              "grid": {
                "flow": "grid | list (list is one app per row: icon, index, name beside it)",
                "columns": "0 = automatic, else 3-6; a list flow ignores it",
                "iconSizeDp": "40-72",
                "labelLines": "1-2",
                "tileCornerRadiusDp": "0-48",
                "columnSpacingDp": "0-24",
                "rowSpacingDp": "0-28",
                "edgePaddingDp": "0-28, the margin at the left and right of the screen",
                "edgeStartDp": "optional, 0-28: the left margin when a theme is not symmetric",
                "edgeEndDp": "optional, 0-28: the right margin when a theme is not symmetric",
                "labelGapDp": "0-20, the space between an icon and its name",
                "listIndex": "true numbers every row of a list flow"
              },

              "clock": {
                "style": "large | compact | mono | panel | bitmap | segments | hairline (bitmap is block cells, segments is seven bars per digit, hairline is thin strokes with the unlit segments ghosted)",
                "placement": "top | bottom | none",
                "scale": "0.6-1.6, multiplies the clock's size",
                "plate": "none | surface | ink: a filled box behind the header",
                "showDate": true,
                "align": "start | center | end",
                "rule": "true draws a hairline under the header"
              },

              "label": {
                "show": "false draws the icons with no names at all",
                "shadow": "true gives every name a shadow so it reads on a photo",
                "plate": "none | ink | surface: a plate behind each name",
                "align": "center | start"
              },

              "footer": { "style": "none | rule | status" },

              "texture": {
                "style": "none | dots | grid | scanlines | checker",
                "alpha": "0.0-0.35, how strongly the texture is printed",
                "scaleDp": "4-32, the size of one cell of the texture"
              },

              "surfaces": {
                "cornerRadiusDp": "0-32, the radius of every sheet, card and dialog",
                "scrimColor": "#RRGGBB, the colour the wallpaper is darkened with"
              },

              "widgets": { "cornerRadiusDp": "0-32", "showStackDots": true },

              "wallpaper": {
                "blur": true,
                "solid": "true paints the theme's own background instead of the system wallpaper",
                "scrim": "0.0-0.9"
              },

              "motion": {
                "profile": "crisp | soft | springy | still",
                "pressScale": "0.88-1.0, how far an icon shrinks under a finger"
              },

              "home": { "layout": "grid | panel" },

              "glass": {
                "enabled": "true makes the theme's panes glass; false is a flat theme",
                "blurDp": "0-48, how much of the sample under a pane is blurred before the lens",
                "tint": "#AARRGGBB laid over the pane",
                "fallback": "#RRGGBB drawn where the pane has nothing to sample, and on API below 33"
              },

              "controls": {
                "default": "a rule every control falls back to; a built-in theme states every control itself",
                "topBar | settingsHubRow | settingsRow | toggle | sliderRail | sliderKnob | segmentedChips | primaryButton | secondaryButton | banner | dialog | sheet | dock | appTile | clock | toast": {
                  "surface": "panel | terminal | block | none",
                  "edge": "rim | rule | bracket | border | none",
                  "light": "directional | flat | none",
                  "shadow": "contact | hard | none",
                  "tint": "adaptive | surface | accent | ink | none",
                  "shape": "capsule | rounded | square | cut",
                  "radiusDp": "0-48",
                  "heightDp": "0-400, zero is as tall as its content",
                  "insetDp": "0-48, the padding inside the control",
                  "type": "a ramp role: display | title | sheetTitle | search | row | body | label | caption | section"
                }
              },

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
                "schemaVersion", "id", "name", "icon", "palette", "type", "grid", "clock",
                "label", "footer", "texture", "surfaces", "widgets", "wallpaper", "motion", "home",
                "controls", "glass",
            )
            json.keys().forEach { key -> if (key !in known) ignored += key }

            val icon = json.optJSONObject("icon")
            val palette = json.optJSONObject("palette")
            val type = json.optJSONObject("type")
            val grid = json.optJSONObject("grid")
            val clock = json.optJSONObject("clock")
            val label = json.optJSONObject("label")
            val footer = json.optJSONObject("footer")
            val texture = json.optJSONObject("texture")
            val surfaces = json.optJSONObject("surfaces")
            val widgets = json.optJSONObject("widgets")
            val wallpaper = json.optJSONObject("wallpaper")
            val motion = json.optJSONObject("motion")
            val home = json.optJSONObject("home")
            val controls = Controls.fromJson(json.optJSONObject("controls"), fallback.controls, ignored)
            val glass = json.optJSONObject("glass")

            // v1 wrote a lattice of dots as grid.dots; it is the same thing as texture "dots".
            val legacyDots = grid?.optBoolean("dots") == true
            val textureStyle = when {
                texture?.optString("style")?.takeIf { it in TextureStyle.STYLES } != null ->
                    texture.optString("style")
                legacyDots -> TextureStyle.STYLE_DOTS
                else -> fallback.texture.style
            }

            val id = json.optString("id").ifBlank { fallback.id }
            val name = json.optString("name").ifBlank { json.optString("id").ifBlank { fallback.name } }

            return Themeset(
                id = id,
                name = name,
                icon = IconStyle(
                    shape = icon.enumOr("shape", IconStyle.SHAPES, fallback.icon.shape),
                    roundness = icon.floatOr("roundness", fallback.icon.roundness)
                        .coerceIn(2.1f, 12f),
                    cornerRadiusDp = icon.floatOr("cornerRadiusDp", fallback.icon.cornerRadiusDp)
                        .coerceIn(0f, 48f),
                    insetDp = icon.floatOr(
                        "insetDp",
                        icon.floatOr("legacyInsetDp", fallback.icon.insetDp),
                    ).coerceIn(0f, 16f),
                    style = icon.enumOr("style", IconStyle.STYLES, fallback.icon.style),
                    pixelCells = icon.intOr("pixelCells", fallback.icon.pixelCells)
                        .coerceIn(6, 24),
                    tint = icon?.optBoolean("tint") ?: fallback.icon.tint,
                    plate = icon.enumOr("plate", IconStyle.PLATES, fallback.icon.plate),
                    plateCornerRadiusDp = icon.floatOr(
                        "plateCornerRadiusDp",
                        fallback.icon.plateCornerRadiusDp,
                    ).coerceIn(0f, 48f),
                    shadow = icon?.optBoolean("shadow") ?: fallback.icon.shadow,
                ),
                palette = paletteOf(palette, fallback.palette),
                paletteLight = palette?.optJSONObject("light")?.let { light ->
                    paletteOf(light, fallback.paletteLight ?: fallback.palette)
                },
                type = TypeStyle(
                    roundness = type.intOr("roundness", fallback.type.roundness).coerceIn(0, 100),
                    labelStyle = type.enumOr("labelStyle", TypeStyle.LABEL_STYLES, fallback.type.labelStyle),
                    family = type.enumOr("family", TypeStyle.FAMILIES, fallback.type.family),
                    weightShift = type.intOr("weightShift", fallback.type.weightShift)
                        .coerceIn(-200, 200),
                    trackingEm = type.floatOr("trackingEm", fallback.type.trackingEm)
                        .coerceIn(-0.02f, 0.12f),
                    scale = type.floatOr("scale", fallback.type.scale).coerceIn(0.85f, 1.15f),
                    ramp = rampOf(type?.optJSONObject("ramp"), fallback.type.ramp),
                ),
                grid = GridStyle(
                    flow = grid.enumOr("flow", GridStyle.FLOWS, fallback.grid.flow),
                    columns = (grid?.optInt("columns") ?: fallback.grid.columns)
                        .let { if (it == 0) 0 else it.coerceIn(3, 6) },
                    iconSizeDp = grid.intOr("iconSizeDp", fallback.grid.iconSizeDp)
                        .coerceIn(40, 72),
                    labelLines = grid.intOr("labelLines", fallback.grid.labelLines).coerceIn(1, 2),
                    tileCornerRadiusDp = grid.floatOr(
                        "tileCornerRadiusDp",
                        fallback.grid.tileCornerRadiusDp,
                    ).coerceIn(0f, 48f),
                    columnSpacingDp = grid.floatOr(
                        "columnSpacingDp",
                        grid.floatOr("spacingDp", fallback.grid.columnSpacingDp),
                    ).coerceIn(0f, 24f),
                    rowSpacingDp = grid.floatOr("rowSpacingDp", fallback.grid.rowSpacingDp)
                        .coerceIn(0f, 28f),
                    edgePaddingDp = grid.floatOr("edgePaddingDp", fallback.grid.edgePaddingDp)
                        .coerceIn(0f, 28f),
                    edgeStartDp = (grid.floatOrNull("edgeStartDp") ?: fallback.grid.edgeStartDp)
                        ?.coerceIn(0f, 28f),
                    edgeEndDp = (grid.floatOrNull("edgeEndDp") ?: fallback.grid.edgeEndDp)
                        ?.coerceIn(0f, 28f),
                    labelGapDp = grid.floatOr("labelGapDp", fallback.grid.labelGapDp)
                        .coerceIn(0f, 20f),
                    listIndex = grid?.optBoolean("listIndex") ?: fallback.grid.listIndex,
                ),
                clock = ClockStyle(
                    style = clock.enumOr("style", ClockStyle.STYLES, fallback.clock.style),
                    placement = clock.enumOr(
                        "placement",
                        ClockStyle.PLACEMENTS,
                        fallback.clock.placement,
                    ),
                    scale = clock.floatOr("scale", fallback.clock.scale).coerceIn(0.6f, 1.6f),
                    plate = clock.enumOr("plate", ClockStyle.PLATES, fallback.clock.plate),
                    showDate = clock?.optBoolean("showDate") ?: fallback.clock.showDate,
                    align = clock.enumOr("align", ClockStyle.ALIGNS, fallback.clock.align),
                    rule = clock?.optBoolean("rule") ?: fallback.clock.rule,
                ),
                label = LabelStyle(
                    show = label?.optBoolean("show") ?: fallback.label.show,
                    shadow = label?.optBoolean("shadow") ?: fallback.label.shadow,
                    plate = label.enumOr("plate", LabelStyle.PLATES, fallback.label.plate),
                    align = label.enumOr("align", LabelStyle.ALIGNS, fallback.label.align),
                    color = label?.optString("color")?.takeIf { it.isNotBlank() }
                        ?: fallback.label.color,
                ),
                footer = FooterStyle(
                    style = footer.enumOr("style", FooterStyle.STYLES, fallback.footer.style),
                ),
                texture = TextureStyle(
                    style = textureStyle,
                    alpha = texture.floatOr("alpha", fallback.texture.alpha).coerceIn(0f, 0.35f),
                    scaleDp = texture.floatOr("scaleDp", fallback.texture.scaleDp)
                        .coerceIn(4f, 32f),
                ),
                surfaces = SurfaceStyle(
                    cornerRadiusDp = surfaces.floatOr(
                        "cornerRadiusDp",
                        fallback.surfaces.cornerRadiusDp,
                    ).coerceIn(0f, 32f),
                    scrimColor = surfaces.colorOr("scrimColor", fallback.surfaces.scrimColor),
                ),
                widgets = WidgetStyle(
                    cornerRadiusDp = widgets.floatOr(
                        "cornerRadiusDp",
                        fallback.widgets.cornerRadiusDp,
                    ).coerceIn(0f, 32f),
                    showStackDots = widgets?.optBoolean("showStackDots")
                        ?: fallback.widgets.showStackDots,
                ),
                wallpaper = WallpaperStyle(
                    blur = wallpaper?.optBoolean("blur") ?: fallback.wallpaper.blur,
                    solid = wallpaper?.optBoolean("solid") ?: fallback.wallpaper.solid,
                    scrim = wallpaper.floatOr("scrim", fallback.wallpaper.scrim)
                        .coerceIn(0f, 0.9f),
                ),
                home = HomeStyle(
                    layout = home.enumOr("layout", HomeStyle.LAYOUTS, fallback.home.layout),
                ),
                controls = controls,
                glass = GlassStyle(
                    enabled = glass?.optBoolean("enabled") ?: fallback.glass.enabled,
                    blurDp = glass.floatOr("blurDp", fallback.glass.blurDp).coerceIn(0f, 48f),
                    tint = glass?.optString("tint").orEmpty().ifBlank { fallback.glass.tint },
                    fallback = glass?.optString("fallback").orEmpty().ifBlank { fallback.glass.fallback },
                ),
                motion = MotionStyle(
                    profile = motion.enumOr("profile", MotionStyle.PROFILES, fallback.motion.profile),
                    pressScale = motion.floatOr("pressScale", fallback.motion.pressScale)
                        .coerceIn(0.88f, 1f),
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
            label = LabelStyle(),
            footer = FooterStyle(),
            texture = TextureStyle(),
            surfaces = SurfaceStyle(),
            widgets = WidgetStyle(),
            wallpaper = WallpaperStyle(),
            motion = MotionStyle(),
            home = HomeStyle(),
        )
    }
}

/**
 * The icon pack: the mask every icon is drawn through, and what the artwork inside it is made of.
 *
 * `style` is the difference between an icon pack and a mask. `plain` is the app's own artwork.
 * `monochrome` is its silhouette in the theme's ink, the way a glyph pack on a desktop looks.
 * `duotone` maps the artwork's light to one colour and its dark to another. `outline` keeps only
 * the edge of the silhouette. `pixel` samples the artwork down to a grid of cells and draws it
 * back as squares, which is the only way a pixel icon is a pixel icon rather than a small picture.
 */
data class IconStyle(
    val shape: String = "squircle",
    val roundness: Float = 4f,
    val cornerRadiusDp: Float = 16f,
    /** The margin a glyph's artwork keeps inside the mask, in dp at the drawn icon size. */
    val insetDp: Float = 4f,
    val style: String = STYLE_PLAIN,
    /** How many cells across a pixel icon is sampled. */
    val pixelCells: Int = 12,
    /** Draw every icon in the theme's primary colour. */
    val tint: Boolean = false,
    /** What is painted behind a glyph that does not fill its mask. */
    val plate: String = PLATE_SURFACE,
    val plateCornerRadiusDp: Float = 0f,
    val shadow: Boolean = false,
) {
    companion object {
        val SHAPES = setOf("squircle", "rounded", "circle", "square", "arch", "cut")
        const val STYLE_PLAIN = "plain"
        const val STYLE_MONOCHROME = "monochrome"
        const val STYLE_DUOTONE = "duotone"
        const val STYLE_OUTLINE = "outline"
        const val STYLE_PIXEL = "pixel"

        /**
         * One bit per pixel: the artwork at its own luminance midpoint, in the theme's ink, on the
         * theme's ground. The alpha mask is the artwork's own, so a white glyph on a dark icon and
         * a dark glyph on a white one both read on either ground.
         */
        const val STYLE_THRESHOLD = "threshold"

        /**
         * The artwork printed as a dithered bitmap: an ordered 4x4 screen turns the icon's own
         * tones into dots of ink on the ground, which is how every object in the references is
         * drawn. The mark stays readable and it stops being a flat shape.
         */
        const val STYLE_DITHER = "dither"

        /**
         * The icon is a piece of the theme's glass: a refractive tile with a lit rim, sitting on
         * the wallpaper, with the app's own artwork inside it at the concentric radius. This is
         * not a picture in a rounded box, which is what every other style draws.
         */
        const val STYLE_GLASS = "glass"
        val STYLES = setOf(
            STYLE_PLAIN, STYLE_MONOCHROME, STYLE_DUOTONE, STYLE_OUTLINE, STYLE_PIXEL, STYLE_GLASS,
            STYLE_THRESHOLD, STYLE_DITHER,
        )
        const val PLATE_NONE = "none"
        const val PLATE_SURFACE = "surface"
        const val PLATE_INK = "ink"
        const val PLATE_ACCENT = "accent"

        /**
         * A plate in the artwork's own colour, read from its centre pixel. This is what makes an
         * icon a hard square: an app's artwork is usually a rounded square with transparent
         * corners, and no mask radius removes that, because the rounding is in the artwork and not
         * in the mask. Filling behind it with its own colour turns the transparent corners into
         * the icon's colour, so the tile is a square with the glyph on it.
         */
        const val PLATE_ARTWORK = "artwork"
        val PLATES =
            setOf(PLATE_NONE, PLATE_SURFACE, PLATE_INK, PLATE_ACCENT, PLATE_ARTWORK)

        /** True when the icon pack redraws the artwork, so the drawn bitmap is not the app's own. */
        fun redrawsArtwork(style: IconStyle): Boolean =
            style.style != STYLE_PLAIN || style.tint
    }
}

data class Palette(
    val mode: String = "static",
    val background: Color = Color(0xFF101014),
    val surface: Color = Color(0xFF1B1A20),
    val onSurface: Color = Color(0xFFEDEBF1),
    val primary: Color = Color(0xFFFF9E64),
    val onPrimary: Color = Color(0xFF3A1A05),
    val secondary: Color = Color(0xFFFF9E64),
    val tertiary: Color = Color(0xFFFF9E64),
) {
    fun toJson(): JSONObject = JSONObject()
        .put("mode", mode)
        .put("background", background.toHex())
        .put("surface", surface.toHex())
        .put("onSurface", onSurface.toHex())
        .put("primary", primary.toHex())
        .put("onPrimary", onPrimary.toHex())
        .put("secondary", secondary.toHex())
        .put("tertiary", tertiary.toHex())
}

data class TypeStyle(
    val roundness: Int = 50,
    /** How app names are set: normal, mono, upper, or wide (letter-spaced). */
    val labelStyle: String = "normal",
    /** Which face the whole app is set in: Allo, or the dot-matrix face. */
    val family: String = FAMILY_ALLO,
    /** Added to every role's weight. A theme can be lighter or heavier than the base scale. */
    val weightShift: Int = 0,
    /** Added to every role's letter spacing, in em. */
    val trackingEm: Float = 0f,
    /** Multiplies every role's size. */
    val scale: Float = 1f,
    /**
     * The ramp itself: a size in sp for each role the app sets text in.
     *
     * The components ask the theme for a role, never for a size. A theme that declares no ramp gets
     * the launcher's own scale, so nothing that shipped before this field changed, and a theme that
     * declares one sets its own type rather than inheriting another theme's proportions.
     */
    val ramp: Map<String, Float> = emptyMap(),
) {
    /** The size for [role], or the launcher's own when the theme does not say. */
    fun sizeOf(role: String, fallback: Float): Float = ramp[role] ?: fallback

    companion object {
        val LABEL_STYLES = setOf("normal", "mono", "upper", "wide")
        const val FAMILY_ALLO = "allo"
        const val FAMILY_PIXEL = "pixel"
        /** One fixed-width face for the whole app, for a theme that is a terminal. */
        const val FAMILY_MONO = "mono"
        val FAMILIES = setOf(FAMILY_ALLO, FAMILY_PIXEL, FAMILY_MONO)
        /** The roles a ramp can set. A role the app asks for and the theme omits uses the default. */
        val RAMP_ROLES = setOf(
            "display", "title", "sheetTitle", "search", "row", "body", "label", "caption",
            "section",
            // A state is its own role: it is smaller than the row's title, because it is not a
            // second title. "Not granted" set at the title's size reads as another heading.
            "state",
        )
    }
}

data class GridStyle(
    /** `grid` is the tiled home screen; `list` is one app per row, which is a different screen. */
    val flow: String = FLOW_GRID,
    val columns: Int = 0,
    val iconSizeDp: Int = 52,
    val labelLines: Int = 2,
    val tileCornerRadiusDp: Float = 24f,
    /** Space between columns. */
    val columnSpacingDp: Float = 4f,
    /** Space between rows of the grid: the theme's rhythm. */
    val rowSpacingDp: Float = 2f,
    /** The margin at the left and right of the screen. */
    val edgePaddingDp: Float = 12f,
    /**
     * The margin at the start of the screen, when a theme does not use the same one at both ends.
     *
     * A screen with equal margins on both sides is the default and is what every theme shipped
     * with. A theme whose whole idea is a printed sheet with a wide margin on one side and a
     * narrow one on the other says so here; a theme that says nothing gets [edgePaddingDp] at
     * both ends, so nothing that shipped before this field changed.
     */
    val edgeStartDp: Float? = null,
    /** The margin at the end of the screen, when it differs from the start. */
    val edgeEndDp: Float? = null,
    /** The space between an icon and its name. */
    val labelGapDp: Float = 7f,
    /** Number every row of a list flow, the way a printed index is numbered. */
    val listIndex: Boolean = false,
) {
    /** The left margin actually drawn: the theme's own, or its one padding. */
    fun startInsetDp(): Float = edgeStartDp ?: edgePaddingDp

    /** The right margin actually drawn. */
    fun endInsetDp(): Float = edgeEndDp ?: edgePaddingDp

    companion object {
        const val FLOW_GRID = "grid"
        const val FLOW_LIST = "list"
        val FLOWS = setOf(FLOW_GRID, FLOW_LIST)
    }
}

data class ClockStyle(
    val style: String = "large",
    /** Where the header sits: above the apps, below them, or nowhere at all. */
    val placement: String = PLACEMENT_TOP,
    /** Multiplies the size the style is drawn at, so one style can be a poster and a footnote. */
    val scale: Float = 1f,
    /** A filled box behind the header, for a theme whose header is a surface and not a line. */
    val plate: String = PLATE_NONE,
    val showDate: Boolean = true,
    /** Where the header sits. */
    val align: String = "start",
    /** A hairline rule under the header, the way a panel is ruled off from its content. */
    val rule: Boolean = false,
) {
    companion object {
        /**
         * The header, as one of seven drawn things rather than one typeface at seven sizes.
         *
         * `large`, `compact`, `mono` and `panel` set the time in the theme's own face. `bitmap`
         * draws it as block digits, `ascii` draws it in characters, and `hairline` draws it as
         * thin seven-segment strokes: three different clocks, not one font swapped in.
         */
        /**
         * `segments` is the terminal display: seven bars per digit, drawn, no font. `ascii` is the
         * name it had while it was a character table; it is still read so a theme written against
         * that build still applies, and it draws the same bars.
         */
        val STYLES = setOf(
            "large", "compact", "mono", "panel", "bitmap", "segments", "ascii", "hairline",
        )
        val ALIGNS = setOf("start", "center", "end")
        const val PLACEMENT_TOP = "top"
        const val PLACEMENT_BOTTOM = "bottom"
        const val PLACEMENT_NONE = "none"
        val PLACEMENTS = setOf(PLACEMENT_TOP, PLACEMENT_BOTTOM, PLACEMENT_NONE)
        const val PLATE_NONE = "none"
        const val PLATE_SURFACE = "surface"
        const val PLATE_INK = "ink"
        val PLATES = setOf(PLATE_NONE, PLATE_SURFACE, PLATE_INK)
    }
}

/** How app names are set: the theme's shadow, plate and alignment for the label itself. */
data class LabelStyle(
    /** False draws the icons with no names at all, which is a different home screen. */
    val show: Boolean = true,
    val shadow: Boolean = true,
    val plate: String = PLATE_NONE,
    val align: String = "center",
    /**
     * The name's own colour, when the theme's ink is the wrong one for its ground. Windows XP is
     * the case that asked for it: a white name on the teal desktop, where the theme's ink is the
     * near-black that its panels need. Null means the theme's ink, which is every other set.
     */
    val color: String? = null,
) {
    companion object {
        const val PLATE_NONE = "none"
        const val PLATE_INK = "ink"
        const val PLATE_SURFACE = "surface"

        /**
         * A plate whose colour comes from the wallpaper behind it rather than from the palette: the
         * glass material's own tint, darkened until white on it clears a contrast floor. A name on
         * a photograph is illegible over its brightest part, and a plate that is the same colour as
         * the photograph is not a plate.
         */
        const val PLATE_TINT = "tint"
        val PLATES = setOf(PLATE_NONE, PLATE_INK, PLATE_SURFACE, PLATE_TINT)
        val ALIGNS = setOf("center", "start")
    }
}

/** The home screen's structure: a grid of icons, or the instrument panel. */
data class HomeStyle(val layout: String = LAYOUT_GRID) {
    companion object {
        const val LAYOUT_GRID = "grid"
        const val LAYOUT_PANEL = "panel"
        val LAYOUTS = setOf(LAYOUT_GRID, LAYOUT_PANEL)
    }
}

/**
 * The glass a theme is made of, in the terms the renderer reads.
 *
 * The optics are not here: they are LiquidDroid's vendored Compose path, which records a source
 * layer, runs a lens over a blurred sample of it and lays a shine on top. A theme says whether it
 * is glass and how much blur and colour the panes take; it cannot describe the lens, because the
 * lens is not the theme's.
 */
data class GlassStyle(
    /** False for every theme that is not glass. Nothing is drawn for it then. */
    val enabled: Boolean = false,
    /** How much of the sample under a pane is blurred before the lens reads it. */
    val blurDp: Float = 18f,
    /** Laid over the pane, in #AARRGGBB: the body of the glass, not the optics. */
    val tint: String = "#26FFFFFF",
    /** Drawn where a pane has nothing to sample, and on every device below API 33. */
    val fallback: String = "#CC101014",
) {
    /** True when there is a material to draw at all. */
    fun draws(): Boolean = enabled
}

/** The band at the bottom of the screen: nothing, a rule, or the launcher's own status line. */
/**
 * A theme's footer setting, kept so a saved theme's JSON still parses. Nothing draws it: the home
 * screen has no footer band in any theme, and the grid runs to the bottom of the screen. This is a
 * standing rule, not a default, so a theme that asks for a band gets nothing rather than a band.
 */
data class FooterStyle(val style: String = STYLE_NONE) {
    companion object {
        const val STYLE_NONE = "none"
        const val STYLE_RULE = "rule"
        const val STYLE_STATUS = "status"
        val STYLES = setOf(STYLE_NONE, STYLE_RULE, STYLE_STATUS)
    }
}

/**
 * The texture printed behind everything.
 *
 * A flat fill is the look of a web page; a launcher's ground has a surface. Each style is drawn,
 * not an image: dots for ruled paper, grid for graph paper, scanlines for a CRT, checker for a
 * chequerboard, all at the theme's own cell size and strength.
 */
data class TextureStyle(
    val style: String = STYLE_NONE,
    val alpha: Float = 0.09f,
    val scaleDp: Float = 8f,
) {
    companion object {
        const val STYLE_NONE = "none"
        const val STYLE_DOTS = "dots"
        const val STYLE_GRID = "grid"
        const val STYLE_SCANLINES = "scanlines"
        const val STYLE_CHECKER = "checker"

        /**
         * The paper's own grain: a deterministic speckle, denser than the dot screen and uneven,
         * which is what the references' paper carries under everything it prints.
         */
        const val STYLE_SPECKLE = "speckle"
        val STYLES = setOf(
            STYLE_NONE, STYLE_DOTS, STYLE_GRID, STYLE_SCANLINES, STYLE_CHECKER, STYLE_SPECKLE,
        )
    }
}

/** The radii and the scrim colour every surface in the app is built from. */
data class SurfaceStyle(
    val cornerRadiusDp: Float = 16f,
    /** The colour the wallpaper is darkened with: black for a photo, ink for a printed panel. */
    val scrimColor: Color = Color(0xFF000000),
)

data class WidgetStyle(val cornerRadiusDp: Float = 0f, val showStackDots: Boolean = true)

data class WallpaperStyle(
    val blur: Boolean = true,
    /** Paint the theme's own background instead of the system wallpaper. */
    val solid: Boolean = false,
    val scrim: Float = 0.35f,
)

/**
 * How the launcher moves.
 *
 * Four profiles, each a complete set of numbers rather than one dial: `crisp` is fast and firm,
 * `soft` is slower with a gentle press, `springy` overshoots on release, and `still` removes
 * movement altogether while keeping the fades that make a screen change comprehensible.
 */
data class MotionStyle(val profile: String = PROFILE_CRISP, val pressScale: Float = 0.94f) {
    companion object {
        const val PROFILE_CRISP = "crisp"
        const val PROFILE_SOFT = "soft"
        const val PROFILE_SPRINGY = "springy"
        const val PROFILE_STILL = "still"
        val PROFILES = setOf(PROFILE_CRISP, PROFILE_SOFT, PROFILE_SPRINGY, PROFILE_STILL)
    }
}

/** The type ramp out of JSON: a size in sp per role, clamped to what a phone can show. */
private fun rampOf(json: JSONObject?, fallback: Map<String, Float>): Map<String, Float> {
    if (json == null) return fallback
    val out = LinkedHashMap<String, Float>(fallback)
    json.keys().forEach { role ->
        if (role !in TypeStyle.RAMP_ROLES) return@forEach
        val value = json.optDouble(role)
        if (!value.isNaN() && !value.isInfinite()) out[role] = value.toFloat().coerceIn(8f, 160f)
    }
    return out
}

/** An enum field, or the fallback when the key is missing or names something this build lacks. */
private fun JSONObject?.enumOr(key: String, allowed: Set<String>, fallback: String): String =
    this?.optString(key)?.takeIf { it in allowed } ?: fallback

/** An int field, or the fallback when the key is missing or not a number. */
private fun JSONObject?.intOr(key: String, fallback: Int): Int {
    if (this == null || !has(key)) return fallback
    return optInt(key, fallback)
}

/**
 * A float that falls back when the key is missing or not a number.
 *
 * `JSONObject.optDouble(key)` returns NaN for a missing key, not null, so a themeset that leaves
 * a number out would otherwise carry NaN into the model and fail to be written back out.
 */
private fun JSONObject?.floatOr(key: String, fallback: Float): Float {
    if (this == null || !has(key)) return fallback
    val value = optDouble(key)
    return if (value.isNaN() || value.isInfinite()) fallback else value.toFloat()
}

/** A float that stays absent when the key is missing, for a field whose absence means something. */
private fun JSONObject?.floatOrNull(key: String): Float? {
    if (this == null || !has(key)) return null
    val value = optDouble(key)
    return if (value.isNaN() || value.isInfinite()) null else value.toFloat()
}

/** A colour that falls back to the one in force when the key is missing or unreadable. */
private fun JSONObject?.colorOr(key: String, fallback: Color): Color {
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

/** One palette out of JSON, with every field falling back to the one already in force. */
private fun paletteOf(json: JSONObject?, fallback: Palette): Palette = Palette(
    mode = json?.optString("mode")?.takeIf { it == "dynamic" || it == "static" }
        ?: fallback.mode,
    background = json.colorOr("background", fallback.background),
    surface = json.colorOr("surface", fallback.surface),
    onSurface = json.colorOr("onSurface", fallback.onSurface),
    primary = json.colorOr("primary", fallback.primary),
    onPrimary = json.colorOr("onPrimary", fallback.onPrimary),
    secondary = json.colorOr("secondary", fallback.secondary),
    tertiary = json.colorOr("tertiary", fallback.tertiary),
)

private fun Color.toHex(): String = "#%08X".format(toArgb())

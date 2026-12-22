package app.uncomplace.data

/**
 * The ring's form, as data.
 *
 * A theme that only changes colours is a paint job: ten themes with one layout is ten paint jobs,
 * and this file exists so that a theme can change what the ring *is* — how thick its band is,
 * whether its slices touch, whether a slice carries a tile, whether the middle is filled or cut
 * out, whether there is an edge or an ink outline, and how the label is set.
 *
 * Every field here is read once at composition and turned into numbers the canvas draws with, so a
 * theme costs nothing per frame. The default form is the ring as it has always been drawn: a
 * [OneHandedRingTheme.EXPRESSIVE] setup renders exactly what shipped before this file existed,
 * which is what keeps every saved setup looking the same.
 *
 * The colour styles are [OneHandedTheme] and are untouched; this is the other axis, the form.
 */

/** How a slice ends: square where it meets its gap, or rounded. */
enum class OneHandedCap(val id: String) { BUTT("butt"), ROUND("round") }

/** What a slice carries: a round tile behind its glyph, or the glyph on the band itself. */
enum class OneHandedTile(val id: String) { CIRCLE("circle"), NONE("none") }

/** The middle of the ring: a filled disc with the label on it, or a cut-out the wallpaper shows through. */
enum class OneHandedHole(val id: String) { FILLED("filled"), CUT("cut") }

/** The ring's edge: none, or a hairline drawn along the band's outer and inner rims. */
enum class OneHandedEdge(val id: String) { NONE("none"), HAIRLINE("hairline") }

/**
 * Whether each wedge is outlined in ink, which is what makes a ring read as printed line art
 * rather than as filled buttons. The outline follows the wedge's curved edges; its radial ends are
 * the gap between wedges, which is why an outlined theme keeps a visible gap.
 */
enum class OneHandedOutline(val id: String) { NONE("none"), INK("ink") }

/**
 * The ring themes this ships.
 *
 * Expressive is the ring as it has always been drawn. Monolith, Glass and Retro were built from
 * the vendor's own listing screenshots, as our own versions of the same ideas rather than pixel
 * matches. Noir and Dot appear in none of the eight screenshots, only in the vendor's copy, so their
 * forms come from what those words name and from the modal each one already paints in
 * [app.uncomplace.ui.components.ControlLanguage]: Noir's hard bands, Dot's halftone screen.
 */
enum class OneHandedRingTheme(val id: String, val label: String) {
    EXPRESSIVE("expressive", "Expressive"),
    GLASS("glass", "Glass"),
    MONOLITH("monolith", "Monolith"),
    RETRO("retro", "Retro"),
    NOIR("noir", "Noir"),
    DOT("dot", "Dot"),
    ;

    companion object {
        fun fromId(id: String?): OneHandedRingTheme =
            entries.firstOrNull { it.id == id } ?: EXPRESSIVE
    }
}

/** Everything a theme may change about the ring's form. The defaults are the shipped ring. */
data class OneHandedRingForm(
    /** Multiplies the setup's own gap, so a theme can fuse the slices without erasing the setting. */
    val gapScale: Float = 1f,
    /**
     * Multiplies the hole's radius. Below 1 the band gets thicker by closing in on the middle,
     * which is the only way to thicken a band whose outer edge is fixed by the ring's own size;
     * the middle stays exactly as wide as this says, so a cut-out middle is still a cut-out.
     */
    val holeScale: Float = 1f,
    val cap: OneHandedCap = OneHandedCap.BUTT,
    val tile: OneHandedTile = OneHandedTile.CIRCLE,
    /** A tile's diameter as a fraction of the band, when there is one. */
    val tileScale: Float = 0.62f,
    val hole: OneHandedHole = OneHandedHole.FILLED,
    /**
     * How much of the band's inner radius the middle disc takes, as a radius. The shipped ring's
     * middle is a disc floating inside the band with a sliver of wallpaper between them, which is
     * 0.5. A theme that says its middle is one piece with its band, a stone or a sheet or a pane,
     * sets 1 and the disc meets the band's inner rim.
     */
    val holeDiscScale: Float = 0.5f,
    val edge: OneHandedEdge = OneHandedEdge.NONE,
    val outline: OneHandedOutline = OneHandedOutline.NONE,
    val outlineWidthDp: Float = 1.5f,
    /** The hole's label: its weight, its case, its tracking and its size. */
    val labelBold: Boolean = false,
    val labelCaps: Boolean = false,
    val labelTrackingSp: Float = 0f,
    val labelSizeSp: Float = 10f,
) {

    /**
     * Whether this form changes the drawing, not only the palette. The test uses it to hold every
     * theme to "a form, not a paint job": a theme has to move at least two of these to count.
     */
    fun differencesFrom(other: OneHandedRingForm): List<String> = buildList {
        if (gapScale != other.gapScale) add("gap")
        if (holeScale != other.holeScale) add("band")
        if (cap != other.cap) add("cap")
        if (tile != other.tile) add("tile")
        if (tile != OneHandedTile.NONE && tileScale != other.tileScale) add("tile size")
        if (hole != other.hole) add("hole")
        if (holeDiscScale != other.holeDiscScale) add("hole disc")
        if (edge != other.edge) add("edge")
        if (outline != other.outline) add("outline")
        if (labelBold != other.labelBold) add("label weight")
        if (labelCaps != other.labelCaps) add("label case")
        if (labelTrackingSp != other.labelTrackingSp) add("label tracking")
        if (labelSizeSp != other.labelSizeSp) add("label size")
    }

    /** The label as it should be drawn, so the canvas does not carry the theme's opinions. */
    fun label(text: String): String = if (labelCaps) text.uppercase() else text
}

object OneHandedForms {

    /** The ring as it shipped: nothing changed. */
    val expressive = OneHandedRingForm()

    /**
     * Glass. The wedges are translucent and take the wallpaper's colour, so the ring reads as a
     * pane laid over the screen rather than as a disc on it. There are no tiles, because a tile
     * behind a glyph is opaque and would punch a hole in the pane; the glyphs sit on the glass.
     * A hairline along both rims is what makes it read as glass rather than as fog, and the ends
     * are rounded, which is the shape a pane cut from a sheet has.
     */
    val glass = OneHandedRingForm(
        cap = OneHandedCap.ROUND,
        holeDiscScale = 1f,
        tile = OneHandedTile.NONE,
        edge = OneHandedEdge.HAIRLINE,
        labelTrackingSp = 0.02f,
        labelSizeSp = 9.5f,
    )

    /**
     * Monolith. One stone: the gaps close and the middle is filled with the same colour as the
     * band, so the ring is a single disc rather than a ring with a hole in it. The tiles go,
     * because a tile on a stone is a button again; the glyphs are carved into the mass instead. A
     * hairline along both rims keeps the stone from looking like a hole in the wallpaper, and the
     * label is set heavy and in caps, because a monolith does not whisper.
     *
     * The middle is filled rather than cut out on purpose. A cut-out middle was the first version
     * and it failed the only test that matters: the label sat in the hole, the hole showed the
     * wallpaper, and dark ink on a dark wallpaper is not a label. The stone carries its own ink.
     */
    val monolith = OneHandedRingForm(
        gapScale = 0f,
        tile = OneHandedTile.NONE,
        holeDiscScale = 1f,
        edge = OneHandedEdge.HAIRLINE,
        labelBold = true,
        labelCaps = true,
        labelTrackingSp = 0.12f,
        labelSizeSp = 11f,
    )

    /**
     * Retro. Every wedge is outlined in ink on a paper ground, so the ring is printed rather than
     * filled: the line is the design, not the fill. The gap grows a little so the ink at each end
     * of a wedge has somewhere to sit, the ends are cut square like a printed rule, and the label
     * is heavy and in caps like a label on a form.
     */
    val retro = OneHandedRingForm(
        gapScale = 1.3f,
        holeScale = 0.92f,
        holeDiscScale = 1f,
        tile = OneHandedTile.NONE,
        outline = OneHandedOutline.INK,
        outlineWidthDp = 1.6f,
        labelBold = true,
        labelCaps = true,
        labelTrackingSp = 0.06f,
        labelSizeSp = 10.5f,
    )

    /**
     * Noir. Black and white, hard edges, one line of light: the band is heavy, the gaps between
     * wedges are a thin shadow rather than a space, the glyphs sit on the band with no tile behind
     * them, and a hairline along the rims is the only light in the picture. The label is set wide
     * and in caps, the way a title card is set.
     */
    val noir = OneHandedRingForm(
        gapScale = 0.55f,
        holeScale = 0.9f,
        holeDiscScale = 1f,
        tile = OneHandedTile.NONE,
        edge = OneHandedEdge.HAIRLINE,
        labelBold = true,
        labelCaps = true,
        labelTrackingSp = 0.18f,
        labelSizeSp = 10.5f,
    )

    /**
     * Dot. Print: every glyph sits on a dot, which is the halftone screen the modal paints, so the
     * tile is kept and grown until it reads as a dot rather than as a button. The ends are round
     * because a dot has no corner, the gap opens a little so the dots stay separate, and the label
     * is set in caps with room between the letters.
     */
    val dot = OneHandedRingForm(
        gapScale = 1.6f,
        cap = OneHandedCap.ROUND,
        tile = OneHandedTile.CIRCLE,
        tileScale = 0.8f,
        holeDiscScale = 1f,
        labelBold = true,
        labelCaps = true,
        labelTrackingSp = 0.1f,
        labelSizeSp = 9.5f,
    )

    fun of(theme: OneHandedRingTheme): OneHandedRingForm = when (theme) {
        OneHandedRingTheme.EXPRESSIVE -> expressive
        OneHandedRingTheme.GLASS -> glass
        OneHandedRingTheme.MONOLITH -> monolith
        OneHandedRingTheme.RETRO -> retro
        OneHandedRingTheme.NOIR -> noir
        OneHandedRingTheme.DOT -> dot
    }
}

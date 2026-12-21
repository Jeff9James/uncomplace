package app.uncomplace.capsule

import android.content.Context
import android.provider.Settings
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * The capsule's look: how it is laid out (row H2), how it moves (row H3), how it buzzes (row H5)
 * and whether the mirror is available (row H6).
 *
 * It is a separate store from [CapsuleSettings] on purpose. [CapsuleSettings] is the capsule's
 * wiring, shape and gestures, which other work is also changing; this file is the layer a person
 * tunes afterwards, so the two do not edit the same lines. Both are read by the overlay and by
 * the settings page, so a change reaches the pill without a restart.
 *
 * Every value here is a real number a composable reads. Nothing in this file is a label for a
 * feature that does nothing: `CapsuleLookTest` checks the layout round-trip and the defaults.
 */
class CapsuleLookSettings(context: Context) {

    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    // ---- Motion (A10, H3) ----------------------------------------------------------------

    /** Whether the card animates at all. Off means it appears and disappears with no transition. */
    var animationsOn by mutableStateOf(prefs.getBoolean(KEY_ANIMATIONS, true))
        private set

    /** The preset the card opens with. */
    var entry by mutableStateOf(CapsuleAnimations.byId(prefs.getString(KEY_ENTRY, null)))
        private set

    /** The preset the card closes with. */
    var exit by mutableStateOf(CapsuleAnimations.byId(prefs.getString(KEY_EXIT, null)))
        private set

    /** The preset a new activity arrives with when one replaces another in an open card. */
    var event by mutableStateOf(CapsuleAnimations.byId(prefs.getString(KEY_EVENT, null)))
        private set

    var motionStyle by mutableStateOf(
        CapsuleMotionStyle.fromId(prefs.getString(KEY_STYLE, null)),
    )
        private set

    /** 50 to 200. Multiplies every duration, so one slider covers "faster" and "slower". */
    var speedPercent by mutableIntStateOf(prefs.getInt(KEY_SPEED, 100))
        private set

    /** When on, the phone's own reduced-motion setting wins and only fades are used. */
    var followReducedMotion by mutableStateOf(prefs.getBoolean(KEY_REDUCED, true))
        private set

    /** Every duration the capsule will actually use, after the style and the speed slider. */
    fun effectiveDurationMs(): Int = (motionStyle.durationMs * speedPercent / 100f).toInt()

    fun updateAnimationsOn(value: Boolean) = persistBoolean(KEY_ANIMATIONS, value) { animationsOn = it }

    fun updateEntry(value: CapsuleAnimation) = persistString(KEY_ENTRY, value.id) { entry = value }

    fun updateExit(value: CapsuleAnimation) = persistString(KEY_EXIT, value.id) { exit = value }

    fun updateEvent(value: CapsuleAnimation) = persistString(KEY_EVENT, value.id) { event = value }

    fun updateMotionStyle(value: CapsuleMotionStyle) =
        persistString(KEY_STYLE, value.id) { motionStyle = value }

    fun updateSpeedPercent(value: Int) {
        speedPercent = value.coerceIn(MIN_SPEED, MAX_SPEED)
        prefs.edit().putInt(KEY_SPEED, speedPercent).apply()
    }

    fun updateFollowReducedMotion(value: Boolean) =
        persistBoolean(KEY_REDUCED, value) { followReducedMotion = it }

    // ---- Layout (H2) ---------------------------------------------------------------------

    /** Corners, or the shape's own answer when [CapsuleCorners.Shape] is chosen. */
    var corners by mutableStateOf(CapsuleCorners.fromId(prefs.getString(KEY_CORNERS, null)))
        private set

    /** Room inside the pill, in dp. Zero is a pill whose text touches its ends. */
    var innerPaddingDp by mutableIntStateOf(prefs.getInt(KEY_PADDING, DEFAULT_PADDING_DP))
        private set

    /** How much room the card gives its content. */
    var density by mutableStateOf(CapsuleDensity.fromId(prefs.getString(KEY_DENSITY, null)))
        private set

    /** What the capsule is drawn on. */
    var ground by mutableStateOf(CapsuleGround.fromId(prefs.getString(KEY_GROUND, null)))
        private set

    /**
     * The pill's and the card's own fill, as `#RRGGBB`, or null for the theme's surface.
     *
     * This is the colour row H2 was missing: the ground says what kind of fill it is (surface,
     * tinted, translucent, outline) and this says what colour that fill is. An outline has no fill,
     * so it ignores this.
     */
    var fillHex by mutableStateOf(CapsuleFill.normalise(prefs.getString(KEY_FILL, null)))
        private set

    /** 40 to 100. Applies to the translucent and tinted grounds, and to nothing else. */
    var opacityPercent by mutableIntStateOf(prefs.getInt(KEY_OPACITY, 100))
        private set

    /** Which way the card opens. Down unless someone says otherwise. */
    var opening by mutableStateOf(CapsuleOpening.fromId(prefs.getString(KEY_OPENING, null)))
        private set

    /** How wide the card is. */
    var cardWidth by mutableStateOf(CapsuleCardWidth.fromId(prefs.getString(KEY_CARD_WIDTH, null)))
        private set

    /** What the capsule does when the screen is landscape (row A8). */
    var landscape by mutableStateOf(CapsuleLandscapeMode.fromId(prefs.getString(KEY_LANDSCAPE, null)))
        private set

    /** Layouts a person saved, newest first. Built-in presets are not stored: they are code. */
    var presets by mutableStateOf(CapsulePresets.decode(prefs.getString(KEY_PRESETS, null)))
        private set

    fun currentLayout(): CapsuleLayout = CapsuleLayout(
        corners = corners,
        innerPaddingDp = innerPaddingDp,
        density = density,
        ground = ground,
        opacityPercent = opacityPercent,
        fillHex = fillHex,
        opening = opening,
        cardWidth = cardWidth,
        landscape = landscape,
    )

    fun applyLayout(layout: CapsuleLayout) {
        corners = layout.corners
        innerPaddingDp = layout.innerPaddingDp.coerceIn(MIN_PADDING_DP, MAX_PADDING_DP)
        density = layout.density
        ground = layout.ground
        opacityPercent = layout.opacityPercent.coerceIn(MIN_OPACITY, MAX_OPACITY)
        fillHex = CapsuleFill.normalise(layout.fillHex)
        opening = layout.opening
        cardWidth = layout.cardWidth
        landscape = layout.landscape
        prefs.edit()
            .putString(KEY_CORNERS, corners.id)
            .putInt(KEY_PADDING, innerPaddingDp)
            .putString(KEY_DENSITY, density.id)
            .putString(KEY_GROUND, ground.id)
            .putInt(KEY_OPACITY, opacityPercent)
            .putString(KEY_OPENING, opening.id)
            .putString(KEY_CARD_WIDTH, cardWidth.id)
            .putString(KEY_LANDSCAPE, landscape.id)
            .apply()
        prefs.edit().apply {
            if (fillHex == null) remove(KEY_FILL) else putString(KEY_FILL, fillHex)
        }.apply()
    }

    fun updateCorners(value: CapsuleCorners) = persistString(KEY_CORNERS, value.id) { corners = value }

    fun updateInnerPaddingDp(value: Int) {
        innerPaddingDp = value.coerceIn(MIN_PADDING_DP, MAX_PADDING_DP)
        prefs.edit().putInt(KEY_PADDING, innerPaddingDp).apply()
    }

    fun updateDensity(value: CapsuleDensity) = persistString(KEY_DENSITY, value.id) { density = value }

    fun updateGround(value: CapsuleGround) = persistString(KEY_GROUND, value.id) { ground = value }

    /** Set the fill, or clear it back to the theme with null. Anything unreadable is ignored. */
    fun updateFill(hex: String?) {
        val clean = CapsuleFill.normalise(hex)
        fillHex = clean
        prefs.edit().apply {
            if (clean == null) remove(KEY_FILL) else putString(KEY_FILL, clean)
        }.apply()
    }

    fun updateOpacityPercent(value: Int) {
        opacityPercent = value.coerceIn(MIN_OPACITY, MAX_OPACITY)
        prefs.edit().putInt(KEY_OPACITY, opacityPercent).apply()
    }

    fun updateOpening(value: CapsuleOpening) =
        persistString(KEY_OPENING, value.id) { opening = value }

    fun updateCardWidth(value: CapsuleCardWidth) =
        persistString(KEY_CARD_WIDTH, value.id) { cardWidth = value }

    fun updateLandscape(value: CapsuleLandscapeMode) =
        persistString(KEY_LANDSCAPE, value.id) { landscape = value }

    /** Save the layout as it stands now under [name], replacing a preset with the same name. */
    fun savePreset(name: String) {
        val clean = CapsulePresets.cleanName(name)
        if (clean.isEmpty()) return
        val next = listOf(clean to currentLayout()) + presets.filterNot { it.first == clean }
        presets = next.take(MAX_PRESETS)
        prefs.edit().putString(KEY_PRESETS, CapsulePresets.encode(presets)).apply()
    }

    fun deletePreset(name: String) {
        presets = presets.filterNot { it.first == name }
        prefs.edit().putString(KEY_PRESETS, CapsulePresets.encode(presets)).apply()
    }

    // ---- Haptics (H5) --------------------------------------------------------------------

    /** Whether a gesture, an opening or an action buzzes. */
    var hapticsOn by mutableStateOf(prefs.getBoolean(KEY_HAPTICS, true))
        private set

    var hapticStrength by mutableStateOf(
        CapsuleHapticStrength.fromId(prefs.getString(KEY_HAPTIC_STRENGTH, null)),
    )
        private set

    /** A tap on the pill. */
    var hapticOnTap by mutableStateOf(prefs.getBoolean(KEY_HAPTIC_TAP, true))
        private set

    /** The card opening or closing. */
    var hapticOnOpen by mutableStateOf(prefs.getBoolean(KEY_HAPTIC_OPEN, true))
        private set

    /** An action that ran (or was refused for a missing grant). */
    var hapticOnAction by mutableStateOf(prefs.getBoolean(KEY_HAPTIC_ACTION, true))
        private set

    fun updateHapticsOn(value: Boolean) = persistBoolean(KEY_HAPTICS, value) { hapticsOn = it }

    fun updateHapticStrength(value: CapsuleHapticStrength) =
        persistString(KEY_HAPTIC_STRENGTH, value.id) { hapticStrength = value }

    fun updateHapticOnTap(value: Boolean) = persistBoolean(KEY_HAPTIC_TAP, value) { hapticOnTap = it }

    fun updateHapticOnOpen(value: Boolean) = persistBoolean(KEY_HAPTIC_OPEN, value) { hapticOnOpen = it }

    fun updateHapticOnAction(value: Boolean) =
        persistBoolean(KEY_HAPTIC_ACTION, value) { hapticOnAction = it }

    /** Whether [event] should buzz, given the three switches and the master switch. */
    fun buzzes(event: CapsuleHapticEvent): Boolean {
        if (!hapticsOn) return false
        return when (event) {
            CapsuleHapticEvent.Tap -> hapticOnTap
            CapsuleHapticEvent.Open, CapsuleHapticEvent.Close -> hapticOnOpen
            CapsuleHapticEvent.Action -> hapticOnAction
        }
    }

    // ---- Quick Notch Mirror (H6) ---------------------------------------------------------

    /** Whether the mirror action is offered. Off by default: a camera that opens unasked is wrong. */
    var mirrorEnabled by mutableStateOf(prefs.getBoolean(KEY_MIRROR, false))
        private set

    /** How long the mirror stays open before it closes itself, in seconds. */
    var mirrorSeconds by mutableIntStateOf(prefs.getInt(KEY_MIRROR_SECONDS, DEFAULT_MIRROR_SECONDS))
        private set

    fun updateMirrorEnabled(value: Boolean) = persistBoolean(KEY_MIRROR, value) { mirrorEnabled = it }

    fun updateMirrorSeconds(value: Int) {
        mirrorSeconds = value.coerceIn(MIN_MIRROR_SECONDS, MAX_MIRROR_SECONDS)
        prefs.edit().putInt(KEY_MIRROR_SECONDS, mirrorSeconds).apply()
    }

    // ---- Plumbing ------------------------------------------------------------------------

    private fun persistBoolean(key: String, value: Boolean, apply: (Boolean) -> Unit) {
        apply(value)
        prefs.edit().putBoolean(key, value).apply()
    }

    private fun persistString(key: String, value: String, apply: (String) -> Unit) {
        apply(value)
        prefs.edit().putString(key, value).apply()
    }

    companion object {
        const val MIN_SPEED = 50
        const val MAX_SPEED = 200
        const val MIN_PADDING_DP = 0
        const val MAX_PADDING_DP = 24
        const val DEFAULT_PADDING_DP = 10
        const val MIN_OPACITY = 40
        const val MAX_OPACITY = 100
        const val MAX_PRESETS = 8
        const val DEFAULT_MIRROR_SECONDS = 12
        const val MIN_MIRROR_SECONDS = 5
        const val MAX_MIRROR_SECONDS = 60

        private const val PREFS = "uncomplace.capsule.look"
        private const val KEY_ANIMATIONS = "animationsOn"
        private const val KEY_ENTRY = "entry"
        private const val KEY_EXIT = "exit"
        private const val KEY_EVENT = "event"
        private const val KEY_STYLE = "motionStyle"
        private const val KEY_SPEED = "speed"
        private const val KEY_REDUCED = "followReducedMotion"
        private const val KEY_CORNERS = "corners"
        private const val KEY_PADDING = "padding"
        private const val KEY_DENSITY = "density"
        private const val KEY_GROUND = "ground"
        private const val KEY_OPACITY = "opacity"
        private const val KEY_FILL = "fill"
        private const val KEY_CARD_WIDTH = "cardWidth"
        private const val KEY_OPENING = "opening"
        private const val KEY_LANDSCAPE = "landscape"
        private const val KEY_PRESETS = "presets"
        private const val KEY_HAPTICS = "hapticsOn"
        private const val KEY_HAPTIC_STRENGTH = "hapticStrength"
        private const val KEY_HAPTIC_TAP = "hapticTap"
        private const val KEY_HAPTIC_OPEN = "hapticOpen"
        private const val KEY_HAPTIC_ACTION = "hapticAction"
        private const val KEY_MIRROR = "mirror"
        private const val KEY_MIRROR_SECONDS = "mirrorSeconds"
    }
}

/** Corners of the capsule, or the shape's own answer. */
enum class CapsuleCorners(val id: String, val label: String, val fraction: Float?) {
    Shape("shape", "Follow the shape", null),
    Sharp("sharp", "Sharp", 0f),
    Soft("soft", "Soft", 0.24f),
    Round("round", "Round", 0.42f),
    Full("full", "Fully round", 0.5f),
    ;

    companion object {
        fun fromId(id: String?): CapsuleCorners = entries.firstOrNull { it.id == id } ?: Shape
    }
}

/** What the capsule is drawn on. [Outline] draws a hairline instead of a fill. */
enum class CapsuleGround(val id: String, val label: String) {
    Surface("surface", "Surface"),
    Tinted("tinted", "Tinted"),
    Translucent("translucent", "Translucent"),
    Outline("outline", "Outline"),
    ;

    companion object {
        fun fromId(id: String?): CapsuleGround = entries.firstOrNull { it.id == id } ?: Surface
    }
}

/** How much room the card gives its content. [scale] multiplies the card's own padding. */
enum class CapsuleDensity(val id: String, val label: String, val scale: Float) {
    Compact("compact", "Compact", 0.75f),
    Comfy("comfy", "Comfy", 1f),
    Roomy("roomy", "Roomy", 1.35f),
    ;

    companion object {
        fun fromId(id: String?): CapsuleDensity = entries.firstOrNull { it.id == id } ?: Comfy
    }
}

/**
 * Which way the card opens out of the pill.
 *
 * The overlay window is a wrap-content window anchored under the cutout, so on its own it can only
 * grow downward. [Up] is built by moving the window itself: the card measures itself, the overlay
 * tells the service how far to rise, and the service offsets the window's y by that much. When
 * there is not room above the pill the card opens downward instead, because a card drawn off the
 * top of the screen is worse than a card in the wrong direction; [opensUpward] is that decision,
 * and the overlay logs it so a setting that could not be honoured is visible rather than silent.
 */
enum class CapsuleOpening(val id: String, val label: String) {
    Down("down", "Down"),
    Up("up", "Up"),
    ;

    companion object {
        fun fromId(id: String?): CapsuleOpening = entries.firstOrNull { it.id == id } ?: Down

        /**
         * Whether the card opens above the pill: only when that was asked for, the card has a
         * height to move by, and the room above the pill is at least that height.
         */
        fun opensUpward(
            requested: CapsuleOpening,
            riseRoomPx: Int,
            cardHeightPx: Int,
        ): Boolean = requested == Up && cardHeightPx > 0 && riseRoomPx >= cardHeightPx
    }
}

/**
 * How wide the card is.
 *
 * This was going to be "which way the card opens", and it is not, because it cannot honestly be:
 * the overlay window is a wrap-content window anchored under the cutout, so it grows downward
 * only. An "up" setting would be a setting that changes nothing. Width is the control a person
 * actually reaches for on a card that is either too cramped or too wide for the thing it shows.
 */
enum class CapsuleCardWidth(val id: String, val label: String, val dp: Float) {
    Narrow("narrow", "Narrow", 300f),
    Standard("standard", "Standard", 344f),
    Wide("wide", "Wide", 400f),
    ;

    companion object {
        fun fromId(id: String?): CapsuleCardWidth =
            entries.firstOrNull { it.id == id } ?: Standard
    }
}

/**
 * What the capsule does when the screen turns (row A8).
 *
 * [Edge] is the designed landscape layout: the pill moves to the cutout's new place on the short
 * edge, the card opens beside it in two columns, and neither is allowed past the screen. [Top]
 * keeps the portrait arrangement at the top centre for anyone who prefers it, and [Off] leaves the
 * capsule where it was, which is what the old build did.
 */
enum class CapsuleLandscapeMode(val id: String, val label: String) {
    Edge("edge", "Beside the cutout"),
    Top("top", "Stay at the top"),
    Off("off", "Leave it where it is"),
    ;

    companion object {
        fun fromId(id: String?): CapsuleLandscapeMode =
            entries.firstOrNull { it.id == id } ?: Edge
    }
}

/**
 * One layout, as the numbers it is made of. Saving a preset saves this, applying one writes it
 * back through [CapsuleLookSettings.applyLayout], so a preset cannot drift from the controls.
 */
data class CapsuleLayout(
    val corners: CapsuleCorners = CapsuleCorners.Shape,
    val innerPaddingDp: Int = CapsuleLookSettings.DEFAULT_PADDING_DP,
    val density: CapsuleDensity = CapsuleDensity.Comfy,
    val ground: CapsuleGround = CapsuleGround.Surface,
    val opacityPercent: Int = 100,
    val fillHex: String? = null,
    val opening: CapsuleOpening = CapsuleOpening.Down,
    val cardWidth: CapsuleCardWidth = CapsuleCardWidth.Standard,
    val landscape: CapsuleLandscapeMode = CapsuleLandscapeMode.Edge,
) {
    /** A one-line encoding, so a preset is a string in preferences and needs no parser library. */
    fun encode(): String = listOf(
        "c=${corners.id}",
        "p=$innerPaddingDp",
        "d=${density.id}",
        "g=${ground.id}",
        "o=$opacityPercent",
        "f=${fillHex ?: "-"}",
        "u=${opening.id}",
        "w=${cardWidth.id}",
        "l=${landscape.id}",
    ).joinToString(";")

    companion object {
        fun decode(text: String?): CapsuleLayout? {
            val source = text ?: return null
            val parts = source.split(";").mapNotNull { part ->
                val split = part.split("=")
                if (split.size == 2) split[0] to split[1] else null
            }.toMap()
            if (parts.isEmpty()) return null
            return CapsuleLayout(
                corners = CapsuleCorners.fromId(parts["c"]),
                innerPaddingDp = (parts["p"]?.toIntOrNull() ?: CapsuleLookSettings.DEFAULT_PADDING_DP)
                    .coerceIn(
                        CapsuleLookSettings.MIN_PADDING_DP,
                        CapsuleLookSettings.MAX_PADDING_DP,
                    ),
                density = CapsuleDensity.fromId(parts["d"]),
                ground = CapsuleGround.fromId(parts["g"]),
                opacityPercent = (parts["o"]?.toIntOrNull() ?: 100).coerceIn(
                    CapsuleLookSettings.MIN_OPACITY,
                    CapsuleLookSettings.MAX_OPACITY,
                ),
                fillHex = CapsuleFill.normalise(parts["f"]?.takeIf { it != "-" }),
                opening = CapsuleOpening.fromId(parts["u"]),
                cardWidth = CapsuleCardWidth.fromId(parts["w"]),
                landscape = CapsuleLandscapeMode.fromId(parts["l"]),
            )
        }
    }
}

/** The layouts that ship, so "customise layouts" starts from something rather than nothing. */
object CapsuleBuiltInLayouts {

    val all: List<Pair<String, CapsuleLayout>> = listOf(
        "Notch" to CapsuleLayout(
            corners = CapsuleCorners.Sharp,
            innerPaddingDp = 8,
            density = CapsuleDensity.Comfy,
            ground = CapsuleGround.Surface,
            cardWidth = CapsuleCardWidth.Standard,
            landscape = CapsuleLandscapeMode.Edge,
        ),
        "Island" to CapsuleLayout(
            corners = CapsuleCorners.Full,
            innerPaddingDp = 12,
            density = CapsuleDensity.Roomy,
            ground = CapsuleGround.Tinted,
            opacityPercent = 92,
            cardWidth = CapsuleCardWidth.Standard,
            landscape = CapsuleLandscapeMode.Edge,
        ),
        "Bare" to CapsuleLayout(
            corners = CapsuleCorners.Shape,
            innerPaddingDp = 4,
            density = CapsuleDensity.Compact,
            ground = CapsuleGround.Outline,
            cardWidth = CapsuleCardWidth.Standard,
            landscape = CapsuleLandscapeMode.Top,
        ),
        "Glass" to CapsuleLayout(
            corners = CapsuleCorners.Round,
            innerPaddingDp = 14,
            density = CapsuleDensity.Comfy,
            ground = CapsuleGround.Translucent,
            opacityPercent = 72,
            cardWidth = CapsuleCardWidth.Standard,
            landscape = CapsuleLandscapeMode.Edge,
        ),
    )
}

/** Encoding for the saved presets, kept out of the store so it can be tested without Android. */
object CapsulePresets {

    private const val NAME_SEPARATOR = "\u001F"
    private const val ENTRY_SEPARATOR = "\u001E"
    private const val MAX_NAME = 24

    /** A name that survives the encoding: no separators, no leading or trailing space. */
    fun cleanName(name: String): String = name
        .replace(NAME_SEPARATOR, "")
        .replace(ENTRY_SEPARATOR, "")
        .trim()
        .take(MAX_NAME)

    fun encode(presets: List<Pair<String, CapsuleLayout>>): String = presets
        .filter { it.first.isNotEmpty() }
        .joinToString(ENTRY_SEPARATOR) { (name, layout) -> name + NAME_SEPARATOR + layout.encode() }

    fun decode(text: String?): List<Pair<String, CapsuleLayout>> {
        val source = text ?: return emptyList()
        if (source.isEmpty()) return emptyList()
        return source.split(ENTRY_SEPARATOR).mapNotNull { entry ->
            val split = entry.split(NAME_SEPARATOR)
            if (split.size != 2) return@mapNotNull null
            val layout = CapsuleLayout.decode(split[1]) ?: return@mapNotNull null
            cleanName(split[0]) to layout
        }.filter { it.first.isNotEmpty() }
    }
}

/**
 * The two radii and the pill's fill, as numbers. The settings page and the overlay read the same
 * two functions, so what the page previews is what the pill draws.
 */
object CapsulePaint {

    /** The pill's corner radius: the person's choice, or the shape's own answer. */
    fun pillCornerDp(corners: CapsuleCorners, shape: CapsuleShape, heightDp: Float): Float =
        when (corners) {
            CapsuleCorners.Shape -> CapsuleGeometry.collapsedCornerDp(shape, heightDp)
            CapsuleCorners.Sharp -> 0f
            CapsuleCorners.Soft -> heightDp * 0.24f
            CapsuleCorners.Round -> heightDp * 0.42f
            CapsuleCorners.Full -> heightDp / 2f
        }

    /**
     * The card's corner radius. A fraction of the card's height would make the "round" choice a
     * stadium, so the same five choices read as five radii here.
     */
    fun cardCornerDp(corners: CapsuleCorners): Float = when (corners) {
        CapsuleCorners.Shape -> CapsuleGeometry.EXPANDED_CORNER_DP
        CapsuleCorners.Sharp -> 0f
        CapsuleCorners.Soft -> 20f
        CapsuleCorners.Round -> 28f
        CapsuleCorners.Full -> 36f
    }
}

/**
 * True when the phone asks for less motion, which is the animator duration scale at zero. Read by
 * both the overlay and the settings preview, so what the page shows is what the capsule does.
 */
fun systemPrefersReducedMotion(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    ) == 0f
}.getOrDefault(false)

/**
 * The pill's fill, as a colour a person picked rather than a theme token.
 *
 * The one thing this has to get right is that the capsule stays readable: a fill is a colour the
 * theme knows nothing about, so the label's colour is chosen from the fill's own luminance instead
 * of from the theme's `onSurface`, which would be black text on a black pill.
 */
object CapsuleFill {

    /** The fills offered as swatches. Theme first, because "no fill" is a choice too. */
    val palette: List<String> = listOf(
        "#000000",
        "#1B1B1F",
        "#2E2E33",
        "#49454F",
        "#FFFFFF",
        "#E6E1E5",
        "#D0BCFF",
        "#B3261E",
        "#386A20",
        "#00639B",
    )

    /**
     * A `#RRGGBB` string, or null. Accepts a leading `#` or none, upper-cases the digits, and
     * refuses anything that is not six hex digits: a half-typed colour must not be saved as one.
     */
    fun normalise(hex: String?): String? {
        val trimmed = hex?.trim()?.removePrefix("#") ?: return null
        if (trimmed.length != 6) return null
        if (!trimmed.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
        return "#" + trimmed.uppercase()
    }

    /** The colour itself, or null when nothing valid was chosen. */
    fun color(hex: String?): Color? {
        val clean = normalise(hex) ?: return null
        val value = clean.removePrefix("#").toLongOrNull(16) ?: return null
        return Color(0xFF000000L or value)
    }

    /**
     * Black or white, whichever reads on [fill]. The threshold is the usual 0.5 of relative
     * luminance, and the result is a plain black or white rather than a tinted one, because a
     * tinted label on an arbitrary fill is how text stops being legible.
     */
    fun contentOn(fill: Color): Color = if (fill.luminance() > 0.5f) Color.Black else Color.White
}

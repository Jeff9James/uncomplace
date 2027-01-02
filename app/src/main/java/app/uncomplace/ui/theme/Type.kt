package app.uncomplace.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.sp
import app.uncomplace.R
import app.uncomplace.data.TypeStyle
import kotlin.math.min

/**
 * Allo, one variable font file, every role.
 *
 * Three axes are varied and nothing else: `opsz` from the role's own size (clamped to the
 * display master at 32), `wght` per role, and `ROND` from the themeset so the type's roundness
 * follows the icon tile geometry. Tracking is the only other thing that changes between roles.
 * There is no second family anywhere in the app.
 *
 * `ss02` is on everywhere (serifed I, tailed l, footed 1, slashed zero) and `tnum` on every
 * number so clocks and counters do not jitter as digits change.
 */
object AlloType {

    /** Alternate glyphs that make a launcher legible: serifed I, tailed l, footed 1, slashed 0. */
    const val FEATURES = "ss02, tnum"

    /** Section headers also get the case feature, which is what makes uppercase look drawn. */
    const val FEATURES_HEADER = "ss02, tnum, case"

    /** The display master. Above this size Allo stops gaining optical detail. */
    private const val OPSZ_MAX = 32f

    private const val FAMILY_NAME = "Allo Variable"

    /**
     * One font entry: the same resource every time, with the axis settings this role needs.
     * Never a second file, never a static OTF.
     */
    fun family(weight: Int, sizeSp: Float, roundness: Int): FontFamily = FontFamily(
        Font(
            resId = R.font.allo_variable,
            weight = FontWeight(weight),
            style = FontStyle.Normal,
            variationSettings = FontVariation.Settings(
                FontVariation.weight(weight),
                FontVariation.Setting("opsz", min(sizeSp, OPSZ_MAX)),
                FontVariation.Setting("ROND", roundness.toFloat()),
            ),
        ),
    )

    fun role(
        weight: Int,
        sizeSp: Float,
        roundness: Int,
        trackingEm: Float,
        features: String = FEATURES,
        lineHeightRatio: Float = 1.25f,
    ): TextStyle = TextStyle(
        fontFamily = family(weight, sizeSp, roundness),
        fontWeight = FontWeight(weight),
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * lineHeightRatio).sp,
        letterSpacing = (sizeSp * trackingEm).sp,
        fontFeatureSettings = features,
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    )

    /**
     * The role scale, mapped onto Material's slots so every component that asks the theme for a
     * text style gets Allo at the right weight, size, optical size and roundness.
     */
    fun typography(theme: ThemeDefinition, type: TypeStyle = TypeStyle()): Typography {
        // The dot-matrix face is a whole different scale, not Allo at another size.
        if (type.family == TypeStyle.FAMILY_PIXEL) return PixelType.typography(type)
        if (type.family == TypeStyle.FAMILY_MONO) return MonoType.typography(type)
        val rond = theme.roundness
        val base = Typography()
        return base.copy(
            // Widget display and the clock: 48-96 at the display master. Never below 500: thin
            // text is his most repeated complaint, and a 300 weight at 96sp is the thinnest thing
            // the app can draw.
            displayLarge = role(500, 48f, rond, trackingEm = -0.02f),
            displayMedium = role(500, 96f, rond, trackingEm = -0.025f, lineHeightRatio = 1.05f),
            displaySmall = role(500, 36f, rond, trackingEm = -0.015f),
            headlineLarge = role(500, 32f, rond, trackingEm = -0.015f),
            headlineMedium = role(400, 28f, rond, trackingEm = -0.01f),
            headlineSmall = role(400, 24f, rond, trackingEm = -0.005f),
            // Sheet title: 22 / 600.
            titleLarge = role(600, 22f, rond, trackingEm = -0.01f),
            // Search field: 18 / 450.
            titleMedium = role(450, 18f, rond, trackingEm = 0f),
            titleSmall = role(500, 14f, rond, trackingEm = 0f),
            // Drawer row: 16 / 500.
            bodyLarge = role(500, 16f, rond, trackingEm = 0f),
            bodyMedium = role(400, 14f, rond, trackingEm = 0f),
            bodySmall = role(400, 12f, rond, trackingEm = 0.005f),
            // Icon label: 12 / 500.
            // 1.45, not 1.2: Allo's natural line box is taller than a tight ratio, and a
            // two-line label that does not fit its reserved height ellipsises on line one.
            // Icon label: 13 / 550. The canon floor for a name is 14px at 500, which is this
            // size at 2px/dp, and 500 read thin in every render he looked at.
            labelLarge = role(550, 13f, rond, trackingEm = 0.01f, lineHeightRatio = 1.4f),
            // Section header: 12 / 700, uppercase, case feature.
            labelMedium = role(
                weight = 700,
                sizeSp = 12f,
                roundness = rond,
                trackingEm = 0.08f,
                features = FEATURES_HEADER,
            ),
            labelSmall = role(600, 11f, rond, trackingEm = 0.04f),
        ).adjusted(type, rond)
    }

    /**
     * The whole scale in the face, weight, tracking and size the theme asks for. Allo is the
     * launcher's own face; the dot-matrix family is for a theme that is an instrument panel
     * rather than a home screen, and it is a different face, not Allo at another size.
     */

    /**
     * The theme's type adjustments, applied to the finished scale rather than threaded through
     * every role: the weight is rebuilt into the font's own variation settings, because setting
     * `fontWeight` on a variable font without the axis is a lie the renderer does not honour.
     */
    private fun Typography.adjusted(type: TypeStyle, rond: Int): Typography {
        if (type.weightShift == 0 && type.trackingEm == 0f && type.scale == 1f) return this
        return copy(
            displayLarge = displayLarge.adjusted(type, rond),
            displayMedium = displayMedium.adjusted(type, rond),
            displaySmall = displaySmall.adjusted(type, rond),
            headlineLarge = headlineLarge.adjusted(type, rond),
            headlineMedium = headlineMedium.adjusted(type, rond),
            headlineSmall = headlineSmall.adjusted(type, rond),
            titleLarge = titleLarge.adjusted(type, rond),
            titleMedium = titleMedium.adjusted(type, rond),
            titleSmall = titleSmall.adjusted(type, rond),
            bodyLarge = bodyLarge.adjusted(type, rond),
            bodyMedium = bodyMedium.adjusted(type, rond),
            bodySmall = bodySmall.adjusted(type, rond),
            labelLarge = labelLarge.adjusted(type, rond),
            labelMedium = labelMedium.adjusted(type, rond),
            labelSmall = labelSmall.adjusted(type, rond),
        )
    }

    /** One role, resized, re-weighted and re-tracked. */
    private fun TextStyle.adjusted(type: TypeStyle, rond: Int): TextStyle {
        val size = fontSize.value * type.scale
        val weight = ((fontWeight?.weight ?: 400) + type.weightShift).coerceIn(100, 900)
        val tracking = (if (fontSize.value > 0f) letterSpacing.value / fontSize.value else 0f) +
            type.trackingEm
        return copy(
            fontFamily = family(weight, size, rond),
            fontWeight = FontWeight(weight),
            fontSize = size.sp,
            lineHeight = (lineHeight.value * type.scale).sp,
            letterSpacing = (size * tracking).sp,
        )
    }

    /** Exposed for the record in docs/TYPE-SCALE.md and for a font-scale check. */
    const val OPTICAL_SIZE_MAX = OPSZ_MAX

    /** The variable font's registered family name, as it is inside the file. */
    const val FAMILY = FAMILY_NAME
}

/**
 * Departure Mono: the pixel face, for themes that are instrument panels.
 *
 * It is drawn on a pixel grid, so the scale is smaller than Allo's at the same role and the
 * tracking is wider: a pixel face set tight closes up, and the reference this theme comes from
 * sets every label as letterspaced caps. Nothing here is synthesised bold, because a faked bold on
 * a pixel face smears the grid. It replaced Silkscreen, which had no lowercase at all: every word
 * on these pages was uppercase, which is not the same thing as a pixel face.
 */
object PixelType {

    const val FAMILY_NAME = "Departure Mono"

    /** The one face the app draws text in, so anything that needs a family takes this one. */
    val family = FontFamily(Font(R.font.departure_mono, FontWeight.Normal, FontStyle.Normal))

    private fun role(
        sizeSp: Float,
        trackingEm: Float,
        lineHeightRatio: Float = 1.2f,
        family: FontFamily = this.family,
    ) = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * lineHeightRatio).sp,
        letterSpacing = (sizeSp * trackingEm).sp,
        fontFeatureSettings = "tnum",
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    )

    fun typography(type: TypeStyle = TypeStyle()): Typography = typographyIn(family, type)

    /**
     * The same scale in another face, at the same sizes and tracking.
     *
     * The scale is tuned to a pixel grid, so a candidate face is compared on the app's own numbers
     * rather than on numbers picked to flatter it: what changes between two frames is the face.
     */
    fun typographyIn(family: FontFamily, type: TypeStyle = TypeStyle()): Typography =
        Typography().copy(
            displayLarge = role(34f, 0.02f, family = family),
            displayMedium = role(40f, 0.02f, family = family),
            displaySmall = role(26f, 0.03f, family = family),
            headlineLarge = role(24f, 0.04f, family = family),
            headlineMedium = role(20f, 0.05f, family = family),
            headlineSmall = role(18f, 0.05f, family = family),
            titleLarge = role(18f, 0.06f, family = family),
            titleMedium = role(16f, 0.08f, family = family),
            titleSmall = role(13f, 0.08f, family = family),
            bodyLarge = role(14f, 0.06f, family = family),
            bodyMedium = role(13f, 0.05f, family = family),
            bodySmall = role(11f, 0.05f, family = family),
            // App names: letterspaced caps, and a line box tall enough for two lines to clear.
            labelLarge = role(11f, 0.10f, lineHeightRatio = 1.5f, family = family),
            labelMedium = role(10f, 0.18f, family = family),
            labelSmall = role(9f, 0.14f, family = family),
        ).pixelAdjusted(type)
}

/**
 * The fixed-width face the terminal themes draw in.
 *
 * A terminal is not a launcher with a green palette: its rows, its dialogs and its labels are set
 * in a monospaced face, because a column that does not line up is not a terminal. It used to be the
 * platform's own monospace, which put a second family in the app on every phone and resolved to a
 * different face on each one. It is the shipped dot-matrix face now, the same file the pixelated
 * themes already use, so the app has one family everywhere and it looks the same on every phone.
 */
object MonoType {

    private val family = PixelType.family

    private fun role(sizeSp: Float, trackingEm: Float, lineHeightRatio: Float = 1.35f) = TextStyle(
        fontFamily = family,
        fontWeight = FontWeight.Normal,
        fontSize = sizeSp.sp,
        lineHeight = (sizeSp * lineHeightRatio).sp,
        letterSpacing = (sizeSp * trackingEm).sp,
        fontFeatureSettings = "tnum",
        lineHeightStyle = LineHeightStyle(
            alignment = LineHeightStyle.Alignment.Center,
            trim = LineHeightStyle.Trim.None,
        ),
    )

    fun typography(type: TypeStyle = TypeStyle()): Typography {
        val ramp = type.ramp
        fun size(role: String, fallback: Float): Float = (ramp[role] ?: fallback) * type.scale
        return Typography().copy(
            displayLarge = role(size("display", 48f) * 0.5f, 0f),
            displayMedium = role(size("display", 96f), 0f, lineHeightRatio = 1.1f),
            displaySmall = role(size("title", 18f) * 2f, 0.02f),
            headlineLarge = role(size("title", 18f) * 1.6f, 0.02f),
            headlineMedium = role(size("title", 18f) * 1.3f, 0.03f),
            headlineSmall = role(size("sheetTitle", 18f), 0.04f),
            titleLarge = role(size("title", 18f), 0.04f),
            titleMedium = role(size("search", 14f), 0.05f),
            titleSmall = role(size("row", 14f), 0.05f),
            bodyLarge = role(size("row", 14f), 0.04f),
            bodyMedium = role(size("body", 14f), 0.04f),
            bodySmall = role(size("caption", 11f), 0.05f),
            labelLarge = role(size("label", 12f), 0.08f, lineHeightRatio = 1.5f),
            labelMedium = role(size("section", 11f), 0.14f),
            labelSmall = role(size("caption", 11f), 0.10f),
        )
    }
}

/**
 * The theme's size and tracking on the pixel face. Its weight is not shifted: Departure Mono has
 * one weight and a synthesised bold smears the pixel grid, so a theme on this face gets its
 * weight from the size and the tracking instead.
 */
private fun Typography.pixelAdjusted(type: TypeStyle): Typography {
    if (type.trackingEm == 0f && type.scale == 1f) return this
    fun TextStyle.px(): TextStyle = copy(
        fontSize = (fontSize.value * type.scale).sp,
        lineHeight = (lineHeight.value * type.scale).sp,
        letterSpacing = (fontSize.value * type.scale *
            (letterSpacing.value / fontSize.value + type.trackingEm)).sp,
    )
    return copy(
        displayLarge = displayLarge.px(),
        displayMedium = displayMedium.px(),
        displaySmall = displaySmall.px(),
        headlineLarge = headlineLarge.px(),
        headlineMedium = headlineMedium.px(),
        headlineSmall = headlineSmall.px(),
        titleLarge = titleLarge.px(),
        titleMedium = titleMedium.px(),
        titleSmall = titleSmall.px(),
        bodyLarge = bodyLarge.px(),
        bodyMedium = bodyMedium.px(),
        bodySmall = bodySmall.px(),
        labelLarge = labelLarge.px(),
        labelMedium = labelMedium.px(),
        labelSmall = labelSmall.px(),
    )
}

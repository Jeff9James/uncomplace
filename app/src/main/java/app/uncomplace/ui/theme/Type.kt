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
    fun typography(theme: ThemeDefinition): Typography {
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
        )
    }

    /**
     * The whole scale in the family the theme asks for. Allo is the launcher's own face; the
     * dot-matrix family is for a theme that is an instrument panel rather than a home screen,
     * and it is a different face, not Allo at another size.
     */
    fun typography(theme: ThemeDefinition, family: String): Typography =
        if (family == app.uncomplace.data.TypeStyle.FAMILY_PIXEL) {
            PixelType.typography()
        } else {
            typography(theme)
        }

    /** Exposed for the record in docs/TYPE-SCALE.md and for a font-scale check. */
    const val OPTICAL_SIZE_MAX = OPSZ_MAX

    /** The variable font's registered family name, as it is inside the file. */
    const val FAMILY = FAMILY_NAME
}

/**
 * Silkscreen: the dot-matrix face, for themes that are instrument panels.
 *
 * It has one weight and one width, and it is drawn on a pixel grid, so the scale is smaller than
 * Allo's at the same role and the tracking is much wider: a pixel face set tight closes up, and
 * the reference this theme comes from sets every label as letterspaced caps. Nothing here is
 * synthesised bold, because a faked bold on a pixel face smears the grid.
 */
object PixelType {

    const val FAMILY_NAME = "Silkscreen"

    private val family = FontFamily(Font(R.font.pixel, FontWeight.Normal, FontStyle.Normal))

    private fun role(sizeSp: Float, trackingEm: Float, lineHeightRatio: Float = 1.2f) = TextStyle(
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

    fun typography(): Typography = Typography().copy(
        displayLarge = role(34f, 0.02f),
        displayMedium = role(40f, 0.02f),
        displaySmall = role(26f, 0.03f),
        headlineLarge = role(24f, 0.04f),
        headlineMedium = role(20f, 0.05f),
        headlineSmall = role(18f, 0.05f),
        titleLarge = role(18f, 0.06f),
        titleMedium = role(16f, 0.08f),
        titleSmall = role(13f, 0.08f),
        bodyLarge = role(14f, 0.06f),
        bodyMedium = role(13f, 0.05f),
        bodySmall = role(11f, 0.05f),
        // App names: letterspaced caps, and a line box tall enough for two lines to clear.
        labelLarge = role(11f, 0.10f, lineHeightRatio = 1.5f),
        labelMedium = role(10f, 0.18f),
        labelSmall = role(9f, 0.14f),
    )
}

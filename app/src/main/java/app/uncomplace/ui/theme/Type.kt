package app.uncomplace.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/**
 * Material 3 expressive type, tightened where the launcher reads it at a glance: the clock
 * wants a little less air between digits, app labels want none.
 */
val UncomplaceTypography: Typography = Typography().let { base ->
    base.copy(
        displayLarge = base.displayLarge.copy(
            fontWeight = FontWeight.Medium,
            letterSpacing = (-1.5).sp,
        ),
        titleMedium = base.titleMedium.copy(
            fontWeight = FontWeight.Medium,
        ),
        labelLarge = base.labelLarge.copy(
            letterSpacing = 0.sp,
        ),
    )
}

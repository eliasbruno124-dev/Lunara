package de.lunara.app.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.lunara.app.R

internal val SchibstedGrotesk = FontFamily(
    Font(R.font.schibsted_grotesk_regular, FontWeight.Normal),
    Font(R.font.schibsted_grotesk_medium, FontWeight.Medium),
    Font(R.font.schibsted_grotesk_semibold, FontWeight.SemiBold),
)

/** Five sizes. Weight and color do the rest. */
object LunaraType {
    /** One per screen. */
    val title = textStyle(38.sp, 42.sp, FontWeight.SemiBold, (-0.025).em)

    /** The number or date a section is about. */
    val value = textStyle(26.sp, 32.sp, FontWeight.SemiBold, (-0.018).em)
    val valueSmall = textStyle(19.sp, 25.sp, FontWeight.SemiBold, (-0.01).em)
    val body = textStyle(16.sp, 24.sp)
    val label = body.copy(fontWeight = FontWeight.Medium)
    val strong = body.copy(fontWeight = FontWeight.SemiBold)
    val small = textStyle(14.sp, 21.sp)

    /** Digits of equal width, for columns of numbers. */
    fun TextStyle.tabular(): TextStyle = copy(fontFeatureSettings = "tnum")

    private fun textStyle(
        size: TextUnit,
        lineHeight: TextUnit,
        weight: FontWeight = FontWeight.Normal,
        letterSpacing: TextUnit = 0.sp,
    ) = TextStyle(
        fontFamily = SchibstedGrotesk,
        fontWeight = weight,
        fontSize = size,
        lineHeight = lineHeight,
        letterSpacing = letterSpacing,
        // Every line takes the same space, so distances between texts stay what the screens ask for.
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )
}

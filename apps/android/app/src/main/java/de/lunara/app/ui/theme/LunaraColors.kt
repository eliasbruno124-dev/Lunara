package de.lunara.app.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * The colors of Lunara, named by their job. The web app uses the same names and values,
 * see `apps/web/src/styles/tokens.css`.
 */
@Immutable
data class LunaraColors(
    val paper: Color,
    /** Dialogs and text fields. */
    val raised: Color,
    /** Quiet areas such as the rest of a cycle or a disabled button. */
    val well: Color,
    val line: Color,
    /** Borders of controls. At least 3:1 against [paper] and [raised]. */
    val edge: Color,
    val ink: Color,
    val inkSoft: Color,
    val inkFaint: Color,
    val onInk: Color,
    /** Bleeding. Nothing else is red. */
    val period: Color,
    val onPeriod: Color,
    val periodSoft: Color,
    /** The fertility estimate. Nothing else is blue. */
    val fertile: Color,
    /** Errors and destructive actions. */
    val alert: Color,
    val alertWell: Color,
)

internal val LightColors = LunaraColors(
    paper = Color(0xFFFAF6EF),
    raised = Color(0xFFFFFDF8),
    well = Color(0xFFEBE6DA),
    line = Color(0xFFD8D1C3),
    edge = Color(0xFF777E71),
    ink = Color(0xFF273D31),
    inkSoft = Color(0xFF4C6052),
    inkFaint = Color(0xFF606D61),
    onInk = Color(0xFFFFFDF8),
    period = Color(0xFFB3203C),
    onPeriod = Color(0xFFFFFFFF),
    periodSoft = Color(0xFFECC3CA),
    fertile = Color(0xFF25619E),
    alert = Color(0xFF9A3412),
    alertWell = Color(0xFFFBF0EB),
)

internal val DarkColors = LunaraColors(
    paper = Color(0xFF202821),
    raised = Color(0xFF29342C),
    well = Color(0xFF333E34),
    line = Color(0xFF485347),
    edge = Color(0xFF899589),
    ink = Color(0xFFEBEFE7),
    inkSoft = Color(0xFFC1CBBD),
    inkFaint = Color(0xFFA9B5A7),
    onInk = Color(0xFF202821),
    period = Color(0xFFE5536F),
    onPeriod = Color(0xFF10191C),
    periodSoft = Color(0xFF6A3040),
    fertile = Color(0xFF5B9BE6),
    alert = Color(0xFFF5A27A),
    alertWell = Color(0xFF33231C),
)

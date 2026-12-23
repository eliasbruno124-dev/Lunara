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
    paper = Color(0xFFFFFFFF),
    raised = Color(0xFFFFFFFF),
    well = Color(0xFFEFF2F2),
    line = Color(0xFFDBE1E2),
    edge = Color(0xFF839196),
    ink = Color(0xFF12242A),
    inkSoft = Color(0xFF4A5C63),
    inkFaint = Color(0xFF66767C),
    onInk = Color(0xFFFFFFFF),
    period = Color(0xFFB3203C),
    onPeriod = Color(0xFFFFFFFF),
    periodSoft = Color(0xFFECC3CA),
    fertile = Color(0xFF2B6CB0),
    alert = Color(0xFF9A3412),
    alertWell = Color(0xFFFBF0EB),
)

internal val DarkColors = LunaraColors(
    paper = Color(0xFF10191C),
    raised = Color(0xFF172327),
    well = Color(0xFF1D2A2F),
    line = Color(0xFF2A393E),
    edge = Color(0xFF5F737B),
    ink = Color(0xFFE8EEEE),
    inkSoft = Color(0xFFAEBDC1),
    inkFaint = Color(0xFF8B9CA1),
    onInk = Color(0xFF10191C),
    period = Color(0xFFE5536F),
    onPeriod = Color(0xFF10191C),
    periodSoft = Color(0xFF6A3040),
    fertile = Color(0xFF5B9BE6),
    alert = Color(0xFFF5A27A),
    alertWell = Color(0xFF33231C),
)

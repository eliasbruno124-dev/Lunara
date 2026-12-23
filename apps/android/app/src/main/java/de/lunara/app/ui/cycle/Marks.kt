package de.lunara.app.ui.cycle

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.lunara.app.ui.theme.LunaraColors
import kotlin.math.floor
import kotlin.math.sqrt

/**
 * The four marks, the same in strip, calendar and legend. Filled means recorded,
 * lighter means assumed, hatched means estimated.
 */
internal fun DrawScope.drawMark(mark: DayMark, colors: LunaraColors, bounds: Rect, radius: Dp) {
    when (mark) {
        DayMark.RECORDED -> fill(bounds, radius, colors.period)
        DayMark.ASSUMED -> fill(bounds, radius, colors.periodSoft)
        DayMark.EXPECTED -> {
            hatch(bounds, radius, colors.period, thickness = 1.5.dp, pitch = 4.5.dp)
            rim(bounds, radius, colors.period)
        }
        DayMark.FERTILE -> {
            hatch(bounds, radius, colors.fertile.copy(alpha = 0.6f), thickness = 1.dp, pitch = 5.dp)
            rim(bounds, radius, colors.fertile.copy(alpha = 0.7f))
        }
    }
}

internal fun DrawScope.fill(bounds: Rect, radius: Dp, color: Color) =
    drawRoundRect(color, bounds.topLeft, bounds.size, CornerRadius(radius.toPx()))

/** A line of 1 dp that stays inside [bounds]. */
internal fun DrawScope.rim(bounds: Rect, radius: Dp, color: Color) {
    val width = 1.dp.toPx()
    drawRoundRect(
        color,
        topLeft = Offset(bounds.left + width / 2, bounds.top + width / 2),
        size = Size(bounds.width - width, bounds.height - width),
        cornerRadius = CornerRadius((radius.toPx() - width / 2).coerceAtLeast(0f)),
        style = Stroke(width),
    )
}

/** The lines start at the edge of the canvas, not of [bounds], so they run on from one day to the next. */
private fun DrawScope.hatch(bounds: Rect, radius: Dp, color: Color, thickness: Dp, pitch: Dp) {
    val outline = Path().apply { addRoundRect(RoundRect(bounds, CornerRadius(radius.toPx()))) }
    val step = pitch.toPx() * sqrt(2f)
    clipPath(outline) {
        // All points of a line that rises to the right have the same sum of x and y.
        var sum = floor((bounds.left + bounds.top) / step) * step
        while (sum <= bounds.right + bounds.bottom + step) {
            drawLine(color, Offset(sum - bounds.bottom, bounds.bottom), Offset(sum - bounds.top, bounds.top), thickness.toPx())
            sum += step
        }
    }
}

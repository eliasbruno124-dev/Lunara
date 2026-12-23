package de.lunara.app.ui.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.lunara.app.R
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.bleed
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraColors
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType
import de.lunara.app.ui.theme.LunaraType.tabular
import java.time.LocalDate
import kotlin.math.roundToInt

private val BarHeight = 14.dp
private val Between = 12.dp
private const val SHORTEST_SCALE = 28

/** From this text size on, date and length stand above the bar instead of beside it. */
private const val STACKED_FROM = 1.5f

/** Every cycle to the same scale: the bleeding part filled, the rest as its length. */
@Composable
fun CycleBars(
    cycles: List<RecordedCycle>,
    typicalLength: Double?,
    today: LocalDate,
    dates: DateText,
    modifier: Modifier = Modifier,
    onSelect: ((RecordedPeriod) -> Unit)? = null,
) {
    // A gap of half a year would press all real cycles together, so its bar is cut off.
    val longest = maxOf(
        SHORTEST_SCALE.toDouble(),
        typicalLength ?: 0.0,
        cycles.map { it.lengthOn(today) }.filter { it <= LONGEST_CYCLE }.maxOrNull()?.toDouble() ?: 0.0,
    )
    val stacked = LocalDensity.current.fontScale >= STACKED_FROM
    Column(modifier) {
        if (typicalLength != null) {
            MedianLabel(typicalLength, (typicalLength / longest).toFloat(), dates, stacked)
        }
        cycles.forEachIndexed { index, cycle ->
            val year = cycle.period.start.year
            val yearAbove = cycles.getOrNull(index - 1)?.period?.start?.year ?: today.year
            if (year != yearAbove) {
                Text(
                    year.toString(),
                    Modifier.padding(top = 12.dp),
                    color = LunaraTheme.colors.inkSoft,
                    style = LunaraType.small.copy(fontWeight = LunaraType.strong.fontWeight),
                )
            }
            CycleRow(cycle, today, longest, typicalLength, dates, stacked, onSelect)
        }
    }
}

/** A cycle that still runs has no length yet, so it is drawn up to today. */
private fun RecordedCycle.lengthOn(today: LocalDate): Int =
    length ?: maxOf(daysBetween(period.start, today) + 1, bleedingDays)

@Composable
private fun CycleRow(
    cycle: RecordedCycle,
    today: LocalDate,
    longest: Double,
    typicalLength: Double?,
    dates: DateText,
    stacked: Boolean,
    onSelect: ((RecordedPeriod) -> Unit)?,
) {
    val colors = LunaraTheme.colors
    val description = describe(cycle, today, dates)
    val edit = stringResource(R.string.edit)
    val row = if (onSelect == null) {
        Modifier
    } else {
        Modifier
            .bleed(10.dp)
            .clip(ControlShape)
            .clickable(onClickLabel = edit, role = Role.Button) { onSelect(cycle.period) }
            .padding(horizontal = 10.dp)
    }
    val length = cycle.length?.let { pluralStringResource(R.plurals.days, it, it) } ?: stringResource(R.string.running)
    val date = dates.dayInYear(cycle.period.start, short = true)
    val bar: DrawScope.() -> Unit = {
        drawCycle(cycle, cycle.lengthOn(today), longest, colors)
        if (typicalLength != null) drawMedian((typicalLength / longest).toFloat(), colors.inkFaint)
    }
    Column(
        row
            .fillMaxWidth()
            .testTag("cycle-${cycle.period.id}")
            .semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        if (stacked) {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp).clearAndSetSemantics {}) {
                Muted(date, Modifier.weight(1f), LunaraType.small)
                Text(length, style = LunaraType.small.tabular())
            }
            Canvas(Modifier.fillMaxWidth().height(BarHeight * 2)) { bar() }
        } else {
            Row(
                Modifier.fillMaxWidth().heightIn(min = 44.dp).height(IntrinsicSize.Min).clearAndSetSemantics {},
                horizontalArrangement = Arrangement.spacedBy(Between),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Muted(date, Modifier.width(dateColumn()), LunaraType.small)
                Canvas(Modifier.weight(1f).fillMaxHeight()) { bar() }
                Text(length, Modifier.width(lengthColumn()), textAlign = TextAlign.End, style = LunaraType.small.tabular())
            }
        }
    }
}

/** The columns grow with the text, so that dates never wrap. */
@Composable
private fun dateColumn(): Dp = with(LocalDensity.current) { 72.sp.toDp() }

@Composable
private fun lengthColumn(): Dp = with(LocalDensity.current) { 68.sp.toDp() }

@Composable
private fun describe(cycle: RecordedCycle, today: LocalDate, dates: DateText): String {
    val start = dates.day(cycle.period.start)
    val days = cycle.bleedingDays
    val bleeding = pluralStringResource(if (cycle.endAssumed) R.plurals.bar_assumed else R.plurals.bar_bleeding, days, days, start)
    val length = cycle.length
    val rest = when {
        length == null -> stringResource(R.string.bar_running, cycle.lengthOn(today))
        length > LONGEST_CYCLE -> stringResource(R.string.bar_gap, length)
        else -> pluralStringResource(R.plurals.bar_length, length, length)
    }
    return "$bleeding $rest"
}

private fun DrawScope.drawCycle(cycle: RecordedCycle, length: Int, longest: Double, colors: LunaraColors) {
    val top = (size.height - BarHeight.toPx()) / 2
    fun end(days: Int) = (size.width * minOf(1.0, days / longest)).toFloat()
    if (cycle.length == null) drawRunning(end(length), top, colors.edge) else drawBar(end(length), top, colors.well)
    if (length > LONGEST_CYCLE) drawBreak(top, colors.paper)
    drawBar(end(cycle.bleedingDays), top, if (cycle.endAssumed) colors.periodSoft else colors.period)
}

private fun DrawScope.drawBar(right: Float, top: Float, color: Color) {
    val radius = CornerRadius(3.dp.toPx())
    val bar = RoundRect(Rect(0f, top, right, top + BarHeight.toPx()), topRight = radius, bottomRight = radius)
    drawPath(Path().apply { addRoundRect(bar) }, color)
}

/** Longer than the scale. The break says that the bar is not to scale. */
private fun DrawScope.drawBreak(top: Float, color: Color) {
    val x = size.width * 0.85f
    val slant = 2.5.dp.toPx()
    val bottom = top + BarHeight.toPx()
    drawLine(color, Offset(x - slant, bottom + 1.dp.toPx()), Offset(x + slant, top - 1.dp.toPx()), 5.dp.toPx())
}

/** Open at the right side, because nobody knows yet how long this cycle gets. */
private fun DrawScope.drawRunning(right: Float, top: Float, color: Color) {
    val width = 1.dp.toPx()
    val upper = top + width / 2
    val lower = top + BarHeight.toPx() - width / 2
    drawLine(color, Offset(0f, upper), Offset(right, upper), width)
    drawLine(color, Offset(0f, lower), Offset(right, lower), width)
    drawDashes(color, right, upper, lower)
}

private fun DrawScope.drawMedian(share: Float, color: Color) {
    drawDashes(color, size.width * share, 0f, size.height)
}

/** A path and not a line, because Android 8 draws lines without their gaps. */
private fun DrawScope.drawDashes(color: Color, x: Float, top: Float, bottom: Float) {
    val path = Path().apply {
        moveTo(x, top)
        lineTo(x, bottom)
    }
    drawPath(path, color, style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx()))))
}

/** Stands above the dashed line and stays within the width of the bars. */
@Composable
private fun MedianLabel(typicalLength: Double, share: Float, dates: DateText, stacked: Boolean) {
    val quantity = if (typicalLength == 1.0) 1 else 2
    val text = pluralStringResource(R.plurals.typical_days, quantity, dates.number(typicalLength))
    val start = if (stacked) 0.dp else dateColumn() + Between
    val end = if (stacked) 0.dp else lengthColumn() + Between
    Layout(
        content = { Muted(text, style = LunaraType.small) },
        modifier = Modifier.padding(start = start, end = end).fillMaxWidth().clearAndSetSemantics {},
    ) { (label), constraints ->
        val placeable = label.measure(constraints.copy(minWidth = 0))
        layout(constraints.maxWidth, placeable.height) {
            placeable.place(((constraints.maxWidth - placeable.width) * share).roundToInt(), 0)
        }
    }
}

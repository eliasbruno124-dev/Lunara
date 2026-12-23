package de.lunara.app.ui.cycle

import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType
import kotlin.math.roundToInt

/** Room for the line that marks today and for the bar below a chosen day. */
private val Overshoot = 8.dp
private val CellHeight = 44.dp
private val CellGap = 2.dp
private const val SAMPLE_DAYS = 28

/**
 * One cell per day of the current cycle. Filled days are recorded, hatched days
 * are estimates. A tap or a finger moving across chooses the day shown above.
 */
@Composable
fun CycleStrip(
    days: List<StripDay>,
    shown: Int,
    dates: DateText,
    describe: @Composable (StripDay) -> String,
    onShow: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = LunaraTheme.colors
    val haptics = LocalHapticFeedback.current
    val label = stringResource(R.string.strip_label)
    val description = describe(days[shown])
    val current by rememberUpdatedState(shown)
    var focused by remember { mutableStateOf(false) }
    val show = { index: Int ->
        val day = index.coerceIn(days.indices)
        if (day != current) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            onShow(day)
        }
    }

    Column(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(CellHeight + Overshoot * 2)
                .testTag("cycle-strip")
                .semantics {
                    contentDescription = label
                    stateDescription = description
                    progressBarRangeInfo = ProgressBarRangeInfo(
                        current = shown.toFloat(),
                        range = 0f..days.lastIndex.toFloat(),
                        steps = (days.size - 2).coerceAtLeast(0),
                    )
                    setProgress { target -> show(target.roundToInt()); true }
                }
                .onFocusChanged { focused = it.isFocused }
                .onKeyEvent { event ->
                    val step = when (event.key) {
                        Key.DirectionLeft -> -1
                        Key.DirectionRight -> 1
                        else -> return@onKeyEvent false
                    }
                    if (event.type == KeyEventType.KeyDown) show(current + step)
                    true
                }
                .focusable()
                .pointerInput(days) {
                    detectTapGestures { show((it.x / size.width * days.size).toInt()) }
                }
                .pointerInput(days) {
                    detectHorizontalDragGestures { change, _ -> show((change.position.x / size.width * days.size).toInt()) }
                },
        ) {
            Spacer(
                Modifier.matchParentSize().drawWithContent {
                    days.forEachIndexed { index, day ->
                        val cell = cell(index, days.size)
                        val mark = day.mark
                        when {
                            mark != null -> drawMark(mark, colors, cell, 2.dp)
                            day.position == DayPosition.AHEAD -> rim(cell, 2.dp, colors.line)
                            else -> fill(cell, 2.dp, colors.well)
                        }
                    }
                },
            )
            Spacer(
                Modifier.matchParentSize().drawBehind {
                    days.forEachIndexed { index, day ->
                        val cell = cell(index, days.size)
                        if (day.position == DayPosition.TODAY) {
                            // The paper around the line keeps it visible on a filled day.
                            drawToday(cell.center.x, 4.dp.toPx(), colors.paper)
                            drawToday(cell.center.x, 2.dp.toPx(), colors.ink)
                        } else if (index == shown) {
                            drawRect(colors.ink, Offset(cell.left, cell.bottom + 4.dp.toPx()), Size(cell.width, 3.dp.toPx()))
                        }
                    }
                    if (focused) {
                        drawRoundRect(colors.ink, cornerRadius = CornerRadius(4.dp.toPx()), style = Stroke(2.dp.toPx()))
                    }
                },
            )
        }
        StripScale(days, dates, Modifier.padding(top = 2.dp))
    }
}

private fun DrawScope.cell(index: Int, count: Int, top: Float = Overshoot.toPx(), height: Float = CellHeight.toPx()): Rect {
    val gap = CellGap.toPx()
    val width = (size.width - gap * (count - 1)) / count
    val left = index * (width + gap)
    return Rect(Offset(left, top), Size(width, height))
}

/** Decoration for screens without data: a cycle the way Lunara draws it. */
@Composable
fun SampleStrip(modifier: Modifier = Modifier) {
    val colors = LunaraTheme.colors
    Spacer(
        modifier.fillMaxWidth().height(28.dp).drawBehind {
            repeat(SAMPLE_DAYS) { day ->
                val bounds = cell(day, SAMPLE_DAYS, top = 0f, height = size.height)
                when {
                    day < 5 -> drawMark(DayMark.RECORDED, colors, bounds, 2.dp)
                    day < SAMPLE_DAYS / 2 -> fill(bounds, 2.dp, colors.well)
                    day < SAMPLE_DAYS - 4 -> rim(bounds, 2.dp, colors.line)
                    else -> drawMark(DayMark.EXPECTED, colors, bounds, 2.dp)
                }
            }
        },
    )
}

private fun DrawScope.drawToday(x: Float, width: Float, color: androidx.compose.ui.graphics.Color) =
    drawRoundRect(color, Offset(x - width / 2, 0f), Size(width, size.height), CornerRadius(width / 2))

/** First day, today and the expected days. The outer two give way where the texts would touch. */
@Composable
private fun StripScale(days: List<StripDay>, dates: DateText, modifier: Modifier = Modifier) {
    val colors = LunaraTheme.colors
    val today = days.indexOfFirst { it.position == DayPosition.TODAY }
    val expected = days.filter { it.mark == DayMark.EXPECTED }
    Layout(
        content = {
            Text(stringResource(R.string.today), style = LunaraType.small.copy(fontWeight = LunaraType.strong.fontWeight))
            Text(dates.day(days.first().date, short = true), color = colors.inkSoft, style = LunaraType.small)
            if (expected.isNotEmpty()) {
                Text(
                    dates.range(expected.first().date, expected.last().date, short = true),
                    color = colors.inkSoft,
                    style = LunaraType.small,
                )
            }
        },
        // The strip itself says all of this.
        modifier = modifier.fillMaxWidth().clearAndSetSemantics {},
    ) { measurables, constraints ->
        val texts = measurables.map { it.measure(constraints.copy(minWidth = 0)) }
        val width = constraints.maxWidth
        val space = 12.dp.roundToPx()
        val position = (today + 0.5f) / days.size
        layout(width, texts.maxOf { it.height }) {
            val now = texts[0]
            val nowAt = ((width - now.width) * position).roundToInt()
            now.place(nowAt, 0)
            texts[1].takeIf { it.width + space <= nowAt }?.place(0, 0)
            texts.getOrNull(2)
                ?.takeIf { width - it.width >= nowAt + now.width + space }
                ?.let { it.place(width - it.width, 0) }
        }
    }
}

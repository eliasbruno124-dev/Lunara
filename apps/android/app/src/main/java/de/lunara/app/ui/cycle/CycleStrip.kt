package de.lunara.app.ui.cycle

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.Muted
import de.lunara.app.ui.components.TextLink
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType
import java.time.DayOfWeek
import java.time.YearMonth

/** Actual calendar dates of the current cycle, grouped by month and weekday. */
@OptIn(ExperimentalLayoutApi::class)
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
    val today = days.indexOfFirst { it.position == DayPosition.TODAY }
    val shape = RoundedCornerShape(6.dp)
    val label = stringResource(R.string.strip_label)
    val todayText = stringResource(R.string.today)
    Column(modifier.fillMaxWidth().testTag("cycle-strip"), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Muted(label, Modifier.weight(1f), LunaraType.small)
            if (today >= 0) TextLink(todayText, { onShow(today) })
        }
        val firstMonth = YearMonth.from(days.first().date)
        val lastMonth = YearMonth.from(days.last().date)
        val range = if (firstMonth == lastMonth) dates.month(firstMonth) else "${dates.month(firstMonth)} – ${dates.month(lastMonth)}"
        Text(range, style = LunaraType.label, color = colors.inkSoft)
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}) {
            DayOfWeek.entries.forEach { weekday ->
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    Text(dates.weekdayInitials(weekday), style = LunaraType.small, color = colors.inkSoft)
                }
            }
        }
        val offset = days.first().date.dayOfWeek.value - 1
        val weeks = (offset + days.size + 6) / 7
        repeat(weeks) { week ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                repeat(7) { weekday ->
                    val index = week * 7 + weekday - offset
                    val day = days.getOrNull(index)
                    if (day == null) {
                        Spacer(Modifier.weight(1f))
                    } else {
                        val isToday = day.position == DayPosition.TODAY
                        val isShown = index == shown
                        val description = describe(day) + if (isToday) ", $todayText" else ""
                        Column(
                            Modifier.weight(1f).heightIn(min = 48.dp)
                                .background(if (isShown) colors.well else colors.paper, shape)
                                .then(if (isToday || isShown) Modifier.border(2.dp, if (isToday) colors.ink else colors.edge, shape) else Modifier)
                                .clickable(role = Role.Button) { onShow(index) }
                                .semantics { contentDescription = description; selected = isShown }
                                .testTag("cycle-date-${day.date}")
                                .padding(vertical = 3.dp),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(day.date.dayOfMonth.toString(), style = if (isToday) LunaraType.strong else LunaraType.body, modifier = Modifier.clearAndSetSemantics {})
                            if (index > 0 && day.date.dayOfMonth == 1) {
                                Text(dates.dayInYear(day.date, short = true).substringAfter(' '), style = LunaraType.small, color = colors.inkSoft, modifier = Modifier.clearAndSetSemantics {})
                            }
                            Canvas(Modifier.size(width = 18.dp, height = 8.dp).clearAndSetSemantics {}) {
                                day.mark?.let { drawMark(it, colors, Rect(Offset.Zero, size), 2.dp) }
                            }
                        }
                    }
                }
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            for (mark in DayMark.entries) {
                if (days.none { it.mark == mark }) continue
                val text = stringResource(when (mark) {
                    DayMark.RECORDED -> R.string.legend_recorded
                    DayMark.ASSUMED -> R.string.legend_assumed
                    DayMark.EXPECTED -> R.string.legend_expected
                    DayMark.FERTILE -> R.string.legend_fertile
                })
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(width = 18.dp, height = 10.dp)) { drawMark(mark, colors, Rect(Offset.Zero, size), 2.dp) }
                    Muted(text, style = LunaraType.small)
                }
            }
        }
    }
}

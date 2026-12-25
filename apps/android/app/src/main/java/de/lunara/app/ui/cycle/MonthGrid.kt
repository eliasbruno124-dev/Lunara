package de.lunara.app.ui.cycle

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.lunara.app.R
import de.lunara.app.ui.components.ButtonKind
import de.lunara.app.ui.components.IconAction
import de.lunara.app.ui.components.LunaraButton
import de.lunara.app.ui.components.LunaraIcons
import de.lunara.app.ui.format.DateText
import de.lunara.app.ui.theme.ControlShape
import de.lunara.app.ui.theme.LunaraTheme
import de.lunara.app.ui.theme.LunaraType
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/** The months that can be shown. Pages keep their number, so a restored calendar opens where it was. */
internal class CalendarMonths(private val last: YearMonth) {
    val count: Int = ChronoUnit.MONTHS.between(FIRST, last).toInt() + 1

    operator fun get(page: Int): YearMonth = FIRST.plusMonths(page.coerceIn(0, count - 1).toLong())

    fun pageOf(month: YearMonth): Int = ChronoUnit.MONTHS.between(FIRST, month.coerceIn(FIRST, last)).toInt()

    private companion object {
        val FIRST: YearMonth = YearMonth.of(1900, 1)
    }
}

/** What the grid needs to know about a day. */
internal class MonthDays(
    val mark: (LocalDate) -> DayMark?,
    /** Everything about the day in words, for people who cannot see the marks. */
    val describe: @Composable (LocalDate) -> String,
    val selected: LocalDate?,
    /** Days that cannot be chosen keep their mark, but in grey. */
    val enabled: (LocalDate) -> Boolean = { true },
    val onSelect: (LocalDate) -> Unit,
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun MonthGrid(
    month: YearMonth,
    lastMonth: YearMonth,
    today: LocalDate,
    dates: DateText,
    days: MonthDays,
    onMonth: (YearMonth) -> Unit,
    modifier: Modifier = Modifier,
    onToday: () -> Unit = { onMonth(YearMonth.from(today)) },
) {
    val months = CalendarMonths(lastMonth)
    val pager = rememberPagerState(initialPage = months.pageOf(month)) { months.count }
    PagerSync(pager, months, month, onMonth)
    Column(modifier) {
        MonthHead(
            title = dates.month(month),
            showToday = month != YearMonth.from(today),
            canGoBack = months.pageOf(month) > 0,
            canGoForward = month < lastMonth,
            onToday = onToday,
            onTurn = { onMonth(month.plusMonths(it)) },
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 6.dp)) {
            DayOfWeek.entries.forEach { day ->
                val name = dates.weekdayName(day)
                Text(
                    dates.weekdayInitials(day),
                    Modifier.weight(1f).semantics { contentDescription = name },
                    color = LunaraTheme.colors.inkSoft,
                    textAlign = TextAlign.Center,
                    style = LunaraType.small,
                )
            }
        }
        HorizontalPager(
            state = pager,
            // Months have four to six weeks, what follows below moves along without a jump.
            modifier = Modifier.animateContentSize().testTag("calendar-pager"),
            verticalAlignment = Alignment.Top,
        ) { page -> Weeks(months[page], today, days) }
    }
}

/**
 * The month changes with a swipe as well as from outside, for example with the arrows. While the
 * calendar is still on its way to a month it was sent to, the pages it passes are no news. Reported
 * too early, they would send it back.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PagerSync(pager: PagerState, months: CalendarMonths, month: YearMonth, onMonth: (YearMonth) -> Unit) {
    val wanted by rememberUpdatedState(month)
    val report by rememberUpdatedState(onMonth)
    var reached by remember(pager) { mutableStateOf(month) }
    LaunchedEffect(month) {
        val page = months.pageOf(month)
        try {
            if (abs(page - pager.currentPage) <= 1) pager.animateScrollToPage(page) else pager.scrollToPage(page)
        } finally {
            // A finger on the calendar ends the way there, too. Another month from outside does not.
            if (month == wanted) reached = month
        }
    }
    LaunchedEffect(pager, months.count) {
        snapshotFlow { if (pager.isScrollInProgress || reached != wanted) null else months[pager.currentPage] }
            .collect { rest -> if (rest != null && rest != wanted) report(rest) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthHead(
    title: String,
    showToday: Boolean,
    canGoBack: Boolean,
    canGoForward: Boolean,
    onToday: () -> Unit,
    onTurn: (Long) -> Unit,
) {
    // Large text moves the buttons to a line of their own instead of breaking the name of the month.
    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
        Text(title, Modifier.weight(1f).align(Alignment.CenterVertically).semantics { heading() }, style = LunaraType.value)
        Row(Modifier.align(Alignment.CenterVertically), verticalAlignment = Alignment.CenterVertically) {
            if (showToday) {
                LunaraButton(
                    stringResource(R.string.today),
                    onToday,
                    Modifier.padding(end = 12.dp).testTag("calendar-today"),
                    ButtonKind.QUIET,
                )
            }
            IconAction(
                LunaraIcons.Back,
                stringResource(R.string.previous_month),
                { onTurn(-1) },
                Modifier.testTag("calendar-previous"),
                enabled = canGoBack,
            )
            IconAction(
                LunaraIcons.Forward,
                stringResource(R.string.next_month),
                { onTurn(1) },
                Modifier.testTag("calendar-next"),
                enabled = canGoForward,
            )
        }
    }
}

@Composable
private fun Weeks(month: YearMonth, today: LocalDate, days: MonthDays) {
    val monday = month.atDay(1).let { it.minusDays(it.dayOfWeek.ordinal.toLong()) }
    val weeks = (daysBetween(monday, month.atEndOfMonth()) / 7) + 1
    Column(Modifier.fillMaxWidth()) {
        repeat(weeks) { week ->
            Week(monday.plusWeeks(week.toLong()), month, today, days)
        }
    }
}

@Composable
private fun Week(monday: LocalDate, month: YearMonth, today: LocalDate, days: MonthDays) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        repeat(7) { column ->
            val date = monday.plusDays(column.toLong())
            if (YearMonth.from(date) == month) Day(date, days.mark(date), today, days, Modifier.weight(1f))
            else Spacer(Modifier.weight(1f))
        }
    }
}

@Composable
private fun Day(date: LocalDate, mark: DayMark?, today: LocalDate, days: MonthDays, modifier: Modifier) {
    val colors = LunaraTheme.colors
    val description = days.describe(date)
    val enabled = days.enabled(date)
    val selected = date == days.selected
    val color = if (enabled) colors.ink else colors.inkFaint.copy(alpha = 0.7f)
    val markerColors = if (enabled) colors else colors.copy(period = colors.line, periodSoft = colors.well, fertile = colors.line)
    val isToday = date == today
    Column(
        modifier.heightIn(min = 48.dp).clip(ControlShape)
            .background(if (selected) colors.well else colors.paper)
            .selectable(selected, enabled, Role.Button) { days.onSelect(date) }
            .then(if (isToday || selected) Modifier.border(2.dp, if (isToday) colors.ink else colors.edge, ControlShape) else Modifier)
            .testTag("day-$date").semantics { contentDescription = description }
            .padding(vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Text(date.dayOfMonth.toString(), color = color, style = if (isToday) LunaraType.strong else LunaraType.body,
            modifier = Modifier.clearAndSetSemantics {})
        Canvas(Modifier.size(width = 18.dp, height = 8.dp).clearAndSetSemantics {}) {
            mark?.let { drawMark(it, markerColors, Rect(Offset.Zero, size), 2.dp) }
        }
    }
}

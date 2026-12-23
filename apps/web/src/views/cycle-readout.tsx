import type { ComponentChildren } from 'preact';
import { useState } from 'preact/hooks';
import { currentCycleStrip, cycleDayOf, daysSinceLastStart, type CycleStripDay, type DayMark } from '../cycle/cycle-model';
import type { DateRange } from '../cycle/forecast';
import { ongoingPeriod } from '../cycle/period-rules';
import { formatDay, formatRange, formatWeekday } from '../i18n/format';
import type { MessageKey } from '../i18n';
import { periodForDate } from '../period-end';
import { CycleStrip } from '../ui/cycle-strip';
import { useLunara } from '../ui/context';

const MARK_TEXT: Record<DayMark, MessageKey> = {
  recorded: 'dayRecorded',
  assumed: 'dayAssumed',
  expected: 'dayStartPossible',
  fertile: 'dayFertile',
};

/**
 * The headline of the day and the strip below it. While somebody explores the
 * strip, the headline shows the chosen day instead of today.
 */
export function CycleReadout({ expectedStart, children }: {
  expectedStart: DateRange | null;
  /** One more line about today, for example the estimated phase. */
  children?: ComponentChildren;
}) {
  const { language, state: { periods, prediction, today }, t } = useLunara();
  const [explored, setExplored] = useState<string | null>(null);
  const strip = currentCycleStrip(periods, prediction, today, expectedStart);
  const chosen = strip?.find((day) => day.date === explored && day.position !== 'today') ?? null;
  const date = chosen?.date ?? today;
  const cycleDay = cycleDayOf(periods, date);
  const since = daysSinceLastStart(periods, today);

  const statusOf = (day: CycleStripDay) => t(day.mark ? MARK_TEXT[day.mark] : 'dayWithoutPeriod');
  const lastPeriod = (): string => {
    const ongoing = ongoingPeriod(periods, today);
    if (ongoing) {
      return ongoing.startDate === today
        ? t('periodStartedToday')
        : t('periodSince', { date: formatWeekday(ongoing.startDate, language) });
    }
    const latest = periodForDate(periods, today, today)
      ?? [...periods].filter((period) => period.startDate <= today).sort((left, right) => right.startDate.localeCompare(left.startDate))[0]!;
    return latest.endDate
      ? t('lastPeriodRange', { range: formatRange(latest.startDate, latest.endDate, language, { today }) })
      : t('lastPeriodStart', { date: formatDay(latest.startDate, language, { today }) });
  };

  return (
    <section class="readout">
      <p class="label">{formatWeekday(date, language)}</p>
      <h1 class="title" tabIndex={-1}>
        {cycleDay !== null ? t('cycleDay', { day: cycleDay }) : t('daysSincePeriod', { count: since ?? 0 })}
      </h1>
      <p class="muted">{chosen ? statusOf(chosen) : lastPeriod()}</p>
      {chosen ? null : children}
      {strip && strip.length > 1 ? (
        <CycleStrip
          days={strip} shown={strip.findIndex((day) => day.date === date)}
          describe={(day) => `${formatWeekday(day.date, language)}, ${t('cycleDay', { day: day.cycleDay })}, ${statusOf(day)}`}
          onExplore={(index) => setExplored(index === null ? null : strip[index]!.date)}
        />
      ) : null}
    </section>
  );
}

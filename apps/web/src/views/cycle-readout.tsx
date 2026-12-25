import type { ComponentChildren } from 'preact';
import { cycleDayOf, daysSinceLastStart } from '../cycle/cycle-model';
import { ongoingPeriod } from '../cycle/period-rules';
import { formatDay, formatRange, formatWeekday } from '../i18n/format';
import { periodForDate } from '../period-end';
import { LinkButton } from '../ui/controls';
import { useLunara } from '../ui/context';

/** Today's briefing never changes its date; dates are explored in Calendar. */
export function CycleReadout({ children }: { children?: ComponentChildren }) {
  const { language, lunara, state: { periods, today }, t } = useLunara();
  const cycleDay = cycleDayOf(periods, today);
  const since = daysSinceLastStart(periods, today);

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
      <p class="label">{formatWeekday(today, language)}</p>
      <h1 class="title" tabIndex={-1}>
        {cycleDay !== null ? t('cycleDay', { day: cycleDay }) : t('daysSincePeriod', { count: since ?? 0 })}
      </h1>
      <p class="muted">{lastPeriod()}</p>
      {children}
      <p class="today-readout-link"><LinkButton onClick={() => lunara.navigation.go('calendar', { date: today })}>{t('openCalendar')}</LinkButton></p>
    </section>
  );
}

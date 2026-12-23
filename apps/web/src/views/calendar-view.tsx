import { forecastOutdated } from '../app/state';
import { calendarPredictionBand } from '../calendar-presentation';
import { cycleDayOf, dayStatusReader, type DayStatus } from '../cycle/cycle-model';
import { ongoingPeriod } from '../cycle/period-rules';
import { hasFertileEstimate } from '../fertility-presentation';
import type { MessageKey } from '../i18n';
import { formatDay, formatRange, formatWeekday } from '../i18n/format';
import { partnerCalendarNotices } from '../partner-calendar';
import { periodEndState, periodForDate } from '../period-end';
import { useLunara, type Translate } from '../ui/context';
import { Button, useBusy } from '../ui/controls';
import { Legend } from '../ui/legend';
import { MonthGrid } from '../ui/month-grid';

/** All that is known about a day. A recorded entry does not hide an overlapping estimate. */
function statusTexts({ bleeding, expected, fertile }: DayStatus, knowsEveryPeriod: boolean, t: Translate): string[] {
  const keys: MessageKey[] = [];
  if (bleeding) keys.push(bleeding === 'recorded' ? 'dayRecorded' : 'dayAssumed');
  if (expected) keys.push('dayExpected');
  if (fertile) keys.push('dayFertile');
  if (keys.length === 0 && knowsEveryPeriod) keys.push('dayWithoutPeriod');
  return keys.map((key) => t(key));
}

export function CalendarView() {
  const { language, lunara, state, t } = useLunara();
  const { calendarMonth, dashboard, periods, selectedDate, today, user } = state;
  // Marks on days look more certain than a sentence. An outdated forecast has none.
  const prediction = forecastOutdated(state) ? null : state.prediction;
  const statusOf = dayStatusReader(periods, prediction, today);
  const shown = selectedDate ?? (calendarMonth === today.slice(0, 7) ? today : null);
  // A partner who sees no periods cannot tell whether there are none or whether they are not shared.
  const knowsEveryPeriod = user?.role === 'TRACKER' || periods.length > 0;
  const describe = (date: string) => {
    const cycleDay = cycleDayOf(periods, date);
    return [
      formatWeekday(date, language, { year: true }),
      ...(cycleDay !== null && date <= today ? [t('cycleDay', { day: cycleDay })] : []),
      ...statusTexts(statusOf(date), knowsEveryPeriod, t),
      ...(date === today ? [t('today')] : []),
    ].join(', ');
  };
  const notices = user?.role === 'PARTNER' ? partnerCalendarNotices(dashboard) : [];
  return (
    <div class="calendar">
      <div>
        <MonthGrid
          month={calendarMonth} selected={selectedDate} statusOf={statusOf} describe={describe}
          onSelect={(date) => lunara.store.update({ selectedDate: date, calendarMonth: date.slice(0, 7) })}
          onMonth={(month) => lunara.store.update({ calendarMonth: month, selectedDate: null })}
        />
        <Legend
          recorded={periods.length > 0} assumed={periods.some((period) => periodEndState(period, today)?.assumedComplete)}
          expected={calendarPredictionBand(prediction) !== null} fertile={hasFertileEstimate(prediction)}
        />
      </div>
      <aside class="day-panel" aria-label={t('selectedDay')} tabIndex={-1}>
        {shown ? (
          <DayPanel date={shown} fertile={statusOf(shown).fertile} texts={statusTexts(statusOf(shown), knowsEveryPeriod, t)} />
        ) : <p class="muted">{t('chooseDay')}</p>}
        {notices.map((key) => <p class="small muted" key={key}>{t(key)}</p>)}
      </aside>
    </div>
  );
}

function DayPanel({ date, fertile, texts }: { date: string; fertile: boolean; texts: string[] }) {
  const { language, lunara, state: { periods, today, user }, t } = useLunara();
  const [busy, run] = useBusy();
  const cycleDay = date <= today ? cycleDayOf(periods, date) : null;
  const period = periodForDate(periods, date, today);
  const tracker = user?.role === 'TRACKER';
  const canStart = tracker && !period && lunara.periods.problem({ startDate: date, endDate: null }) === null;
  const canEnd = tracker && period !== null && date === today && date > period.startDate
    && ongoingPeriod(periods, today)?.id === period.id;

  return (
    <>
      <p class="label">{formatWeekday(date, language, { year: date.slice(0, 4) !== today.slice(0, 4) })}</p>
      {cycleDay !== null ? <h2 class="value">{t('cycleDay', { day: cycleDay })}</h2> : null}
      {texts.length > 0 ? <ul class="day-status">{texts.map((text) => <li key={text}>{text}</li>)}</ul> : null}
      {period ? (
        <p class="muted">
          {period.endDate
            ? t('periodRange', { range: formatRange(period.startDate, period.endDate, language, { today }) })
            : t('periodOpen', { date: formatDay(period.startDate, language, { today }) })}
        </p>
      ) : null}
      {fertile ? <p class="small muted">{t('fertilityLimits')}</p> : null}
      <div class="actions">
        {canStart ? (
          <Button kind="primary" busy={busy} onClick={() => run(() => lunara.periods.add(date))}>
            {t(date === today ? 'periodStartsToday' : 'periodStartsHere')}
          </Button>
        ) : null}
        {canEnd ? (
          <Button kind="primary" busy={busy} onClick={() => run(() => lunara.periods.change(period.id, { endDate: date }))}>
            {t('periodEndsToday')}
          </Button>
        ) : null}
        {tracker && period ? <Button onClick={() => lunara.editPeriod(period)}>{t('editEntry')}</Button> : null}
      </div>
    </>
  );
}

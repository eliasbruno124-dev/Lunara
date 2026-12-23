import { useEffect, useState } from 'preact/hooks';
import { forecastOutdated } from '../app/state';
import { cycleLengths, daysSinceLastStart, recordedCycles } from '../cycle/cycle-model';
import { forecastOf } from '../cycle/forecast';
import { ongoingPeriod, periodWithAssumedEnd } from '../cycle/period-rules';
import { formatDay } from '../i18n/format';
import { periodEndState, periodForDate } from '../period-end';
import type { PeriodEvent } from '../types';
import { useLunara } from '../ui/context';
import { Button, LinkButton, useBusy } from '../ui/controls';
import { CycleBars } from '../ui/cycle-bars';
import { CheckInAnswers } from './check-in-answers';
import { CycleReadout } from './cycle-readout';
import { FertilitySection, ForecastSection } from './forecast-section';

const RECENT_CYCLES = 6;
/** Remembers which open end was left open on purpose. Only the random id is stored. */
const LEFT_OPEN_KEY = 'lunara-end-left-open';

export function TrackerToday() {
  const { lunara, state, t } = useLunara();
  const { periods, prediction, profile, today } = state;
  const pendingChanges = forecastOutdated(state);
  const forecast = forecastOf(prediction, periods, today, {
    pendingChanges, specialMode: profile.value?.specialMode ?? null,
  });
  const modeUnknown = forecast.kind === 'switched-off' && !profile.value;
  useEffect(() => {
    if (modeUnknown) void lunara.cycle.load();
  }, [lunara, modeUnknown]);

  if (!periods.some((period) => period.startDate <= today)) return <FirstEntry />;
  return (
    <div class="today">
      <CheckInAnswers />
      <CycleReadout expectedStart={forecast.kind === 'range' ? forecast.range : null} />
      <OpenEnd />
      <TodayActions />
      <div class="facts">
        <ForecastSection forecast={forecast} />
        <FertilitySection pendingChanges={pendingChanges} />
      </div>
      <RecentCycles />
      <p class="limits small muted">{t('forecastLimits')}</p>
    </div>
  );
}

function FirstEntry() {
  const { lunara, state: { localMode }, t } = useLunara();
  const [busy, run] = useBusy();
  return (
    <div class="today">
      <CheckInAnswers />
      <section class="readout">
        <h1 class="title" tabIndex={-1}>{t('noPeriods')}</h1>
        <p class="muted measure">{t('noPeriodsHelp')}</p>
      </section>
      <div class="actions">
        <Button kind="primary" busy={busy} onClick={() => run(() => lunara.periods.add(lunara.store.state.today))}>
          {t('periodStartsToday')}
        </Button>
        <Button kind="quiet" onClick={() => lunara.editPeriod()}>{t('anotherDay')}</Button>
      </div>
      <p class="muted measure">
        {t(localMode ? 'importHintLocal' : 'importHint')}{' '}
        <LinkButton onClick={() => lunara.navigation.go('settings', { section: 'data' })}>{t('importHintLink')}</LinkButton>
      </p>
    </div>
  );
}

/** The one entry that makes sense today comes first, everything else opens the editor. */
function TodayActions() {
  const { lunara, state: { periods, today }, t } = useLunara();
  const [busy, run] = useBusy();
  const ongoing = ongoingPeriod(periods, today);
  const current = ongoing ?? periodForDate(periods, today, today);
  if (current) {
    const canEnd = current === ongoing && current.startDate < today;
    return (
      <div class="actions">
        {canEnd ? (
          <Button kind="primary" busy={busy} onClick={() => run(() => lunara.periods.change(current.id, { endDate: today }))}>
            {t('periodEndsToday')}
          </Button>
        ) : null}
        <Button kind={canEnd ? 'quiet' : 'secondary'} onClick={() => lunara.editPeriod(current)}>{t('editEntry')}</Button>
      </div>
    );
  }
  const possible = lunara.periods.problem({ startDate: today, endDate: null }) === null;
  return (
    <div class="actions">
      <Button kind="primary" busy={busy} disabled={!possible} onClick={() => run(() => lunara.periods.add(today))}>
        {t('periodStartsToday')}
      </Button>
      <Button kind="quiet" onClick={() => lunara.editPeriod()}>{t('anotherDay')}</Button>
    </div>
  );
}

/** Without a recorded end five days are assumed. One tap turns the assumption into an entry. */
function OpenEnd() {
  const { language, lunara, state: { periods, today }, t } = useLunara();
  const [leftOpen, setLeftOpen] = useState(() => localStorage.getItem(LEFT_OPEN_KEY));
  const [busy, run] = useBusy();
  const period = periodWithAssumedEnd(periods, today);
  if (!period || period.id === leftOpen) return null;
  const { endDate } = periodEndState(period, today)!;
  const leaveOpen = ({ id }: PeriodEvent) => {
    localStorage.setItem(LEFT_OPEN_KEY, id);
    setLeftOpen(id);
  };
  return (
    <section class="notice" aria-label={t('openEnd')}>
      <p>{t('openEndQuestion', { date: formatDay(endDate, language, { today }) })}</p>
      <div class="actions">
        <Button busy={busy} onClick={() => run(() => lunara.periods.change(period.id, { endDate }))}>{t('openEndYes')}</Button>
        <Button onClick={() => lunara.editPeriod(period)}>{t('anotherDay')}</Button>
        <Button kind="quiet" onClick={() => leaveOpen(period)}>{t('openEndLeave')}</Button>
      </div>
    </section>
  );
}

function RecentCycles() {
  const { lunara, state: { periods, today }, t } = useLunara();
  const cycles = recordedCycles(periods, today).slice(0, RECENT_CYCLES);
  if (cycles.length < 2) return null;
  return (
    <section class="block">
      <div class="block-head">
        <h2 class="label">{t('recentCycles')}</h2>
        <LinkButton onClick={() => lunara.navigation.go('history')}>{t('showAll')}</LinkButton>
      </div>
      <CycleBars
        cycles={cycles} runningDays={(daysSinceLastStart(periods, today) ?? 0) + 1}
        typicalLength={cycleLengths(periods, today)?.median ?? null} onSelect={(period) => lunara.editPeriod(period)}
      />
    </section>
  );
}

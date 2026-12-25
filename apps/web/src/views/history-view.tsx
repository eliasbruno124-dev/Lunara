import { bleedingLengths, cycleLengths, daysSinceLastStart, recordedCycles, type LengthSummary } from '../cycle/cycle-model';
import { formatNumber } from '../i18n/format';
import { useLunara } from '../ui/context';
import { Button } from '../ui/controls';
import { CycleBars } from '../ui/cycle-bars';
import { Legend } from '../ui/legend';

export function HistoryView() {
  const { lunara, state: { periods, today, user }, t } = useLunara();
  const tracker = user?.role === 'TRACKER';
  const cycles = recordedCycles(periods, today);
  const lengths = cycleLengths(periods, today);
  const bleeding = bleedingLengths(periods, today);
  return (
    <div class="history">
      <div class="page-head">
        <h1 class="title" tabIndex={-1}>{t('history')}</h1>
        {tracker ? <Button onClick={() => lunara.editPeriod()}>{t('addPeriod')}</Button> : null}
      </div>
      {lengths || bleeding ? (
        <div class="facts">
          <Length label={t('cycleLength')} summary={lengths} />
          <Length label={t('bleedingLength')} summary={bleeding} />
        </div>
      ) : null}
      {cycles.length ? (
        <section class="history-chart">
          <h2 class="label">{t('historyChart')}</h2>
          <p class="muted small">{t('historyChartHelp')}</p>
          <Legend recorded={cycles.some((cycle) => !cycle.assumed)} assumed={cycles.some((cycle) => cycle.assumed)} expected={false} fertile={false} />
          {tracker ? <p class="muted small history-edit-hint">{t('historyEditHint')}</p> : null}
        <CycleBars
          cycles={cycles} runningDays={(daysSinceLastStart(periods, today) ?? 0) + 1} typicalLength={lengths?.median ?? null}
          {...(tracker ? { onSelect: (period) => lunara.editPeriod(period) } : {})}
        />
        </section>
      ) : (
        <p class="muted measure">{t(tracker ? 'historyEmpty' : 'historyEmptyPartner')}</p>
      )}
      {cycles.length ? <p class="limits small muted">{t('historyHelp')}</p> : null}
    </div>
  );
}

/** The middle value, because a single unusual cycle would distort an average. */
function Length({ label, summary }: { label: string; summary: LengthSummary | null }) {
  const { language, t } = useLunara();
  if (!summary) return null;
  const { count, shortest, longest } = summary;
  return (
    <section class="fact">
      <h2 class="label">{label}</h2>
      <p class="value">{t('typicalValue', { count: summary.median, days: formatNumber(summary.median, language) })}</p>
      <p class="muted">
        {shortest === longest ? t('lengthEqual', { count }) : t('lengthRange', { count, shortest, longest })}
      </p>
    </section>
  );
}

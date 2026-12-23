import { LONGEST_CYCLE, type RecordedCycle } from '../cycle/cycle-model';
import { formatDay, formatNumber } from '../i18n/format';
import type { PeriodEvent } from '../types';
import { useLunara } from './context';

/** A cycle that is still running has no length yet, so it is drawn up to today. */
interface CycleBarsProps {
  cycles: readonly RecordedCycle[];
  /** Days since the start of the cycle that still runs. */
  runningDays: number | null;
  typicalLength: number | null;
  onSelect?: (period: PeriodEvent) => void;
}

/** Every cycle to the same scale: the bleeding part filled, the rest as its length. */
export function CycleBars({ cycles, runningDays, typicalLength, onSelect }: CycleBarsProps) {
  const { language, state: { today }, t } = useLunara();
  const lengthOf = (cycle: RecordedCycle) => cycle.length ?? Math.max(runningDays ?? 0, cycle.bleedingDays);
  // A gap of half a year would press all real cycles together, so its bar is cut off.
  const longest = Math.max(28, typicalLength ?? 0, ...cycles.map(lengthOf).filter((length) => length <= LONGEST_CYCLE));
  const share = (days: number) => `${Math.min(1, days / longest) * 100}%`;

  return (
    <div class="bars">
      {typicalLength ? (
        <div class="bars-median small" aria-hidden="true">
          <span style={{ left: share(typicalLength), transform: `translateX(-${(typicalLength / longest) * 100}%)` }}>
            {t('typicalDays', { count: typicalLength, days: formatNumber(typicalLength, language) })}
          </span>
        </div>
      ) : null}
      <ol>
        {cycles.map((cycle, index) => {
          const { period, bleedingDays, assumed, length } = cycle;
          const gap = lengthOf(cycle) > LONGEST_CYCLE;
          const year = period.startDate.slice(0, 4);
          const newYear = year !== (cycles[index - 1]?.period.startDate ?? today).slice(0, 4);
          const start = formatDay(period.startDate, language, { today: period.startDate, short: true });
          const description = [
            t(assumed ? 'barAssumed' : 'barBleeding', {
              date: formatDay(period.startDate, language, { today }), count: bleedingDays,
            }),
            length === null
              ? t('barRunning', { count: lengthOf(cycle) })
              : t(gap ? 'barGap' : 'barLength', { count: length }),
          ].join(' ');
          const content = (
            <>
              <span class="bar-date small" aria-hidden="true">{start}</span>
              <span class="bar" aria-hidden="true">
                <span class={`bar-cycle${length === null ? ' running' : ''}${gap ? ' cut' : ''}`} style={{ width: share(lengthOf(cycle)) }} />
                <span class={`bar-bleeding${assumed ? ' assumed' : ''}`} style={{ width: share(bleedingDays) }} />
                {typicalLength ? <span class="bar-median" style={{ left: share(typicalLength) }} /> : null}
              </span>
              <span class="bar-length small tabular" aria-hidden="true">
                {length === null ? t('running') : t('days', { count: length })}
              </span>
            </>
          );
          return (
            <li key={period.id}>
              {newYear ? <p class="bars-year small">{year}</p> : null}
              {onSelect ? (
                <button type="button" class="bar-row" aria-label={`${description} ${t('edit')}`} onClick={() => onSelect(period)}>
                  {content}
                </button>
              ) : (
                <div class="bar-row">
                  <span class="visually-hidden">{description}</span>
                  {content}
                </div>
              )}
            </li>
          );
        })}
      </ol>
    </div>
  );
}

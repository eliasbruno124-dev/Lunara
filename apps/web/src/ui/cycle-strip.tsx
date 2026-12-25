import { useEffect, useRef } from 'preact/hooks';
import type { CycleStripDay } from '../cycle/cycle-model';
import { parseIsoDate } from '../date';
import { formatDay, formatMonth, weekdayNames } from '../i18n/format';
import { useLunara } from './context';
import { Legend } from './legend';

interface CycleStripProps {
  days: readonly CycleStripDay[];
  shown: number;
  describe: (day: CycleStripDay) => string;
  onExplore: (index: number | null) => void;
}

/** Dates in their actual weekdays, with one keyboard tab stop across the cycle. */
export function CycleStrip({ days, shown, describe, onExplore }: CycleStripProps) {
  const { language, t } = useLunara();
  const grid = useRef<HTMLDivElement>(null);
  const focusNext = useRef<string | null>(null);
  const todayIndex = days.findIndex((day) => day.position === 'today');
  const offset = (parseIsoDate(days[0]!.date).getUTCDay() + 6) % 7;
  const firstMonth = days[0]!.date.slice(0, 7);
  const lastMonth = days.at(-1)!.date.slice(0, 7);
  const range = firstMonth === lastMonth ? formatMonth(firstMonth, language) : `${formatMonth(firstMonth, language)} – ${formatMonth(lastMonth, language)}`;
  const weeks = Math.ceil((offset + days.length) / 7);

  useEffect(() => {
    if (!focusNext.current) return;
    grid.current?.querySelector<HTMLButtonElement>(`[data-cycle-date="${focusNext.current}"]`)?.focus();
    focusNext.current = null;
  });

  const move = (index: number) => {
    const next = Math.min(days.length - 1, Math.max(0, index));
    if (next === shown) return;
    focusNext.current = days[next]!.date;
    onExplore(next);
  };
  const keys: Record<string, (index: number) => number> = {
    ArrowLeft: (index) => index - 1,
    ArrowRight: (index) => index + 1,
    ArrowUp: (index) => index - 7,
    ArrowDown: (index) => index + 7,
    PageUp: (index) => index - 7,
    PageDown: (index) => index + 7,
    Home: () => 0,
    End: () => days.length - 1,
    Escape: () => todayIndex,
  };

  return (
    <div ref={grid} class="cycle-dates" role="group" aria-label={t('stripLabel')}>
      <div class="cycle-dates-head">
        <p class="label small">{t('stripLabel')}</p>
        <button type="button" class="link small cycle-today-reset" aria-label={t('showToday')} onClick={() => move(todayIndex)}>{t('today')}</button>
      </div>
      <div class="cycle-date-scroll">
      <table class="cycle-date-grid">
        <caption class="label small">{range}</caption>
        <thead><tr>{weekdayNames(language).map(({ short, long }) => <th key={long} scope="col" abbr={long}><span aria-hidden="true">{short}</span><span class="visually-hidden">{long}</span></th>)}</tr></thead>
        <tbody>{Array.from({ length: weeks }, (_, row) => <tr key={row}>{Array.from({ length: 7 }, (_, column) => {
          const index = row * 7 + column - offset;
          const day = days[index];
          if (!day) return <td key={column} />;
          const crossedMonth = index > 0 && day.date.slice(8) === '01';
          return <td key={column}>
            <button type="button" class={`cycle-date${day.position === 'today' ? ' is-today' : ''}${index === shown ? ' is-shown' : ''}`}
              data-cycle-date={day.date} tabIndex={index === shown ? 0 : -1} aria-pressed={index === shown}
              aria-label={describe(day)} {...(day.position === 'today' ? { 'aria-current': 'date' as const } : {})}
              onClick={() => onExplore(index)} onKeyDown={(event) => {
                const action = keys[event.key];
                if (!action) return;
                event.preventDefault();
                move(action(index));
              }}>
              <span>{Number(day.date.slice(8))}</span>
              {crossedMonth ? <span class="cycle-date-month" aria-hidden="true">{formatDay(day.date, language, { today: days[todayIndex]!.date, short: true }).replace(/^\d+\.?\s*/, '')}</span> : null}
              <span class={`cycle-date-mark${day.mark ? ` ${day.mark}` : ''}`} aria-hidden="true" />
            </button>
          </td>;
        })}</tr>)}</tbody>
      </table>
      </div>
      <Legend recorded={days.some((day) => day.mark === 'recorded')} assumed={days.some((day) => day.mark === 'assumed')}
        expected={days.some((day) => day.mark === 'expected')} fertile={days.some((day) => day.mark === 'fertile')} />
    </div>
  );
}

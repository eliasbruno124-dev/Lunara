import { useEffect, useRef } from 'preact/hooks';
import type { DayStatus } from '../cycle/cycle-model';
import { addDays, addMonths, calendarCells, monthDistance, parseIsoDate, type CalendarCell } from '../date';
import { formatMonth, formatWeekday, weekdayNames } from '../i18n/format';
import { useLunara } from './context';
import { Button, IconButton } from './controls';

const OLDEST_MONTH = -120;
const NEWEST_MONTH = 60;
const SWIPE_DISTANCE = 56;

interface MonthGridProps {
  month: string;
  /** Marked as chosen. Without a choice today is where the arrow keys start. */
  selected: string | null;
  statusOf: (date: string) => DayStatus;
  /** Everything about the day in words, for people who cannot see the marks. */
  describe: (date: string) => string;
  onSelect: (date: string) => void;
  onMonth: (month: string) => void;
}

function weeksOf(month: string): CalendarCell[][] {
  const cells = calendarCells(month);
  return Array.from({ length: cells.length / 7 }, (_, week) => cells.slice(week * 7, week * 7 + 7));
}

/** Same day in another month, or its last day if that month is shorter. */
function shiftMonth(date: string, offset: number): string {
  const month = addMonths(date.slice(0, 7), offset);
  const lastDay = calendarCells(month).filter((cell) => cell.day !== null).at(-1)!.isoDate!;
  const sameDay = `${month}-${date.slice(8)}`;
  return sameDay < lastDay ? sameDay : lastDay;
}

export function MonthGrid({ month, selected, statusOf, describe, onSelect, onMonth }: MonthGridProps) {
  const { language, state: { today }, t } = useLunara();
  const grid = useRef<HTMLTableElement>(null);
  const swipeStart = useRef<number | null>(null);
  const focusAfterRender = useRef<string | null>(null);
  const distance = monthDistance(today.slice(0, 7), month);
  const inMonth = (date: string | null): date is string => date?.slice(0, 7) === month;
  const tabStop = inMonth(selected) ? selected : inMonth(today) ? today : `${month}-01`;

  useEffect(() => {
    const date = focusAfterRender.current;
    if (!date) return;
    focusAfterRender.current = null;
    grid.current?.querySelector<HTMLButtonElement>(`[data-date="${date}"]`)?.focus();
  });

  const canShow = (target: string) => {
    const offset = monthDistance(today.slice(0, 7), target);
    return offset >= OLDEST_MONTH && offset <= NEWEST_MONTH;
  };
  const turn = (offset: number) => {
    const target = addMonths(month, offset);
    if (canShow(target)) onMonth(target);
  };
  const moveTo = (date: string) => {
    if (!canShow(date.slice(0, 7))) return;
    focusAfterRender.current = date;
    onSelect(date);
  };
  const keys: Record<string, (date: string) => string> = {
    ArrowLeft: (date) => addDays(date, -1),
    ArrowRight: (date) => addDays(date, 1),
    ArrowUp: (date) => addDays(date, -7),
    ArrowDown: (date) => addDays(date, 7),
    Home: (date) => addDays(date, -((parseIsoDate(date).getUTCDay() + 6) % 7)),
    End: (date) => addDays(date, 6 - ((parseIsoDate(date).getUTCDay() + 6) % 7)),
    PageUp: (date) => shiftMonth(date, -1),
    PageDown: (date) => shiftMonth(date, 1),
  };

  return (
    <div class="month">
      <div class="month-head">
        <h1 class="month-title" tabIndex={-1} aria-live="polite">{formatMonth(month, language)}</h1>
        <div class="month-turn">
          {month !== today.slice(0, 7) ? (
            <Button kind="quiet" label={t('showToday')} onClick={() => moveTo(today)}>{t('today')}</Button>
          ) : null}
          <IconButton icon="back" label={t('previousMonth')} disabled={distance <= OLDEST_MONTH} onClick={() => turn(-1)} />
          <IconButton icon="forward" label={t('nextMonth')} disabled={distance >= NEWEST_MONTH} onClick={() => turn(1)} />
        </div>
      </div>
      <table
        ref={grid} class="month-days" aria-label={formatMonth(month, language)}
        onPointerDown={(event) => {
          swipeStart.current = event.pointerType === 'touch' ? event.clientX : null;
        }}
        onPointerUp={(event) => {
          const start = swipeStart.current;
          swipeStart.current = null;
          if (start === null || Math.abs(event.clientX - start) < SWIPE_DISTANCE) return;
          turn(event.clientX < start ? 1 : -1);
        }}
      >
        <thead>
          <tr>
            {weekdayNames(language).map(({ short, long }) => (
              <th key={long} scope="col" abbr={long}><span aria-hidden="true">{short}</span><span class="visually-hidden">{long}</span></th>
            ))}
          </tr>
        </thead>
        <tbody>
          {weeksOf(month).map((week) => (
            <tr key={week.find((cell) => cell.isoDate)!.isoDate}>
              {week.map(({ isoDate, day }, column) => {
                if (!isoDate) return <td key={column} />;
                const { mark } = statusOf(isoDate);
                const joins = (neighbour: string) => mark !== null && inMonth(neighbour) && statusOf(neighbour).mark === mark;
                const shape = [
                  mark ?? '',
                  joins(addDays(isoDate, -1)) ? 'joins-previous' : '',
                  joins(addDays(isoDate, 1)) ? 'joins-next' : '',
                  isoDate === today ? 'is-today' : '',
                ].filter(Boolean).join(' ');
                return (
                  <td key={column}>
                    <button
                      type="button" class={`day ${shape}`} data-date={isoDate} tabIndex={isoDate === tabStop ? 0 : -1}
                      aria-pressed={isoDate === selected} aria-label={describe(isoDate)}
                      {...(isoDate === today ? { 'aria-current': 'date' as const } : {})}
                      title={formatWeekday(isoDate, language)}
                      onClick={() => onSelect(isoDate)}
                      onKeyDown={(event) => {
                        const target = keys[event.key]?.(isoDate);
                        if (!target) return;
                        event.preventDefault();
                        moveTo(target);
                      }}
                    >
                      <span class="day-number">{day}</span>
                    </button>
                  </td>
                );
              })}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

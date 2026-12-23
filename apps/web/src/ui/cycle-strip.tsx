import { useRef } from 'preact/hooks';
import type { CycleStripDay } from '../cycle/cycle-model';
import { formatDay, formatRange } from '../i18n/format';
import { useLunara } from './context';

/** Labels need this much of the width. Closer together, the outer one gives way to "today". */
const LABEL_SHARE = 0.2;

interface CycleStripProps {
  days: readonly CycleStripDay[];
  /** The day whose details are shown above the strip. */
  shown: number;
  describe: (day: CycleStripDay) => string;
  onExplore: (index: number | null) => void;
}

/**
 * One cell per day of the current cycle. Filled days are recorded, hatched
 * days are estimates. Pointer and arrow keys move through the days.
 */
export function CycleStrip({ days, shown, describe, onExplore }: CycleStripProps) {
  const { language, state: { today }, t } = useLunara();
  const cells = useRef<HTMLDivElement>(null);
  const todayIndex = days.findIndex((day) => day.position === 'today');
  const expected = days.filter((day) => day.mark === 'expected');
  const todayAt = (todayIndex + 0.5) / days.length;

  const dayAt = (clientX: number): number => {
    const { left, width } = cells.current!.getBoundingClientRect();
    return Math.min(days.length - 1, Math.max(0, Math.floor(((clientX - left) / width) * days.length)));
  };
  const move = (index: number) => onExplore(Math.min(days.length - 1, Math.max(0, index)));
  const keys: Record<string, () => void> = {
    ArrowLeft: () => move(shown - 1),
    ArrowDown: () => move(shown - 1),
    ArrowRight: () => move(shown + 1),
    ArrowUp: () => move(shown + 1),
    PageDown: () => move(shown - 7),
    PageUp: () => move(shown + 7),
    Home: () => move(0),
    End: () => move(days.length - 1),
    Escape: () => onExplore(null),
  };

  return (
    <div class="strip">
      <div
        ref={cells} class="strip-days" role="slider" tabIndex={0} aria-label={t('stripLabel')}
        aria-valuemin={1} aria-valuemax={days.length} aria-valuenow={shown + 1} aria-valuetext={describe(days[shown]!)}
        onPointerMove={(event) => {
          if (event.pointerType === 'mouse' || event.pressure > 0) onExplore(dayAt(event.clientX));
        }}
        onPointerDown={(event) => onExplore(dayAt(event.clientX))}
        onPointerLeave={(event) => {
          if (event.pointerType === 'mouse') onExplore(null);
        }}
        onBlur={() => onExplore(null)}
        onKeyDown={(event) => {
          const action = keys[event.key];
          if (!action) return;
          event.preventDefault();
          action();
        }}
      >
        {days.map((day, index) => (
          <span
            key={day.date}
            class={`strip-day ${day.position}${day.mark ? ` ${day.mark}` : ''}${index === shown ? ' shown' : ''}`}
          />
        ))}
      </div>
      <div class="strip-scale" aria-hidden="true">
        {todayAt > LABEL_SHARE ? <span class="strip-start">{formatDay(days[0]!.date, language, { today, short: true })}</span> : null}
        <span class="strip-today" style={{ left: `${todayAt * 100}%`, transform: `translateX(-${todayAt * 100}%)` }}>
          {t('today')}
        </span>
        {expected.length && todayAt < 1 - LABEL_SHARE * 1.4 ? (
          <span class="strip-end">
            {formatRange(expected[0]!.date, expected.at(-1)!.date, language, { today, short: true })}
          </span>
        ) : null}
      </div>
    </div>
  );
}

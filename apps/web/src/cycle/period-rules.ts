import { parseIsoDate } from '../date';
import { periodEndState, periodRangesOverlap, type PeriodDates } from '../period-end';
import type { PeriodEvent } from '../types';

export type PeriodProblem = 'startMissing' | 'startInFuture' | 'endBeforeStart' | 'endInFuture' | 'overlap';

function isDate(value: string): boolean {
  try {
    parseIsoDate(value);
    return true;
  } catch {
    return false;
  }
}

/** The same limits the server enforces, so a queued change is not refused days later. */
export function periodProblem(
  candidate: { id?: string; startDate: string; endDate: string | null },
  periods: readonly PeriodEvent[],
  today: string,
): PeriodProblem | null {
  const { startDate, endDate } = candidate;
  if (!isDate(startDate)) return 'startMissing';
  if (startDate > today) return 'startInFuture';
  if (endDate !== null && (!isDate(endDate) || endDate < startDate)) return 'endBeforeStart';
  if (endDate !== null && endDate > today) return 'endInFuture';
  const dates: PeriodDates = { startDate, endDate };
  const overlaps = periods.some((other) => other.id !== candidate.id && periodRangesOverlap(dates, other));
  return overlaps ? 'overlap' : null;
}

/** The period that is still running today, judged by its recorded or assumed end. */
export function ongoingPeriod(periods: readonly PeriodEvent[], today: string): PeriodEvent | null {
  return latestStarted(periods.filter((period) => periodEndState(period, today)?.ongoing));
}

/**
 * The latest period if nobody recorded its end and the five assumed days are
 * over. Older ones are left alone, asking about them would only annoy.
 */
export function periodWithAssumedEnd(periods: readonly PeriodEvent[], today: string): PeriodEvent | null {
  const latest = latestStarted(periods.filter((period) => periodEndState(period, today)));
  return latest && periodEndState(latest, today)?.assumedComplete ? latest : null;
}

function latestStarted(periods: readonly PeriodEvent[]): PeriodEvent | null {
  return periods.reduce<PeriodEvent | null>(
    (latest, period) => (latest && latest.startDate >= period.startDate ? latest : period),
    null,
  );
}

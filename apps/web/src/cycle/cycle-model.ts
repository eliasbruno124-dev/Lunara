import { calendarPredictionBand, calendarPredictionContains } from '../calendar-presentation';
import { addDays, daysBetween, isWithin } from '../date';
import { hasFertileEstimate } from '../fertility-presentation';
import { periodEndState } from '../period-end';
import type { PeriodEvent, Prediction } from '../types';

/**
 * What a day shows. "Assumed" days belong to a period without a recorded end,
 * "expected" and "fertile" are estimates.
 */
export type DayMark = 'recorded' | 'assumed' | 'expected' | 'fertile';

export interface DayStatus {
  /** The one mark that is drawn. A recorded entry wins over every estimate. */
  mark: DayMark | null;
  bleeding: 'recorded' | 'assumed' | null;
  expected: boolean;
  fertile: boolean;
}

/** Longer gaps are not one cycle but missing entries, a pregnancy or a pause. */
export const LONGEST_CYCLE = 90;
/** Beyond this the strip has no room for a visible cell per day. */
const LONGEST_STRIP = 60;

interface BleedingRange {
  from: string;
  to: string;
  /** The last day somebody actually vouched for. */
  recordedTo: string;
}

/** Projects the periods once, so that reading many days stays cheap. */
function bleedingRanges(periods: readonly PeriodEvent[], today: string): BleedingRange[] {
  return periods.flatMap((period) => {
    const state = periodEndState(period, today);
    if (!state) return [];
    return [{
      from: period.startDate,
      to: state.displayEndDate,
      recordedTo: state.assumedComplete ? period.startDate : state.displayEndDate,
    }];
  });
}

export function dayStatusReader(
  periods: readonly PeriodEvent[],
  prediction: Prediction | null,
  today: string,
): (date: string) => DayStatus {
  const ranges = bleedingRanges(periods, today);
  const band = calendarPredictionBand(prediction);
  const fertility = hasFertileEstimate(prediction) ? prediction : null;
  return (date) => {
    const range = ranges.find((candidate) => isWithin(date, candidate.from, candidate.to));
    const bleeding = range ? (date <= range.recordedTo ? 'recorded' : 'assumed') : null;
    const expected = calendarPredictionContains(date, band);
    const fertile = isWithin(date, fertility?.fertileWindowFrom, fertility?.fertileWindowTo);
    return {
      mark: bleeding ?? (expected ? 'expected' : fertile ? 'fertile' : null),
      bleeding,
      expected,
      fertile,
    };
  };
}

function startsUpTo(periods: readonly PeriodEvent[], date: string): string[] {
  return periods
    .filter((period) => !period.deletedAt && period.startDate <= date)
    .map((period) => period.startDate)
    .sort();
}

/** Day 1 is the first day of bleeding. Null where the entries do not say. */
export function cycleDayOf(periods: readonly PeriodEvent[], date: string): number | null {
  const start = startsUpTo(periods, date).at(-1);
  if (!start) return null;
  const day = daysBetween(start, date) + 1;
  return day <= LONGEST_CYCLE ? day : null;
}

export function daysSinceLastStart(periods: readonly PeriodEvent[], today: string): number | null {
  const start = startsUpTo(periods, today).at(-1);
  return start ? daysBetween(start, today) : null;
}

export interface CycleStripDay {
  date: string;
  cycleDay: number;
  mark: DayMark | null;
  position: 'past' | 'today' | 'ahead';
}

/**
 * The current cycle from its first day to today, or to the last day the next
 * period is expected to start. Only the start window is an estimate here.
 */
export function currentCycleStrip(
  periods: readonly PeriodEvent[],
  prediction: Prediction | null,
  today: string,
  expectedStart: { from: string; to: string } | null,
): CycleStripDay[] | null {
  const start = startsUpTo(periods, today).at(-1);
  if (!start) return null;
  const end = expectedStart && expectedStart.to > today ? expectedStart.to : today;
  const length = daysBetween(start, end) + 1;
  if (length > LONGEST_STRIP) return null;
  const statusOf = dayStatusReader(periods, prediction, today);
  return Array.from({ length }, (_, index) => {
    const date = addDays(start, index);
    const status = statusOf(date);
    const expected = expectedStart !== null && isWithin(date, expectedStart.from, expectedStart.to);
    return {
      date,
      cycleDay: index + 1,
      mark: status.bleeding ?? (expected ? 'expected' : status.fertile ? 'fertile' : null),
      position: date < today ? 'past' : date === today ? 'today' : 'ahead',
    };
  });
}

export interface RecordedCycle {
  period: PeriodEvent;
  bleedingDays: number;
  /** Nobody recorded the end, so the number of bleeding days is an assumption. */
  assumed: boolean;
  ongoing: boolean;
  /** Days until the next recorded start. Null for the cycle that still runs. */
  length: number | null;
}

/** Newest first. Every period opens one cycle. */
export function recordedCycles(periods: readonly PeriodEvent[], today: string): RecordedCycle[] {
  const started = periods
    .filter((period) => periodEndState(period, today) !== null)
    .sort((left, right) => right.startDate.localeCompare(left.startDate));
  return started.map((period, index) => {
    const state = periodEndState(period, today)!;
    const next = started[index - 1];
    return {
      period,
      bleedingDays: daysBetween(period.startDate, state.displayEndDate) + 1,
      assumed: state.assumedComplete,
      ongoing: state.ongoing,
      length: next ? daysBetween(period.startDate, next.startDate) : null,
    };
  });
}

function median(values: readonly number[]): number {
  const sorted = [...values].sort((left, right) => left - right);
  const middle = Math.floor(sorted.length / 2);
  return sorted.length % 2 ? sorted[middle]! : (sorted[middle - 1]! + sorted[middle]!) / 2;
}

export interface LengthSummary {
  count: number;
  median: number;
  shortest: number;
  longest: number;
}

function summarize(values: readonly number[]): LengthSummary | null {
  if (!values.length) return null;
  return {
    count: values.length,
    median: median(values),
    shortest: Math.min(...values),
    longest: Math.max(...values),
  };
}

/** Uses the same twelve intervals and limits as the forecast, see ALGORITHM.md. */
export function cycleLengths(periods: readonly PeriodEvent[], today: string): LengthSummary | null {
  const lengths = recordedCycles(periods, today)
    .flatMap((cycle) => (cycle.length === null ? [] : [cycle.length]))
    .slice(0, 12);
  return summarize(lengths.filter((length) => length >= 15 && length <= LONGEST_CYCLE));
}

/** Only recorded ends count. An assumed end would confirm itself. */
export function bleedingLengths(periods: readonly PeriodEvent[], today: string): LengthSummary | null {
  const lengths = recordedCycles(periods, today)
    .filter((cycle) => cycle.period.endDate !== null)
    .map((cycle) => cycle.bleedingDays)
    .slice(0, 12);
  return summarize(lengths.filter((length) => length <= 30));
}

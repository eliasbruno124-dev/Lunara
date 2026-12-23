import { daysBetween } from '../date';
import { hasCurrentFertileEstimate } from '../fertility-presentation';
import { predictionSummary } from '../prediction-freshness';
import type { PeriodEvent, Prediction, SpecialMode } from '../types';
import { cycleLengths, type LengthSummary } from './cycle-model';

export interface DateRange {
  from: string;
  to: string;
}

/** What Lunara can say about the next period, and if nothing, why. */
export type Forecast =
  | { kind: 'range'; range: DateRange; inDays: { from: number; to: number }; cycles: number; lengths: LengthSummary | null; wide: boolean }
  /** Unsent changes would alter the result, the old one would be misleading. */
  | { kind: 'recalculating' }
  | { kind: 'overdue' }
  | { kind: 'too-few-entries' }
  | { kind: 'too-irregular'; lengths: LengthSummary | null }
  | { kind: 'switched-off'; mode: SpecialMode | null }
  /** Nothing is known, or a partner is not told more. */
  | { kind: 'none' };

export function forecastOf(
  prediction: Prediction | null,
  periods: readonly PeriodEvent[],
  today: string,
  { pendingChanges = false, specialMode = null }: { pendingChanges?: boolean; specialMode?: SpecialMode | null } = {},
): Forecast {
  const summary = predictionSummary(prediction, today, pendingChanges);
  const lengths = cycleLengths(periods, today);
  if (summary.kind === 'current') {
    const cycles = prediction?.basedOnCycleCount ?? 0;
    return {
      kind: 'range',
      range: { from: summary.from, to: summary.to },
      inDays: { from: daysBetween(today, summary.from), to: daysBetween(today, summary.to) },
      cycles,
      // Older entries may be missing here, then the numbers would contradict each other.
      lengths: lengths?.count === cycles ? lengths : null,
      wide: prediction?.confidence === 'LOW' && cycles >= 3,
    };
  }
  if (pendingChanges) return { kind: 'recalculating' };
  if (summary.kind === 'stale') return { kind: 'overdue' };
  switch (prediction?.reason) {
    case 'INSUFFICIENT_DATA': return { kind: 'too-few-entries' };
    case 'UNRELIABLE_RANGE': return { kind: 'too-irregular', lengths };
    case 'SPECIAL_MODE': return { kind: 'switched-off', mode: specialMode };
    case 'PREDICTION_PAUSED': return { kind: 'switched-off', mode: null };
    default: return { kind: 'none' };
  }
}

export function fertileRange(prediction: Prediction | null, today: string, pendingChanges: boolean): DateRange | null {
  if (!prediction || !hasCurrentFertileEstimate(prediction, today, pendingChanges)) return null;
  return { from: prediction.fertileWindowFrom!, to: prediction.fertileWindowTo! };
}

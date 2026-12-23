import { parseIsoDate } from './date';
import type { Prediction } from './types';

export type PredictionSummary =
  | { kind: 'current'; from: string; to: string }
  | { kind: 'stale' | 'pending' | 'unavailable' };

/** A summary projection only: never change cached calendar/fertility data or infer withheld dates. */
export function predictionSummary(prediction: Prediction | null, referenceDate: string, pendingChanges = false): PredictionSummary {
  if (!prediction?.available) return { kind: prediction?.reason === 'STALE_HISTORY' ? 'stale' : 'unavailable' };
  const from = prediction.predictedStartFrom;
  const to = prediction.predictedStartTo;
  if (!from || !to) return { kind: 'unavailable' };
  try {
    for (const date of [from, to, referenceDate]) parseIsoDate(date);
  } catch { return { kind: 'unavailable' }; }
  if (to < from) return { kind: 'unavailable' };
  if (to < referenceDate) return { kind: 'stale' };
  if (pendingChanges) return { kind: 'pending' };
  return { kind: 'current', from, to };
}

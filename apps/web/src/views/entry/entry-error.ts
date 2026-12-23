import { ApiError, isTemporaryFailure } from '../../http';
import type { MessageKey } from '../../i18n';

/** Outages look the same everywhere, only refusals mean something different in every form. */
export function entryProblem(error: unknown, refusals: Partial<Record<number, MessageKey>>, fallback: MessageKey): MessageKey {
  if (!(error instanceof ApiError)) return fallback;
  if (error.status === 429) return 'tooManyAttempts';
  if (isTemporaryFailure(error)) return 'serverNotReachable';
  return refusals[error.status] ?? fallback;
}

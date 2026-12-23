import type { LunaraApi } from './api';
import { ApiError, isTemporaryFailure } from './http';
import type { Outbox } from './outbox';
import type { Refusal, SyncMutation, SyncResponse } from './types';

/** Where the changes wait. All tabs share it, so every step reads and writes at once. */
export interface SyncStorage {
  /** Works on the queue without anybody in between, and stores what comes out of it. */
  edit<Result>(work: (outbox: Outbox) => Result): Promise<Result>;
  /** Up to where the server has told its changes. */
  cursor(): Promise<string>;
  /** Takes over an answer and removes the change it confirms. */
  settle(delivered: SyncMutation, answer: SyncResponse): Promise<void>;
}

/** The same change arrived twice at once. The first request is still being worked on. */
function isStillProcessing({ message, status }: ApiError): boolean {
  return status === 409 && message.includes('already being processed');
}

function refusalOf({ currentVersion, reason, status }: ApiError): Refusal {
  if (status === 404) return { reason: 'DELETED' };
  // Up to 1.6.1 a server that knew a newer version only named that.
  if (currentVersion !== undefined && (!reason || reason === 'CHANGED')) return { reason: 'CHANGED', currentVersion };
  return { reason: reason && reason !== 'CHANGED' ? reason : 'UNKNOWN' };
}

/**
 * Sends the waiting changes one by one. A change that is not accepted steps aside, so that it does
 * not hold up the ones behind it. An outage and an ended session end the run with an exception.
 */
export async function sendChanges(api: Pick<LunaraApi, 'sync'>, storage: SyncStorage, force = false): Promise<void> {
  const held = new Set<string>();
  for (;;) {
    const change = await storage.edit((outbox) => outbox.take(held, force));
    if (!change) return;
    try {
      const answer = await api.sync(await storage.cursor(), change);
      const confirmed = answer?.results?.some(({ clientMutationId }) => clientMutationId === change.clientMutationId);
      if (!confirmed) throw new ApiError(502, 'The answer does not confirm the change');
      await storage.settle(change, answer);
    } catch (error) {
      // An ended session or a full disk has nothing to do with this change.
      if (!(error instanceof ApiError) || error.status === 401) throw error;
      const goesAgain = isTemporaryFailure(error) || isStillProcessing(error);
      await storage.edit((outbox) => (goesAgain ? outbox.postpone(change) : outbox.refuse(change, refusalOf(error))));
      // The next change would not get any further.
      if (isTemporaryFailure(error)) throw error;
      held.add(change.entityId);
    }
  }
}

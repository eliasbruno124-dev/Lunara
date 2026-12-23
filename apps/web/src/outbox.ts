import type { PeriodDates } from './period-end';
import type { PeriodEvent, PeriodMutationPayload, Refusal, SyncMutation } from './types';

const LONGEST_DELAY_MS = 5 * 60_000;

/** With these answers the server has not even stored a new period. */
const NEVER_STORED: readonly Refusal['reason'][] = ['SAME_DATE', 'OVERLAP', 'FUTURE_DATE'];

/** A period with a change that the server does not take. */
export interface RefusedPeriod extends PeriodDates {
  id: string;
  /** The change was to delete it. */
  deletes: boolean;
  reason: Refusal['reason'];
}

function isCreation({ operation, payload }: SyncMutation): boolean {
  return operation === 'UPSERT' && payload.version === undefined;
}

/** A change that never left the browser can still be replaced or dropped. */
function isUnsent({ sent, attemptCount }: SyncMutation): boolean {
  return !sent && attemptCount === 0;
}

function isDue({ nextAttemptAt }: SyncMutation): boolean {
  const delay = nextAttemptAt - Date.now();
  // None is longer than that, unless the clock was ahead when the attempt failed.
  return delay <= 0 || delay > LONGEST_DELAY_MS;
}

/** The version the server has once all of these have arrived. */
function versionAfter(confirmed: number, sent: readonly SyncMutation[]): number {
  return sent.reduce((version, { payload }) => Math.max(version, (payload.version ?? 0) + 1), confirmed);
}

/**
 * What this browser still has to tell the server. The changes of one period go one after the other,
 * each of them based on the version that the one before it leaves behind.
 */
export class Outbox {
  private queue: readonly SyncMutation[];

  constructor(
    /** The periods as the server has confirmed them. */
    private readonly confirmed: readonly PeriodEvent[],
    queue: readonly SyncMutation[] = [],
  ) {
    this.queue = [...queue].sort((left, right) => left.createdAt - right.createdAt);
  }

  /** In the order in which they are sent. */
  get changes(): readonly SyncMutation[] {
    return this.queue;
  }

  /** The confirmed periods with all changes on top, the newest first. */
  get periods(): PeriodEvent[] {
    const periods = new Map(this.confirmed.map((period) => [period.id, period]));
    for (const id of this.changedIds) {
      const dates = this.isDeleted(id) ? null : this.datesOf(id);
      if (dates) periods.set(id, { ...(periods.get(id) ?? { id, source: 'MANUAL' }), ...dates });
      else periods.delete(id);
    }
    return [...periods.values()].sort((left, right) => right.startDate.localeCompare(left.startDate));
  }

  /** How many changes go to the server on their own. */
  get waiting(): number {
    return this.queue.filter(({ entityId }) => !this.refusedChange(entityId)).length;
  }

  /** The periods somebody has to decide about, the newest first. */
  get refused(): RefusedPeriod[] {
    return [...this.changedIds].flatMap((id) => {
      const refusal = this.refusedChange(id)?.refusal;
      const dates = this.datesOf(id);
      return refusal && dates ? [{ id, ...dates, deletes: this.isDeleted(id), reason: refusal.reason }] : [];
    }).sort((left, right) => right.startDate.localeCompare(left.startDate));
  }

  add({ id, startDate, endDate }: PeriodDates & { id: string }): void {
    this.push('UPSERT', { id, startDate, endDate, source: 'MANUAL' });
  }

  /** `change` names what is different. Another tab may have changed the rest in the meantime. */
  change(id: string, change: Partial<PeriodDates>): void {
    const known = this.datesOf(id);
    if (!known || this.isDeleted(id)) throw new Error('The period does not exist any more');
    const dates = { ...known, ...change };
    const queued = this.changesOf(id);
    const refused = this.refusedChange(id);
    const last = queued.at(-1);
    if (refused) {
      // The server has taken nothing of it, so the corrected period takes its place.
      this.drop(queued);
      this.push('UPSERT', { ...refused.payload, ...dates });
    } else if (last && isUnsent(last)) {
      this.replace({ ...last, payload: { ...last.payload, ...dates } });
    } else {
      this.push('UPSERT', { id, version: versionAfter(this.confirmedVersion(id), queued), ...dates });
    }
  }

  remove(id: string): void {
    const queued = this.changesOf(id);
    const refused = this.refusedChange(id);
    const sent = refused ? [] : queued.filter((change) => !isUnsent(change));
    const version = refused ? refused.payload.version : versionAfter(this.confirmedVersion(id), sent);
    this.drop(queued.filter((change) => !sent.includes(change)));
    // The server has never heard of it, and does not have to hear of it now.
    if (version) this.push('DELETE', { id, version });
  }

  /** If another device has changed the period, this version becomes the next one after it. */
  sendAgain(id: string): void {
    const refused = this.refusedChange(id);
    if (!refused) return;
    const { refusal, ...change } = refused;
    const version = refusal?.currentVersion;
    if (version === undefined) {
      this.replace({ ...change, nextAttemptAt: 0 });
      return;
    }
    const deletes = this.isDeleted(id);
    const dates = this.datesOf(id);
    this.discard(id);
    this.push(deletes ? 'DELETE' : 'UPSERT', { id, version, ...(deletes ? {} : dates) });
  }

  /** Gives up everything about this period that has not reached the server. */
  discard(id: string): void {
    this.drop(this.changesOf(id));
  }

  /**
   * Two devices recorded the same period. The one on the server stays and gets the last day if only
   * this browser knows it. If both know a different one, somebody has to decide. Returns true if the
   * server has to hear of a last day.
   */
  joinTwins(): boolean {
    const handedOver = this.queue.filter(isCreation).map(({ entityId: id }) => {
      const own = this.datesOf(id);
      if (!own || this.isDeleted(id) || this.confirmed.some((period) => period.id === id)) return false;
      const twin = this.periods.find((period) => period.id !== id && period.startDate === own.startDate);
      if (!twin || (own.endDate && twin.endDate && own.endDate !== twin.endDate)) return false;
      this.discard(id);
      if (!own.endDate || twin.endDate) return false;
      this.change(twin.id, { endDate: own.endDate });
      return true;
    });
    return handedOver.includes(true);
  }

  /**
   * The next change to send. It is marked in the same step: from then on the server may have it, even
   * if the tab closes before the answer arrives.
   */
  take(held: ReadonlySet<string>, force: boolean): SyncMutation | undefined {
    const waiting = new Set(held);
    for (const change of this.queue) {
      if (!waiting.has(change.entityId) && !change.refusal && (force || isDue(change))) {
        const taken = { ...change, sent: true };
        this.replace(taken);
        return taken;
      }
      // Later changes of this period build on it and never overtake it.
      waiting.add(change.entityId);
    }
    return undefined;
  }

  /** Nobody has taken or refused it, so it goes again later. */
  postpone(change: SyncMutation): void {
    const attemptCount = change.attemptCount + 1;
    const delay = Math.min(LONGEST_DELAY_MS, 2_000 * 2 ** (attemptCount - 1));
    this.replace({ ...change, attemptCount, nextAttemptAt: Date.now() + delay });
  }

  /** The server does not take it. That needs no decision if the period is gone here as well as there. */
  refuse(change: SyncMutation, refusal: Refusal): void {
    const { entityId: id } = change;
    const gone = refusal.reason === 'DELETED' || (isCreation(change) && NEVER_STORED.includes(refusal.reason));
    if (gone && (this.isDeleted(id) || !this.datesOf(id))) this.discard(id);
    else this.replace({ ...change, refusal });
  }

  private get changedIds(): Set<string> {
    return new Set(this.queue.map(({ entityId }) => entityId));
  }

  private changesOf(id: string): SyncMutation[] {
    return this.queue.filter(({ entityId }) => entityId === id);
  }

  private refusedChange(id: string): SyncMutation | undefined {
    return this.changesOf(id).find(({ refusal }) => refusal);
  }

  private confirmedVersion(id: string): number {
    return this.confirmed.find((period) => period.id === id)?.version ?? 0;
  }

  private isDeleted(id: string): boolean {
    return this.changesOf(id).at(-1)?.operation === 'DELETE';
  }

  /** The dates with all changes, also of a period that is deleted here. Null if nobody knows them any more. */
  private datesOf(id: string): PeriodDates | null {
    const confirmed = this.confirmed.find((period) => period.id === id);
    const dates = this.changesOf(id).reduce<Partial<PeriodDates>>((known, { payload: { startDate, endDate } }) => ({
      ...known,
      ...(startDate === undefined ? {} : { startDate }),
      ...(endDate === undefined ? {} : { endDate }),
    }), confirmed ?? {});
    return dates.startDate === undefined ? null : { startDate: dates.startDate, endDate: dates.endDate ?? null };
  }

  private push(operation: SyncMutation['operation'], payload: PeriodMutationPayload): void {
    const { id, startDate, endDate } = payload;
    if (startDate && endDate && endDate < startDate) throw new Error('The period ends before it starts');
    this.queue = [...this.queue, {
      clientMutationId: crypto.randomUUID(),
      entityId: id,
      entityType: 'PERIOD',
      operation,
      payload,
      // Behind everything that waits already, even if the clock was set back in between.
      createdAt: Math.max(Date.now(), (this.queue.at(-1)?.createdAt ?? 0) + 1),
      attemptCount: 0,
      nextAttemptAt: 0,
    }];
  }

  /** Does nothing if the change is not there any more, for example because another tab has delivered it. */
  private replace(change: SyncMutation): void {
    this.queue = this.queue.map((queued) => (queued.clientMutationId === change.clientMutationId ? change : queued));
  }

  private drop(changes: readonly SyncMutation[]): void {
    this.queue = this.queue.filter((change) => !changes.includes(change));
  }
}

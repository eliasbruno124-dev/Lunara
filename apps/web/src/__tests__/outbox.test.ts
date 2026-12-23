import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { Outbox } from '../outbox';
import type { PeriodEvent, Refusal, SyncMutation } from '../types';

const NOTHING_HELD: ReadonlySet<string> = new Set();
const confirmed = (id: string, startDate: string, endDate: string | null = null, version = 3): PeriodEvent =>
  ({ id, startDate, endDate, source: 'MANUAL', version });

const september = confirmed('september', '2026-09-01', '2026-09-05');
const october = confirmed('october', '2026-10-01');

/** Sends the next change without an answer, as if the connection broke afterwards. */
const lose = (outbox: Outbox): SyncMutation => {
  const change = outbox.take(NOTHING_HELD, true)!;
  outbox.postpone(change);
  return change;
};
const refuseNext = (outbox: Outbox, refusal: Refusal) => outbox.refuse(outbox.take(NOTHING_HELD, true)!, refusal);
const payloads = ({ changes }: Outbox) => changes.map(({ operation, payload }) => ({ operation, ...payload }));
const dates = ({ periods }: Outbox) => periods.map(({ id, startDate, endDate }) => [id, startDate, endDate]);

beforeEach(() => vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-01T12:00:00Z') }));
afterEach(() => vi.useRealTimers());

describe('the periods with the waiting changes on top', () => {
  it('show new, corrected and deleted ones before the server knows of them', () => {
    const outbox = new Outbox([september, october]);
    outbox.add({ id: 'november', startDate: '2026-11-01', endDate: null });
    outbox.change('october', { endDate: '2026-10-06' });
    outbox.remove('september');
    expect(dates(outbox)).toEqual([['november', '2026-11-01', null], ['october', '2026-10-01', '2026-10-06']]);
    expect(outbox.waiting).toBe(3);
  });

  it('keep a correction in sight although another device has deleted the period', () => {
    const outbox = new Outbox([october]);
    outbox.change('october', { endDate: '2026-10-06' });
    expect(dates(new Outbox([], outbox.changes))).toEqual([['october', '2026-10-01', '2026-10-06']]);
  });

  it('leave out a correction of version 1.6.1 that does not tell the first day', () => {
    const outbox = new Outbox([october]);
    outbox.change('october', { endDate: '2026-10-06' });
    const [change] = outbox.changes;
    const { startDate: _startDate, ...payload } = change!.payload;
    expect(new Outbox([], [{ ...change!, payload }]).periods).toEqual([]);
  });

  it('never end before they start', () => {
    const outbox = new Outbox([september]);
    expect(() => outbox.change('september', { startDate: '2026-09-06' })).toThrow();
    expect(() => outbox.add({ id: 'new', startDate: '2026-11-02', endDate: '2026-11-01' })).toThrow();
    expect(outbox.changes).toEqual([]);
  });

  it('cannot be corrected once they are deleted', () => {
    const outbox = new Outbox([september]);
    outbox.remove('september');
    expect(() => outbox.change('september', { endDate: null })).toThrow();
    expect(() => outbox.change('unknown', { endDate: null })).toThrow();
  });
});

describe('a change that never left the browser', () => {
  it('takes further corrections with it', () => {
    const outbox = new Outbox([september]);
    outbox.add({ id: 'november', startDate: '2026-11-01', endDate: null });
    outbox.change('november', { endDate: '2026-11-04' });
    outbox.change('september', { endDate: '2026-09-06' });
    outbox.change('september', { endDate: null });
    expect(payloads(outbox)).toEqual([
      { operation: 'UPSERT', id: 'november', startDate: '2026-11-01', endDate: '2026-11-04', source: 'MANUAL' },
      { operation: 'UPSERT', id: 'september', version: 3, startDate: '2026-09-01', endDate: null },
    ]);
  });

  it('disappears together with its period', () => {
    const outbox = new Outbox([september]);
    outbox.add({ id: 'november', startDate: '2026-11-01', endDate: null });
    outbox.remove('november');
    expect(outbox.changes).toEqual([]);
    outbox.change('september', { endDate: null });
    outbox.remove('september');
    expect(payloads(outbox)).toEqual([{ operation: 'DELETE', id: 'september', version: 3 }]);
  });
});

describe('a change that the server may have', () => {
  it('stays as it was, and the next one builds on what it leaves behind', () => {
    const outbox = new Outbox([september]);
    outbox.change('september', { endDate: '2026-09-06' });
    const sent = lose(outbox);
    outbox.change('september', { endDate: '2026-09-07' });
    outbox.change('september', { startDate: '2026-08-31' });
    expect(outbox.changes[0]).toMatchObject({ clientMutationId: sent.clientMutationId, payload: sent.payload });
    expect(payloads(outbox)).toMatchObject([
      { version: 3, endDate: '2026-09-06' }, { version: 4, startDate: '2026-08-31', endDate: '2026-09-07' },
    ]);
  });

  it('is followed by the deletion of its period', () => {
    const outbox = new Outbox([]);
    outbox.add({ id: 'november', startDate: '2026-11-01', endDate: null });
    lose(outbox);
    outbox.change('november', { endDate: '2026-11-04' });
    outbox.remove('november');
    expect(payloads(outbox)).toMatchObject([{ operation: 'UPSERT', id: 'november' }, { operation: 'DELETE', id: 'november', version: 1 }]);
    expect(outbox.periods).toEqual([]);
  });

  it('of version 1.6.1 is recognized without the mark that tells so', () => {
    const { sent: _sent, ...older } = (() => {
      const outbox = new Outbox([september]);
      outbox.change('september', { endDate: '2026-09-06' });
      return lose(outbox);
    })();
    const outbox = new Outbox([september], [{ ...older, attemptCount: 1 }]);
    outbox.change('september', { endDate: '2026-09-07' });
    expect(outbox.changes).toHaveLength(2);
  });
});

describe('sending', () => {
  it('goes in the order of the entries, also if the clock is set back in between', () => {
    const outbox = new Outbox([]);
    for (const [index, id] of ['first', 'second', 'third'].entries()) {
      vi.setSystemTime(new Date(`2026-12-01T1${2 - index}:00:00Z`));
      outbox.add({ id, startDate: `2026-0${index + 1}-01`, endDate: null });
    }
    const restored = new Outbox([], [...outbox.changes].reverse());
    expect(restored.changes.map(({ entityId }) => entityId)).toEqual(['first', 'second', 'third']);
  });

  it('holds back what builds on a waiting change, and nothing else', () => {
    const outbox = new Outbox([september]);
    outbox.change('september', { endDate: '2026-09-06' });
    lose(outbox);
    outbox.change('september', { endDate: '2026-09-07' });
    outbox.add({ id: 'november', startDate: '2026-11-01', endDate: null });
    expect(outbox.take(NOTHING_HELD, false)).toMatchObject({ entityId: 'november', sent: true });
    expect(outbox.take(new Set(['september', 'november']), true)).toBeUndefined();
  });

  it('waits longer after every outage, but never longer than five minutes', () => {
    const outbox = new Outbox([september]);
    outbox.remove('september');
    const waited = Array.from({ length: 12 }, () => {
      lose(outbox);
      return outbox.changes[0]!.nextAttemptAt - Date.now();
    });
    expect(waited.slice(0, 4)).toEqual([2_000, 4_000, 8_000, 16_000]);
    expect(waited.at(-1)).toBe(300_000);
    expect(outbox.take(NOTHING_HELD, false)).toBeUndefined();
    vi.setSystemTime(Date.now() + 300_000);
    expect(outbox.take(NOTHING_HELD, false)).toBeDefined();
  });

  it('does not wait for a time that only exists because the clock was ahead', () => {
    const outbox = new Outbox([september]);
    outbox.remove('september');
    vi.setSystemTime(new Date('2030-01-01T00:00:00Z'));
    lose(outbox);
    vi.setSystemTime(new Date('2026-12-01T12:00:00Z'));
    expect(outbox.take(NOTHING_HELD, false)).toBeDefined();
  });
});

describe('a change that the server refuses', () => {
  const refusedByAnotherDevice = () => {
    const outbox = new Outbox([september]);
    outbox.change('september', { endDate: '2026-09-07' });
    refuseNext(outbox, { reason: 'CHANGED', currentVersion: 8 });
    return outbox;
  };

  it('needs a decision about its period, while the entry stays visible', () => {
    const outbox = refusedByAnotherDevice();
    expect(outbox.refused).toEqual([{ id: 'september', startDate: '2026-09-01', endDate: '2026-09-07', deletes: false, reason: 'CHANGED' }]);
    expect(outbox.waiting).toBe(0);
    expect(dates(outbox)).toEqual([['september', '2026-09-01', '2026-09-07']]);
    expect(outbox.take(NOTHING_HELD, true)).toBeUndefined();
  });

  it('goes on top of the version of the other device when it is sent again', () => {
    const outbox = refusedByAnotherDevice();
    outbox.sendAgain('september');
    expect(payloads(outbox)).toEqual([{ operation: 'UPSERT', id: 'september', version: 8, startDate: '2026-09-01', endDate: '2026-09-07' }]);
    expect(outbox).toMatchObject({ refused: [], waiting: 1 });
  });

  it('can also be a deletion', () => {
    const outbox = new Outbox([september]);
    outbox.remove('september');
    refuseNext(outbox, { reason: 'CHANGED', currentVersion: 8 });
    expect(outbox.refused).toMatchObject([{ id: 'september', deletes: true, startDate: '2026-09-01' }]);
    outbox.sendAgain('september');
    expect(payloads(outbox)).toEqual([{ operation: 'DELETE', id: 'september', version: 8 }]);
  });

  it('gives way to a correction, which is sent on its own', () => {
    const outbox = new Outbox([september]);
    outbox.add({ id: 'november', startDate: '2026-09-05', endDate: null });
    refuseNext(outbox, { reason: 'OVERLAP' });
    outbox.change('november', { startDate: '2026-11-01' });
    expect(payloads(outbox)).toEqual([{ operation: 'UPSERT', id: 'november', startDate: '2026-11-01', endDate: null, source: 'MANUAL' }]);
    expect(outbox).toMatchObject({ refused: [], waiting: 1 });
  });

  it('is given up together with everything that builds on it', () => {
    const outbox = new Outbox([september]);
    outbox.change('september', { endDate: '2026-09-06' });
    const change = outbox.take(NOTHING_HELD, true)!;
    outbox.change('september', { endDate: '2026-09-07' });
    outbox.refuse(change, { reason: 'CHANGED', currentVersion: 8 });
    expect(outbox.refused).toMatchObject([{ endDate: '2026-09-07' }]);
    outbox.discard('september');
    expect(outbox.changes).toEqual([]);
    expect(dates(outbox)).toEqual([['september', '2026-09-01', '2026-09-05']]);
  });

  it('is not worth a question if its period is gone on both sides', () => {
    const deletedThere = new Outbox([september]);
    deletedThere.remove('september');
    refuseNext(deletedThere, { reason: 'DELETED' });
    expect(deletedThere.changes).toEqual([]);

    const neverStored = new Outbox([]);
    neverStored.add({ id: 'november', startDate: '2026-11-01', endDate: null });
    const creation = lose(neverStored);
    neverStored.remove('november');
    neverStored.refuse(creation, { reason: 'SAME_DATE' });
    expect(neverStored.changes).toEqual([]);
  });

  it('of version 1.6.1 has no reason and is simply sent again', () => {
    const outbox = new Outbox([september]);
    outbox.change('september', { endDate: '2026-09-07' });
    const older = { ...outbox.changes[0]!, state: 'FAILED', lastError: 'Version conflict', attemptCount: 1, sent: true };
    expect(new Outbox([september], [older]).take(NOTHING_HELD, true)).toMatchObject({ entityId: 'september' });
  });
});

describe('the same period from two devices', () => {
  const own = (endDate: string | null) => {
    const outbox = new Outbox([]);
    outbox.add({ id: 'own', startDate: '2026-10-01', endDate });
    refuseNext(outbox, { reason: 'SAME_DATE' });
    return outbox.changes;
  };

  it('becomes one, and hands over a last day that only this browser knows', () => {
    const outbox = new Outbox([october], own('2026-10-05'));
    expect(outbox.joinTwins()).toBe(true);
    expect(payloads(outbox)).toEqual([{ operation: 'UPSERT', id: 'october', version: 3, startDate: '2026-10-01', endDate: '2026-10-05' }]);
    expect(dates(outbox)).toEqual([['october', '2026-10-01', '2026-10-05']]);
  });

  it.each([[null, '2026-10-05'], ['2026-10-05', '2026-10-05'], [null, null]])('needs no request if the server knows as much (%s, %s)', (here, there) => {
    const outbox = new Outbox([confirmed('october', '2026-10-01', there)], own(here));
    expect(outbox.joinTwins()).toBe(false);
    expect(outbox.changes).toEqual([]);
    expect(dates(outbox)).toEqual([['october', '2026-10-01', there]]);
  });

  it('stays a question if both know a different last day', () => {
    const outbox = new Outbox([confirmed('october', '2026-10-01', '2026-10-06')], own('2026-10-05'));
    expect(outbox.joinTwins()).toBe(false);
    expect(outbox.refused).toMatchObject([{ id: 'own', reason: 'SAME_DATE' }]);
  });
});

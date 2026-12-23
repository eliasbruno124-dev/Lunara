import { beforeEach, describe, expect, it, vi } from 'vitest';
import { AccountStorage, adoptAccount, endAccount, eraseAccount, storedAccount } from '../account-storage';
import { periodKey, settingsStore, transact } from '../db';
import { StaleIdentityError } from '../identity-epoch';
import type { PeriodEvent, SyncMutation, SyncResponse, UserIdentity } from '../types';
import { emptyDatabase, stored } from './support/database';
import { ALEX, KIM } from './support/fake-server';

const september: PeriodEvent = { id: 'september', startDate: '2026-09-01', endDate: '2026-09-05', source: 'MANUAL', version: 3 };
const october: PeriodEvent = { id: 'october', startDate: '2026-10-01', endDate: null, source: 'MANUAL', version: 1 };
const november = { id: 'november', startDate: '2026-11-01', endDate: null };

const answer = (contents: Partial<SyncResponse> = {}): SyncResponse => ({ cursor: '7', hasMore: false, results: [], changes: [], ...contents });

function storageOf(account: UserIdentity) {
  const onReplaced = vi.fn();
  return { storage: new AccountStorage(account, onReplaced), onReplaced };
}

async function idsOf(storage: AccountStorage): Promise<string[]> {
  return (await storage.read()).outbox.periods.map(({ id }) => id);
}

const { storage } = storageOf(ALEX);

beforeEach(async () => {
  await emptyDatabase();
  await adoptAccount(ALEX);
});

describe('the stored data of an account', () => {
  it('comes back as it was, also in the next tab', async () => {
    const prediction = { available: false, confidence: 'NONE', reason: 'NO_PERIOD_START' } as const;
    await storage.keep({ periods: [september, october], prediction, 'sync-cursor': '5', 'partner-tip': null });
    const { outbox, ...copies } = await storageOf(ALEX).storage.read();
    expect(copies).toMatchObject({ prediction, 'sync-cursor': '5', 'partner-tip': null });
    expect(outbox.periods).toEqual([october, september]);
  });

  it('holds exactly the periods of the last list, and leaves the ones of a vault alone', async () => {
    const local = { ...september, id: 'local', cacheScope: 'local' };
    await transact(['periods'], 'readwrite', async ({ periods }) => void periods.put(local, periodKey('local', 'local')));
    await storage.keep({ periods: [september, october] });
    await storage.keep({ periods: [october, { ...september, deletedAt: '2026-12-01T00:00:00.000Z' }] });
    await expect(idsOf(storage)).resolves.toEqual(['october']);
    await expect(stored('periods')).resolves.toContainEqual(local);
  });

  it('takes a new period of version 1.6.1 from the queue only', async () => {
    const { version: _version, ...unsent } = october;
    await storage.keep({ periods: [unsent] });
    await expect(idsOf(storage)).resolves.toEqual([]);
    await storage.edit((outbox) => outbox.add(october));
    await expect(idsOf(storage)).resolves.toEqual(['october']);
  });
});

describe('the queue of an account', () => {
  it('keeps the changes that two tabs make at the same time', async () => {
    const other = storageOf(ALEX).storage;
    await storage.keep({ periods: [september] });
    await Promise.all([
      storage.edit((outbox) => outbox.add(october)),
      other.edit((outbox) => outbox.change('september', { endDate: '2026-09-06' })),
      storage.edit((outbox) => outbox.add(november)),
      other.edit((outbox) => outbox.change('september', { startDate: '2026-08-31' })),
    ]);
    const { outbox } = await storage.read();
    expect(outbox.waiting).toBe(3);
    expect(outbox.periods).toMatchObject([november, { id: 'october' }, { startDate: '2026-08-31', endDate: '2026-09-06' }]);
  });

  it('stays as it was if a change is not possible', async () => {
    await expect(storage.edit((outbox) => {
      outbox.add(october);
      outbox.change('unknown', { endDate: null });
    })).rejects.toThrow();
    await expect(stored('mutations')).resolves.toEqual([]);
  });

  it('forgets a change in the same step in which its result is stored', async () => {
    await storage.keep({ periods: [september] });
    const [sent] = await storage.edit((outbox) => {
      outbox.add(october);
      outbox.remove('september');
      return outbox.changes;
    });
    await storage.settle(sent!, answer({
      results: [{ clientMutationId: sent!.clientMutationId, entity: { ...october, endDate: '2026-10-04' } }],
      changes: [
        { entityType: 'PeriodEvent', entityId: 'november', operation: 'CREATE', entity: { ...november, version: 1 } },
        { entityType: 'PeriodEvent', entityId: 'september', operation: 'DELETE', entity: null },
        { entityType: 'DailyLog', entityId: 'log', operation: 'UPDATE', entity: null },
      ],
    }));
    const { outbox, 'last-sync': lastSync } = await storage.read();
    expect(outbox.changes.map(({ operation }) => operation)).toEqual(['DELETE']);
    expect(outbox.periods).toMatchObject([november, { id: 'october', endDate: '2026-10-04' }]);
    expect(lastSync).toMatch(/^\d{4}-\d{2}-\d{2}T/u);
    await expect(storage.cursor()).resolves.toBe('7');
  });
});

describe('an account that takes the place of another one', () => {
  it('finds nothing of it, not even what was never sent', async () => {
    await storage.keep({ periods: [september], 'last-sync': '2026-12-01T00:00:00.000Z' });
    await storage.edit((outbox) => outbox.add(october));
    await adoptAccount(KIM);
    const { outbox, ...copies } = await storageOf(KIM).storage.read();
    expect(outbox.changes).toEqual([]);
    expect(outbox.periods).toEqual([]);
    expect(Object.values(copies).filter((copy) => copy !== undefined)).toEqual([]);
  });

  it.each([{ role: 'PARTNER' }, { householdId: 'home-3' }] as const)('starts anew also if it is the same person (%o)', async (change) => {
    await storage.edit((outbox) => outbox.add(october));
    await adoptAccount({ ...ALEX, ...change });
    await expect(stored('mutations')).resolves.toEqual([]);
  });

  it('finds everything if nothing but its name is different', async () => {
    await storage.edit((outbox) => outbox.add(october));
    await adoptAccount({ ...ALEX, displayName: 'Another name' });
    await expect(idsOf(storage)).resolves.toEqual(['october']);
    await expect(storedAccount()).resolves.toMatchObject({ displayName: 'Another name' });
  });

  it.each([
    ['reads', (own: AccountStorage) => own.read()], ['stores', (own: AccountStorage) => own.keep({ periods: [september] })],
    ['changes', (own: AccountStorage) => own.edit((outbox) => outbox.add(october))], ['sends', (own: AccountStorage) => own.cursor()],
    ['receives', (own: AccountStorage) => own.settle({ clientMutationId: 'sent' } as SyncMutation, answer({ results: [{ clientMutationId: 'sent', entity: september }] }))],
  ])('stops a tab that still %s for the previous one', async (_, step) => {
    const { storage: own, onReplaced } = storageOf(ALEX);
    await adoptAccount(KIM);
    await expect(step(own)).rejects.toThrow(StaleIdentityError);
    expect(onReplaced).toHaveBeenCalledTimes(1);
    await expect(Promise.all([stored('periods'), stored('mutations')])).resolves.toEqual([[], []]);
    await expect(storedAccount()).resolves.toEqual(KIM);
  });
});

describe('an account whose session has ended', () => {
  it('leaves nothing behind if everything has arrived', async () => {
    await storage.keep({ periods: [september], 'partner-tip': null, 'sync-cursor': '5' });
    await expect(endAccount(ALEX)).resolves.toBe(0);
    await expect(storedAccount()).resolves.toBeUndefined();
    await expect(stored('periods')).resolves.toEqual([]);
    await expect(settingsStore.get('sync-cursor')).resolves.toBeUndefined();
  });

  it('keeps only what the server does not have yet, together with its owner', async () => {
    await storage.keep({ periods: [september] });
    await storage.edit((outbox) => outbox.add(october));
    await expect(endAccount(ALEX)).resolves.toBe(1);
    await expect(storedAccount()).resolves.toEqual(ALEX);
    await expect(idsOf(storage)).resolves.toEqual(['october']);
  });

  it('still takes an entry that was just being saved', async () => {
    await endAccount(ALEX);
    const { storage: own, onReplaced } = storageOf(ALEX);
    await own.edit((outbox) => outbox.add(october));
    await expect(storedAccount()).resolves.toEqual(ALEX);
    await expect(idsOf(own)).resolves.toEqual(['october']);
    expect(onReplaced).not.toHaveBeenCalled();
  });

  it('takes nothing else any more', async () => {
    await endAccount(ALEX);
    await expect(storage.keep({ periods: [september] })).rejects.toThrow(StaleIdentityError);
    await expect(stored('periods')).resolves.toEqual([]);
  });

  it('is gone completely after signing out', async () => {
    await storage.keep({ periods: [september] });
    await storage.edit((outbox) => outbox.add(october));
    await eraseAccount(ALEX);
    await expect(storedAccount()).resolves.toBeUndefined();
    await expect(Promise.all([stored('periods'), stored('mutations')])).resolves.toEqual([[], []]);
  });

  it('does not touch the one that has signed in meanwhile', async () => {
    await adoptAccount(KIM);
    await storageOf(KIM).storage.keep({ periods: [september] });
    await expect(endAccount(ALEX)).resolves.toBe(0);
    await eraseAccount(ALEX);
    await expect(storedAccount()).resolves.toEqual(KIM);
    await expect(stored('periods')).resolves.toHaveLength(1);
  });
});

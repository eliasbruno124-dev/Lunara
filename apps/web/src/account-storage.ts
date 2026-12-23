import { deletePeriods, periodKey, requestResult, settingsStore, transact, type StoreName } from './db';
import { StaleIdentityError } from './identity-epoch';
import { Outbox } from './outbox';
import type { SyncStorage } from './sync';
import type {
  PartnerDashboard,
  PartnerTip,
  PeriodEvent,
  Prediction,
  SyncMutation,
  SyncResponse,
  UserIdentity,
} from './types';

/** What the server knows as well and sends again after the next sign-in. */
interface ServerCopies {
  prediction: Prediction;
  'partner-dashboard': PartnerDashboard;
  'partner-tip': PartnerTip | null;
  'sync-cursor': string;
  'last-sync': string;
}

const SERVER_COPIES = [
  'prediction', 'partner-dashboard', 'partner-tip', 'sync-cursor', 'last-sync',
] as const satisfies readonly (keyof ServerCopies)[];

/** Everything this browser knows about an account, as it was at one moment. */
export interface StoredData extends Partial<ServerCopies> {
  outbox: Outbox;
}

/** What has just come from the server. A list of periods replaces the previous one. */
type News = Partial<ServerCopies> & { user?: UserIdentity; periods?: readonly PeriodEvent[] };

const STORES = ['settings', 'periods', 'mutations'] as const satisfies readonly StoreName[];

type Stores = Readonly<Record<(typeof STORES)[number], IDBObjectStore>>;

/** Whose data it is. An account that becomes a partner moves to another household and starts anew. */
export function accountKey({ householdId, id, role }: UserIdentity): string {
  return [id, householdId, role].join('|');
}

async function ownerOf({ settings }: Stores): Promise<UserIdentity | undefined> {
  return requestResult<UserIdentity | undefined>(settings.get('user'));
}

async function outboxOf({ mutations, periods }: Stores): Promise<Outbox> {
  const [queue, stored] = await Promise.all([
    requestResult<SyncMutation[]>(mutations.getAll()),
    requestResult<Array<PeriodEvent & { cacheScope: string }>>(periods.getAll()),
  ]);
  const confirmed = stored
    // Without a version the server has never seen it. Up to 1.6.1 such a period was stored here as well as in the queue.
    .filter(({ cacheScope, deletedAt, version }) => cacheScope === 'server' && !deletedAt && version)
    .map(({ cacheScope: _scope, ...period }) => period);
  return new Outbox(confirmed, queue);
}

function putPeriod({ periods }: Stores, period: PeriodEvent): void {
  periods.put({ ...period, cacheScope: 'server' }, periodKey('server', period.id));
}

async function forget({ settings, periods }: Stores): Promise<void> {
  for (const name of SERVER_COPIES) settings.delete(name);
  await deletePeriods(periods, 'server');
}

/**
 * The part of the storage that belongs to one account. All tabs share it, so every step makes sure
 * that nobody else has signed in meanwhile. Nothing of one person ever reaches another one.
 */
export class AccountStorage implements SyncStorage {
  constructor(
    private readonly account: UserIdentity,
    /** Another tab signed out, or somebody signed in there. */
    private readonly onReplaced: () => void,
  ) {}

  read(): Promise<StoredData> {
    return this.step('readonly', async (stores) => {
      const copies = await Promise.all(SERVER_COPIES.map(async (name) =>
        [name, await requestResult(stores.settings.get(name))] as const));
      return { ...(Object.fromEntries(copies) as Partial<ServerCopies>), outbox: await outboxOf(stores) };
    });
  }

  keep({ periods, ...copies }: News): Promise<void> {
    return this.step('readwrite', async (stores) => {
      for (const [name, copy] of Object.entries(copies)) stores.settings.put(copy, name);
      if (!periods) return;
      await deletePeriods(stores.periods, 'server');
      for (const period of periods) putPeriod(stores, period);
    });
  }

  /**
   * If the session has ended in another tab meanwhile, the change still counts. It waits together
   * with its owner until the same account signs in again.
   */
  edit<Result>(work: (outbox: Outbox) => Result): Promise<Result> {
    return this.step('readwrite', async (stores, owner) => {
      const outbox = await outboxOf(stores);
      const before = new Map(outbox.changes.map((change) => [change.clientMutationId, change]));
      const result = work(outbox);
      const { changes } = outbox;
      for (const change of changes) {
        if (before.get(change.clientMutationId) !== change) stores.mutations.put(change, change.clientMutationId);
        before.delete(change.clientMutationId);
      }
      for (const dropped of before.keys()) stores.mutations.delete(dropped);
      if (!owner && changes.length) stores.settings.put(this.account, 'user');
      return result;
    }, { ownerless: true });
  }

  cursor(): Promise<string> {
    return this.step('readonly', async ({ settings }) =>
      (await requestResult<string | undefined>(settings.get('sync-cursor'))) ?? '0');
  }

  settle({ clientMutationId }: SyncMutation, { cursor, results, changes }: SyncResponse): Promise<void> {
    return this.step('readwrite', async (stores) => {
      for (const { id, entity, deleted } of results) {
        if (entity) putPeriod(stores, entity);
        else if (deleted && id) stores.periods.delete(periodKey('server', id));
      }
      for (const { entityType, entityId, entity, operation } of changes) {
        if (entityType !== 'PeriodEvent') continue;
        if (entity && operation !== 'DELETE') putPeriod(stores, entity);
        else stores.periods.delete(periodKey('server', entityId));
      }
      stores.settings.put(cursor, 'sync-cursor');
      stores.settings.put(new Date().toISOString(), 'last-sync');
      stores.mutations.delete(clientMutationId);
    });
  }

  private async step<Result>(
    mode: 'readonly' | 'readwrite',
    work: (stores: Stores, owner: UserIdentity | undefined) => Promise<Result>,
    { ownerless = false } = {},
  ): Promise<Result> {
    try {
      return await transact(STORES, mode, async (stores) => {
        const owner = await ownerOf(stores);
        const isOwn = owner ? accountKey(owner) === accountKey(this.account) : ownerless;
        if (!isOwn) throw new StaleIdentityError();
        return work(stores, owner);
      });
    } catch (error) {
      if (error instanceof StaleIdentityError) this.onReplaced();
      throw error;
    }
  }
}

/** Who is signed in here, or whose changes still wait. */
export function storedAccount(): Promise<UserIdentity | undefined> {
  return settingsStore.get<UserIdentity>('user');
}

/** Signs somebody in. Whatever belongs to another account goes in the same step. */
export function adoptAccount(account: UserIdentity): Promise<void> {
  return transact(STORES, 'readwrite', async (stores) => {
    const previous = await ownerOf(stores);
    if (!previous || accountKey(previous) !== accountKey(account)) {
      stores.mutations.clear();
      await forget(stores);
    }
    stores.settings.put(account, 'user');
    // From now on the browser opens with this account. A vault stays and can be opened after signing out.
    stores.settings.put(false, 'local-mode');
  });
}

/**
 * Ends a session that the server rejected. Its copy of the data goes. Changes that never arrived
 * exist nowhere else, so they stay with their owner. Returns how many there are.
 */
export function endAccount(account: UserIdentity): Promise<number> {
  return transact(STORES, 'readwrite', async (stores) => {
    const owner = await ownerOf(stores);
    if (!owner || accountKey(owner) !== accountKey(account)) return 0;
    await forget(stores);
    const unsent = await requestResult(stores.mutations.count());
    if (!unsent) stores.settings.delete('user');
    return unsent;
  });
}

/** Removes everything of an account from this browser, also what was never sent. */
export function eraseAccount(account: UserIdentity): Promise<void> {
  return transact(STORES, 'readwrite', async (stores) => {
    const owner = await ownerOf(stores);
    if (!owner || accountKey(owner) !== accountKey(account)) return;
    await forget(stores);
    stores.mutations.clear();
    stores.settings.delete('user');
  });
}

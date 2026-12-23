const DATABASE_NAME = 'lunara-web';
const DATABASE_VERSION = 1;

export type StoreName = 'settings' | 'periods' | 'mutations' | 'secrets';

let databasePromise: Promise<IDBDatabase> | undefined;

export function requestResult<T>(request: IDBRequest<T>): Promise<T> {
  return new Promise((resolve, reject) => {
    request.onsuccess = () => resolve(request.result);
    request.onerror = () => reject(request.error ?? new Error('IndexedDB request failed'));
  });
}

function transactionDone(transaction: IDBTransaction): Promise<void> {
  return new Promise((resolve, reject) => {
    transaction.oncomplete = () => resolve();
    transaction.onerror = () => reject(transaction.error ?? new Error('IndexedDB transaction failed'));
    transaction.onabort = () => reject(transaction.error ?? new Error('IndexedDB transaction aborted'));
  });
}

function openDatabase(): Promise<IDBDatabase> {
  if (databasePromise) return databasePromise;
  const forget = () => {
    databasePromise = undefined;
  };
  databasePromise = new Promise<IDBDatabase>((resolve, reject) => {
    const request = indexedDB.open(DATABASE_NAME, DATABASE_VERSION);
    request.onupgradeneeded = () => {
      const database = request.result;
      for (const store of ['settings', 'periods', 'mutations', 'secrets'] satisfies StoreName[]) {
        if (!database.objectStoreNames.contains(store)) database.createObjectStore(store);
      }
    };
    request.onsuccess = () => {
      // Browsers close a connection now and then, for example in a tab that slept for long.
      request.result.onclose = forget;
      resolve(request.result);
    };
    request.onerror = () => reject(request.error ?? new Error('IndexedDB could not be opened'));
  });
  databasePromise.catch(forget);
  return databasePromise;
}

/**
 * Reads and writes in one step: nobody gets in between, and if `work` fails, nothing of it stays.
 * It must not wait for anything but these stores, because the browser ends an idle transaction.
 */
export async function transact<Name extends StoreName, Result>(
  names: readonly Name[],
  mode: 'readonly' | 'readwrite',
  work: (stores: Readonly<Record<Name, IDBObjectStore>>) => Promise<Result>,
): Promise<Result> {
  const transaction = (await openDatabase()).transaction(names, mode);
  const done = transactionDone(transaction);
  const stores = Object.fromEntries(names.map((name) => [name, transaction.objectStore(name)]));
  try {
    const result = await work(stores as Record<Name, IDBObjectStore>);
    await done;
    return result;
  } catch (error) {
    done.catch(() => undefined);
    try {
      transaction.abort();
    } catch {
      // A failed request has ended the transaction already.
    }
    throw error;
  }
}

function store(name: StoreName) {
  return {
    get: <T>(key: string) => transact([name], 'readonly', (stores) => requestResult<T | undefined>(stores[name].get(key))),
    put: (key: string, value: unknown) => transact([name], 'readwrite', (stores) => requestResult(stores[name].put(value, key))),
    delete: (key: string) => transact([name], 'readwrite', (stores) => requestResult(stores[name].delete(key))),
  };
}

export const settingsStore = store('settings');
export const secretStore = store('secrets');

export type PeriodScope = 'server' | 'local';

/** Periods of the server and unencrypted ones of early versions share a store, told apart by their key. */
export function periodKey(scope: PeriodScope, id: string): string {
  return `${scope}:${id}`;
}

export async function deletePeriods(periods: IDBObjectStore, scope: PeriodScope): Promise<void> {
  for (const key of await requestResult(periods.getAllKeys())) {
    if (typeof key === 'string' && key.startsWith(periodKey(scope, ''))) periods.delete(key);
  }
}

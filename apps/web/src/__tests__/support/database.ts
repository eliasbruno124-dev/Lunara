import 'fake-indexeddb/auto';
import { requestResult, transact, type StoreName } from '../../db';

const STORES = ['settings', 'periods', 'mutations', 'secrets'] as const satisfies readonly StoreName[];

export function emptyDatabase(): Promise<void> {
  return transact(STORES, 'readwrite', async (stores) => {
    for (const name of STORES) stores[name].clear();
  });
}

export function stored(store: StoreName): Promise<unknown[]> {
  return transact([store], 'readonly', (stores) => requestResult(stores[store].getAll()));
}

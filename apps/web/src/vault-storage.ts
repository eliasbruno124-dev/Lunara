import { deletePeriods, requestResult, secretStore, settingsStore, transact } from './db';
import { defaultPortableExtras, type PortableBackupExtras } from './backup';
import type { LocalVaultEnvelope, LocalVaultState } from './local-vault';
import type { PeriodEvent, UserIdentity } from './types';

const VAULT = 'local-vault-v1';

/** Early versions kept the same data without encryption. */
const UNENCRYPTED = ['local-user', 'local-prediction', 'portable-backup-extras'] as const;

export function storedVault(): Promise<LocalVaultEnvelope | undefined> {
  return secretStore.get<LocalVaultEnvelope>(VAULT);
}

/**
 * Stores the next version of the vault, or the first one after `null`. False if another tab has
 * changed, created or erased it since `previous` was read. Then its version stays.
 */
export function replaceVault(previous: LocalVaultEnvelope | null, next: LocalVaultEnvelope): Promise<boolean> {
  return transact(['settings', 'periods', 'secrets'], 'readwrite', async ({ settings, periods, secrets }) => {
    const stored = await requestResult<LocalVaultEnvelope | undefined>(secrets.get(VAULT));
    // Every version is encrypted with a number of its own.
    if (stored?.cipher.iv !== previous?.cipher.iv) return false;
    secrets.put(next, VAULT);
    for (const name of UNENCRYPTED) settings.delete(name);
    await deletePeriods(periods, 'local');
    return true;
  });
}

export function eraseVault(): Promise<void> {
  return transact(['settings', 'periods', 'secrets'], 'readwrite', async ({ settings, periods, secrets }) => {
    for (const name of ['local-mode', ...UNENCRYPTED]) settings.delete(name);
    secrets.delete(VAULT);
    await deletePeriods(periods, 'local');
  });
}

/** What an early version has left without encryption. Creating the vault takes it over once. */
export async function unencryptedContents(): Promise<LocalVaultState> {
  const extras = (await settingsStore.get<PortableBackupExtras>('portable-backup-extras')) ?? defaultPortableExtras();
  const user = await settingsStore.get<UserIdentity>('local-user');
  const periods = await transact(['periods'], 'readonly', (stores) =>
    requestResult<Array<PeriodEvent & { cacheScope: string }>>(stores.periods.getAll()));
  return {
    periods: periods.filter(({ cacheScope, deletedAt }) => cacheScope === 'local' && !deletedAt),
    extras: user?.displayName ? { ...extras, settings: { ...extras.settings, displayName: user.displayName } } : extras,
  };
}

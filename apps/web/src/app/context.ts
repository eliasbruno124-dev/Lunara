import type { AccountStorage } from '../account-storage';
import type { LunaraApi } from '../api';
import type { MessageKey } from '../i18n';
import type { IdentityEpochCoordinator } from '../identity-epoch';
import type { UserIdentity } from '../types';
import type { AppState, ToastState } from './state';
import type { Store } from './store';
import type { Tabs } from './tabs';

export type Announce = (message: MessageKey, details?: Pick<ToastState, 'values' | 'undo'>) => void;

/** What every part of the application core shares. */
export interface AppContext {
  readonly store: Store<AppState>;
  readonly api: LunaraApi;
  /** Guards asynchronous work of one account against a switch to another one. */
  readonly identities: IdentityEpochCoordinator;
  readonly tabs: Tabs;
  readonly announce: Announce;
  /** What this browser keeps for an account. */
  readonly storageOf: (account: UserIdentity) => AccountStorage;
}

/** The signed-in tracker, unless the data lives in this browser only. */
export function serverTracker({ user, localMode }: AppState): UserIdentity | null {
  return user?.role === 'TRACKER' && !localMode ? user : null;
}

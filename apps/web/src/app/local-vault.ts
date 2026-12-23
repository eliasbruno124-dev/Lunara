import { assertImportSize, decryptPortableBackup, defaultPortableExtras, encryptPortableBackup } from '../backup';
import { settingsStore } from '../db';
import { calculateLocalPrediction } from '../local-prediction';
import { LocalVaultSession, type LocalVaultEnvelope, type LocalVaultState } from '../local-vault';
import { LocalVaultCoordinator, type VaultWriteGuard } from '../local-vault-coordinator';
import type { UserIdentity } from '../types';
import { eraseVault, replaceVault, storedVault, unencryptedContents } from '../vault-storage';
import type { AppContext } from './context';
import { accountLanguage, type Preferences } from './preferences';
import { signedOutState, type ThemePreference } from './state';

/** An open vault locks itself after this time without any input. */
const IDLE_LOCK_MS = 15 * 60_000;
/** Without a file picker in front of it, it locks as soon as the page is hidden. */
const FILE_CHOICE_MS = 5 * 60_000;

/** This browser has a vault already, for example because another tab was faster. */
export class VaultExistsError extends Error {
  constructor() {
    super('This browser has a vault already');
    this.name = 'VaultExistsError';
  }
}

/** Keeps all data in this browser, encrypted with a passphrase that is never stored. */
export class LocalVault {
  private readonly session = new LocalVaultSession();
  private readonly coordinator = new LocalVaultCoordinator();
  /** The stored version that is on the screen. Another tab may have replaced it since. */
  private shown: LocalVaultEnvelope | null = null;
  private lockTimer: number | null = null;
  private awaitingFile = false;

  constructor(
    private readonly context: AppContext,
    private readonly preferences: Preferences,
  ) {}

  get busy(): boolean {
    return this.coordinator.busy;
  }

  async detect(): Promise<void> {
    this.context.store.update({ vaultExists: Boolean(await storedVault()) });
  }

  async create(passphrase: string): Promise<void> {
    const generation = this.beginOpening();
    const contents = await unencryptedContents();
    const envelope = await this.session.create(passphrase, contents);
    this.assertStillOpening(generation);
    if (!(await replaceVault(null, envelope))) {
      this.session.lock();
      await this.detect();
      throw new VaultExistsError();
    }
    await this.rememberMode();
    this.assertStillOpening(generation);
    this.show(contents, envelope);
    this.tellOthers();
    await navigator.storage?.persist?.().catch(() => false);
  }

  async unlock(passphrase: string): Promise<void> {
    const generation = this.beginOpening();
    const envelope = await storedVault();
    if (!envelope) {
      await this.detect();
      throw new Error('Local vault is missing');
    }
    const contents = await this.session.unlock(passphrase, envelope);
    this.assertStillOpening(generation);
    await this.rememberMode();
    this.assertStillOpening(generation);
    this.show(contents, envelope);
  }

  lock(): void {
    const { localMode } = this.context.store.state;
    if (!localMode && !this.session.unlocked) return;
    this.coordinator.invalidate();
    this.forgetContents();
  }

  /** Called on every input, so the vault only locks when nobody uses it. */
  postponeLock(): void {
    this.awaitingFile = false;
    this.lockAfter(IDLE_LOCK_MS);
  }

  /** The system is asked for a file, or the answer has arrived. On phones the picker hides the page. */
  awaitFile(waiting: boolean): void {
    this.awaitingFile = waiting;
  }

  /** Somebody has turned to something else. */
  pageHidden(): void {
    if (this.awaitingFile) this.lockAfter(FILE_CHOICE_MS);
    else this.lock();
  }

  /**
   * Encrypts and stores first, and only then shows the new contents. If another tab was faster, the
   * change is made to what that one has stored.
   */
  async save(change: (contents: LocalVaultState) => LocalVaultState): Promise<void> {
    try {
      await this.coordinator.write(async (assertCurrent) => {
        for (;;) {
          const { periods, vaultExtras: extras } = this.context.store.state;
          const contents = change({ periods, extras });
          const envelope = await this.session.seal(contents);
          assertCurrent();
          const stored = await replaceVault(this.shown, envelope);
          assertCurrent();
          if (stored) {
            this.show(contents, envelope);
            return;
          }
          await this.catchUp(assertCurrent);
        }
      });
      this.tellOthers();
    } finally {
      this.postponeLock();
    }
  }

  /** Another tab has changed, created or deleted the vault. */
  async follow(): Promise<void> {
    const { store } = this.context;
    await this.detect();
    if (!store.state.vaultExists) {
      this.lock();
      if (store.state.localMode) this.forgetMode();
      return;
    }
    // A write that is running notices it on its own.
    if (!this.session.unlocked || this.coordinator.busy) return;
    await this.coordinator.write((assertCurrent) => this.catchUp(assertCurrent)).catch(() => undefined);
  }

  async saveTheme(theme: ThemePreference): Promise<void> {
    if (!this.session.unlocked) return;
    await this.save(({ periods, extras }) => ({
      periods,
      extras: { ...extras, settings: { ...extras.settings, useSystemTheme: theme === 'system', darkMode: theme === 'dark' } },
    }));
  }

  /** The day changed, so the forecast may have expired. */
  recalculate(today: string): void {
    const { periods, vaultExtras } = this.context.store.state;
    if (!this.session.unlocked) return;
    this.context.store.update({ prediction: calculateLocalPrediction(periods, today, vaultExtras.profile) });
  }

  async exportBackup(passphrase: string): Promise<string> {
    const { periods, theme, vaultExtras } = this.context.store.state;
    const backup = await encryptPortableBackup(periods, passphrase, {
      ...vaultExtras,
      settings: { ...vaultExtras.settings, useSystemTheme: theme === 'system', darkMode: theme === 'dark' },
    });
    return JSON.stringify(backup);
  }

  async readBackup(file: File, passphrase: string): Promise<LocalVaultState> {
    assertImportSize(file);
    const { periods, profile, settings, dailyLogs } = await decryptPortableBackup(await file.text(), passphrase);
    return { periods, extras: { profile, settings, dailyLogs } };
  }

  async erase(): Promise<void> {
    const { store } = this.context;
    try {
      await this.coordinator.delete(eraseVault, () => this.forgetContents());
      this.forgetMode();
      this.tellOthers();
    } catch (error) {
      store.update({ localMode: (await settingsStore.get<boolean>('local-mode')) ?? false });
      await this.detect();
      throw error;
    }
  }

  private beginOpening(): number {
    if (this.coordinator.busy) throw new Error('Local vault is busy');
    return this.coordinator.invalidate();
  }

  /** Hiding the page while the key is derived must not leave an open vault behind. */
  private assertStillOpening(generation: number): void {
    if (document.visibilityState !== 'hidden' && this.coordinator.isCurrent(generation) && this.session.unlocked) return;
    this.session.lock();
    throw new Error('Opening the local vault was interrupted');
  }

  /** From now on the browser opens with the vault and not with an account. */
  private async rememberMode(): Promise<void> {
    await settingsStore.put('local-mode', true);
    this.context.store.update({ localMode: true, vaultExists: true });
  }

  private forgetMode(): void {
    this.context.store.update({ localMode: false, vaultExists: false, entry: 'server' });
  }

  /** Reads what another tab has stored. If that cannot be opened here, nothing stays on the screen. */
  private async catchUp(assertCurrent: VaultWriteGuard): Promise<void> {
    try {
      const envelope = await storedVault();
      const contents = await this.session.read(envelope);
      assertCurrent();
      this.show(contents, envelope!);
    } catch (error) {
      this.lock();
      await this.detect();
      throw error;
    }
  }

  private show(contents: LocalVaultState, envelope: LocalVaultEnvelope): void {
    const { store } = this.context;
    const { periods, extras } = contents;
    const user: UserIdentity = {
      id: 'local-solo',
      username: 'local',
      displayName: extras.settings.displayName,
      preferredLanguage: accountLanguage(store.state.language),
      role: 'TRACKER',
      householdId: 'local-device',
    };
    const opened = store.state.user === null;
    this.shown = envelope;
    store.update({
      ...(opened ? { ...signedOutState(), screen: 'today', settingsSection: null } : {}),
      user,
      periods: [...periods].sort((left, right) => right.startDate.localeCompare(left.startDate)),
      vaultExtras: extras,
      prediction: calculateLocalPrediction(periods, store.state.today, extras.profile),
    });
    this.preferences.setTheme(extras.settings.useSystemTheme ? 'system' : extras.settings.darkMode ? 'dark' : 'light');
    this.postponeLock();
  }

  private tellOthers(): void {
    this.context.tabs.tell({ kind: 'vault' });
  }

  private forgetContents(): void {
    this.clearLockTimer();
    this.session.lock();
    this.shown = null;
    this.context.store.update({
      ...signedOutState(),
      vaultExtras: defaultPortableExtras(),
      entry: 'local',
      entryProblem: null,
    });
  }

  private lockAfter(delay: number): void {
    if (!this.session.unlocked) return;
    this.clearLockTimer();
    this.lockTimer = window.setTimeout(() => this.lock(), delay);
  }

  private clearLockTimer(): void {
    if (this.lockTimer !== null) window.clearTimeout(this.lockTimer);
    this.lockTimer = null;
  }
}

import { accountKey, AccountStorage, storedAccount } from '../account-storage';
import { LunaraApi } from '../api';
import { todayIso } from '../date';
import { settingsStore } from '../db';
import { IdentityEpochCoordinator } from '../identity-epoch';
import { captureInvitationHash } from '../invitation-link';
import type { Language } from '../types';
import { Companion } from './companion';
import type { Announce, AppContext } from './context';
import { CycleSettings } from './cycle-settings';
import { LocalVault } from './local-vault';
import { Navigation } from './navigation';
import { PartnerLink } from './partner-link';
import { PeriodBook } from './period-book';
import { Preferences, storedLanguage, storedTheme } from './preferences';
import { ServerAccount } from './server-account';
import { ServerData } from './server-data';
import { initialState, type AppState, type BeforeInstallPromptEvent, type DialogState, type ThemePreference } from './state';
import { Store } from './store';
import { Tabs, type TabNews } from './tabs';

const UPDATE_INTERVAL_MS = 60_000;
const TOAST_MS = 6_000;
/** Taking something back needs a moment more than reading. */
const UNDO_MS = 10_000;

/** The application without its surface: state, rules and everything that talks to the outside. */
export class Lunara {
  readonly store: Store<AppState>;
  readonly navigation: Navigation;
  readonly account: ServerAccount;
  readonly data: ServerData;
  readonly vault: LocalVault;
  readonly periods: PeriodBook;
  readonly partner: PartnerLink;
  readonly cycle: CycleSettings;
  readonly companion: Companion;

  private readonly preferences: Preferences;
  private toastTimer: number | null = null;
  private toastCount = 0;
  private startWithPeriod = false;

  constructor(private readonly reloadPage = () => window.location.reload()) {
    this.store = new Store(initialState(storedLanguage(), storedTheme()));
    const api = new LunaraApi(window.location.origin, {
      onReplaced: () => this.reload(),
      onEnded: () => void this.account.expire(),
    });
    const context: AppContext = {
      store: this.store,
      api,
      identities: new IdentityEpochCoordinator(),
      tabs: new Tabs((news) => this.hear(news)),
      announce: this.announce,
      storageOf: (account) => new AccountStorage(account, () => {
        if (this.identity === accountKey(account)) this.reload();
      }),
    };
    this.navigation = new Navigation(this.store);
    this.preferences = new Preferences(this.store, api);
    this.account = new ServerAccount(context, this.preferences, () => this.data);
    this.data = new ServerData(context, this.account);
    this.vault = new LocalVault(context, this.preferences);
    this.periods = new PeriodBook(context, this.vault, this.data);
    this.partner = new PartnerLink(context, this.account, this.data);
    this.cycle = new CycleSettings(context, this.vault, this.data);
    this.companion = new Companion(context);
    this.preferences.apply();
  }

  async start(): Promise<void> {
    this.listen();
    this.readAddress();
    await this.vault.detect();
    const localMode = (await settingsStore.get<boolean>('local-mode')) ?? false;
    await this.preferences.keepLegacyLanguage(async () =>
      localMode || this.store.state.vaultExists || Boolean(await storedAccount()));
    this.partner.usePendingInvitation();
    // An invitation is an explicit request to use the server. The vault stays
    // untouched, and the switch is only remembered once it was accepted.
    if (localMode && !this.store.state.invitationCode) {
      this.store.update({ localMode: true, entry: 'local', starting: false });
      return;
    }
    const meta = this.account.loadMeta();
    await this.account.restore();
    this.navigation.rememberStart();
    if (this.store.state.user) await this.data.showStored();
    else await meta;
    this.store.update({ starting: false });
    this.openRequestedDialog();
    await this.data.update();
  }

  /** The new version is active in the background and shows up with the next reload. */
  updateReady(): void {
    this.store.update({ updateReady: true });
  }

  /** Starts from what is stored now. */
  reload(): void {
    this.reloadPage();
  }

  open(dialog: DialogState): void {
    this.store.update({ dialog });
  }

  /** Records or corrects a period. Without details it asks for a new one from today. */
  editPeriod(period: (DialogState & { kind: 'period' })['period'] = null, startDate = this.store.state.today): void {
    this.open({ kind: 'period', period, startDate });
  }

  closeDialog(): void {
    this.store.update({ dialog: null });
  }

  announce: Announce = (message, details = {}) => {
    this.dismissToast();
    this.toastCount += 1;
    this.store.update({ toast: { id: this.toastCount, message, ...details } });
    this.toastTimer = window.setTimeout(() => this.dismissToast(), details.undo ? UNDO_MS : TOAST_MS);
  };

  dismissToast(): void {
    if (this.toastTimer !== null) window.clearTimeout(this.toastTimer);
    this.toastTimer = null;
    if (this.store.state.toast) this.store.update({ toast: null });
  }

  async setLanguage(language: Language): Promise<void> {
    this.preferences.setLanguage(language);
    // Tips and questions come from the server in the language of the account.
    if (this.store.state.user && !this.store.state.localMode) await this.data.update();
  }

  async setTheme(theme: ThemePreference): Promise<void> {
    this.preferences.setTheme(theme);
    if (!this.store.state.localMode) return;
    try {
      await this.vault.saveTheme(theme);
    } catch {
      this.announce('changeNotSaved');
    }
  }

  async install(): Promise<void> {
    const { installPrompt } = this.store.state;
    if (!installPrompt) return;
    await installPrompt.prompt();
    await installPrompt.userChoice;
    this.store.update({ installPrompt: null });
  }

  /** Whose data is on the screen. Null if nobody is signed in. */
  private get identity(): string | null {
    const { localMode, user } = this.store.state;
    return user && !localMode ? accountKey(user) : null;
  }

  /** Another tab of this browser has changed something that this one shows. */
  private hear(news: TabNews): void {
    if (news.kind === 'vault') {
      void this.vault.follow();
      return;
    }
    const { entry, localMode } = this.store.state;
    if (!localMode && entry === 'server' && news.account !== this.identity) this.reload();
  }

  /** Reads what the address asks for and removes it, an invitation code is a secret. */
  private readAddress(): void {
    const { hash, pathname, search } = window.location;
    const invitation = captureInvitationHash(hash, sessionStorage);
    if (invitation === 'invalid') this.store.update({ entryProblem: 'invitationInvalid' });
    this.startWithPeriod = new URLSearchParams(search).get('action') === 'period';
    if (invitation === 'absent' && !this.startWithPeriod) return;
    history.replaceState(history.state, '', this.startWithPeriod ? pathname : `${pathname}${search}`);
  }

  /** The app icon offers "record period" as a shortcut. It waits until somebody is signed in. */
  private openRequestedDialog(): void {
    const { starting, user } = this.store.state;
    if (!this.startWithPeriod || starting || user?.role !== 'TRACKER') return;
    this.startWithPeriod = false;
    this.editPeriod();
  }

  private listen(): void {
    this.navigation.listen();
    this.store.subscribe(() => this.openRequestedDialog());
    window.addEventListener('online', () => {
      this.store.update({ online: true });
      void (this.store.state.user ? this.data.update() : this.account.loadMeta());
    });
    window.addEventListener('offline', () => this.store.update({ online: false }));
    window.addEventListener('storage', () => this.preferences.followTabs());
    window.addEventListener('beforeinstallprompt', (event) => {
      event.preventDefault();
      this.store.update({ installPrompt: event as BeforeInstallPromptEvent });
    });
    for (const input of ['pointerdown', 'keydown'] as const) {
      window.addEventListener(input, () => this.vault.postponeLock(), { passive: true });
    }
    document.addEventListener('visibilitychange', () => {
      if (document.visibilityState === 'hidden') this.leave();
      else this.comeBack();
    });
    window.addEventListener('pagehide', () => this.leave());
    window.addEventListener('pageshow', (event) => {
      if (event.persisted) this.comeBack();
    });
    // A page can stay open for days, and a device can sleep past midnight.
    window.setInterval(() => this.comeBack(), UPDATE_INTERVAL_MS);
  }

  private leave(): void {
    this.vault.pageHidden();
    if (this.store.state.updateReady) this.reload();
  }

  private comeBack(): void {
    this.adoptToday();
    this.visitServer();
  }

  /** Forecasts, cycle day and tips depend on the date, even without a connection. */
  private adoptToday(): void {
    const today = todayIso();
    if (today === this.store.state.today) return;
    this.store.update({ today, tipVariant: 0 });
    this.vault.recalculate(today);
  }

  private visitServer(): void {
    const { localMode, user } = this.store.state;
    if (!user || localMode || !navigator.onLine || document.visibilityState !== 'visible') return;
    void this.data.update();
  }
}


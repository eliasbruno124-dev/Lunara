import { accountKey, type StoredData } from '../account-storage';
import { ApiError, isTemporaryFailure, optional } from '../http';
import { StaleIdentityError, type IdentityGuard } from '../identity-epoch';
import { visiblePartnerCalendar } from '../partner-calendar';
import { sendChanges } from '../sync';
import type { UserIdentity } from '../types';
import { serverTracker, type AppContext } from './context';
import type { ServerAccount } from './server-account';
import type { AppState } from './state';

/** What a tracker sees of it. The server does not know the changes on top yet. */
function trackerView({ outbox, prediction, 'last-sync': lastSuccessfulAt }: StoredData): Partial<AppState> {
  return {
    periods: outbox.periods,
    prediction: prediction ?? null,
    sync: { waiting: outbox.waiting, refused: outbox.refused, lastSuccessfulAt: lastSuccessfulAt ?? null },
  };
}

/** What a partner sees of it. Shared dates have no identity of their own. */
function partnerView(stored: StoredData): Partial<AppState> {
  const { 'partner-dashboard': dashboard, 'partner-tip': tip, 'last-sync': lastSuccessfulAt } = stored;
  const { periodDates, prediction } = visiblePartnerCalendar(dashboard ?? null);
  return {
    dashboard: dashboard ?? null,
    tip: tip ?? null,
    prediction,
    periods: periodDates.map(({ startDate, endDate }) => ({ id: `shared-${startDate}`, startDate, endDate })),
    sync: { waiting: 0, refused: [], lastSuccessfulAt: lastSuccessfulAt ?? null },
  };
}

/** Loads what the server knows, keeps a copy for offline use and sends waiting changes. */
export class ServerData {
  private running: Promise<void> | null = null;
  private requested: { force: boolean } | null = null;
  /** The account and the zone the server has been told already. */
  private matchedZone = '';

  constructor(
    private readonly context: AppContext,
    private readonly account: ServerAccount,
  ) {}

  /** Shows what this browser knows: the last answer with the waiting changes on top. */
  async showStored(): Promise<void> {
    const { localMode, user } = this.context.store.state;
    if (user && !localMode) await this.guarded(user, (assertCurrent) => this.show(user, assertCurrent));
  }

  /**
   * One visit to the server: who is signed in, what waits here, what is new there. There is only
   * one at a time. A call during a visit starts another one right after it, because the running one
   * may already be past the change that was just made.
   */
  update({ force = false } = {}): Promise<void> {
    this.requested = { force: force || (this.requested?.force ?? false) };
    this.running ??= this.visitWhileRequested().finally(() => {
      this.running = null;
    });
    return this.running;
  }

  /** Sends a refused change once more. */
  sendAgain(periodId: string): Promise<void> {
    return this.decide((user) => this.context.storageOf(user).edit((outbox) => outbox.sendAgain(periodId)));
  }

  /** The version on the server applies again. */
  discardChanges(periodId: string): Promise<void> {
    return this.decide((user) => this.context.storageOf(user).edit((outbox) => outbox.discard(periodId)));
  }

  private async decide(decision: (user: UserIdentity) => Promise<void>): Promise<void> {
    const user = serverTracker(this.context.store.state);
    if (!user) return;
    await this.guarded(user, async (assertCurrent) => {
      await decision(user);
      await this.show(user, assertCurrent);
    });
    await this.update({ force: true });
  }

  private async visitWhileRequested(): Promise<void> {
    while (this.requested) {
      const { force } = this.requested;
      this.requested = null;
      await this.visit(force);
    }
  }

  private async visit(force: boolean): Promise<void> {
    const { store } = this.context;
    const { localMode, user } = store.state;
    if (!user || localMode || !navigator.onLine) return;
    store.update({ syncing: true });
    try {
      const confirmed = await this.account.confirm();
      if (!confirmed) return;
      await this.guarded(confirmed, (assertCurrent) => (confirmed.role === 'TRACKER'
        ? this.visitAsTracker(confirmed, force, assertCurrent)
        : this.visitAsPartner(confirmed, assertCurrent)));
      store.update({ serverReachable: true });
    } catch (error) {
      if (isTemporaryFailure(error)) store.update({ serverReachable: false });
      // The end of a session and the change to another account are told to the app on their own.
      else if (!(error instanceof ApiError || error instanceof StaleIdentityError)) throw error;
    } finally {
      store.update({ syncing: false });
    }
  }

  private async visitAsTracker(user: UserIdentity, force: boolean, assertCurrent: IdentityGuard): Promise<void> {
    const { api, storageOf, store } = this.context;
    const storage = storageOf(user);
    await this.matchTimeZone(user);
    try {
      await sendChanges(api, storage, force);
    } finally {
      await this.show(user, assertCurrent);
    }
    const [periods, prediction, checkIns] = await Promise.all([
      api.periods(),
      api.prediction(),
      optional(api.checkIns(), store.state.checkIns),
    ]);
    await storage.keep({ periods, prediction, 'last-sync': new Date().toISOString() });
    if (await storage.edit((outbox) => outbox.joinTwins())) this.requested ??= { force: false };
    await this.show(user, assertCurrent, { checkIns });
  }

  private async visitAsPartner(user: UserIdentity, assertCurrent: IdentityGuard): Promise<void> {
    const { api, storageOf, store } = this.context;
    const { checkIns: knownCheckIns, tip: knownTip, tipVariant } = store.state;
    const [dashboard, tip, checkIns] = await Promise.all([
      api.partnerDashboard(),
      optional(api.todayTip(tipVariant), knownTip),
      optional(api.checkIns(), knownCheckIns),
    ]);
    assertCurrent();
    // Another tip may have been chosen while this one was on its way.
    const isChosen = store.state.tipVariant === tipVariant;
    await storageOf(user).keep({
      'partner-dashboard': dashboard, 'last-sync': new Date().toISOString(), ...(isChosen ? { 'partner-tip': tip } : {}),
    });
    await this.show(user, assertCurrent, { checkIns, ...(isChosen && tip?.id !== knownTip?.id ? { tipRated: false } : {}) });
  }

  private async show(user: UserIdentity, assertCurrent: IdentityGuard, news: Partial<AppState> = {}): Promise<void> {
    const { storageOf, store } = this.context;
    const stored = await storageOf(user).read();
    assertCurrent();
    store.update({ ...(user.role === 'TRACKER' ? trackerView(stored) : partnerView(stored)), ...news });
  }

  /**
   * The server counts days in the zone of the profile. After a move or during a trip it would take
   * an entry of today for one in the future and refuse it.
   */
  private async matchTimeZone(user: UserIdentity): Promise<void> {
    const { api } = this.context;
    const { timeZone } = Intl.DateTimeFormat().resolvedOptions();
    const zone = `${accountKey(user)} ${timeZone}`;
    if (!timeZone || this.matchedZone === zone) return;
    const profile = await api.cycleProfile();
    if (profile.timezone && profile.timezone !== timeZone) {
      await api.updateCycleProfile({ timezone: timeZone }).catch((error: unknown) => {
        // A server that has never heard of this zone keeps the one it knows.
        if (!(error instanceof ApiError) || error.status !== 400) throw error;
      });
    }
    this.matchedZone = zone;
  }

  /** Runs work for one account and drops it silently once another one took over. */
  private async guarded(user: UserIdentity, work: (assertCurrent: IdentityGuard) => Promise<void>): Promise<void> {
    try {
      await this.context.identities.run(accountKey(user), work);
    } catch (error) {
      if (!(error instanceof StaleIdentityError)) throw error;
    }
  }
}

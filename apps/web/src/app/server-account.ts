import { accountKey, adoptAccount, endAccount, eraseAccount, storedAccount } from '../account-storage';
import { settingsStore } from '../db';
import { ApiError, isTemporaryFailure } from '../http';
import type { MessageKey } from '../i18n';
import { StaleIdentityError } from '../identity-epoch';
import { clearPendingInvitation } from '../invitation-link';
import { canStartOidc, finishOidcCallback, startOidc } from '../oidc';
import type { AuthResponse, MetaResponse, OidcEnrollmentIntent, UserIdentity } from '../types';
import type { AppContext } from './context';
import { accountLanguage, type Preferences } from './preferences';
import type { ServerData } from './server-data';
import { signedOutState } from './state';

/** A returned provider identity is only accepted for a short moment. */
const PROVIDER_LINK_LIFETIME_MS = 5 * 60_000;

export interface NewAccount {
  displayName: string;
  username: string;
  password: string;
  /** Setup code from the server log, or the code of an invitation. */
  code: string;
}

/** Signs in and out and makes sure that no account ever sees data of another one. */
export class ServerAccount {
  constructor(
    private readonly context: AppContext,
    private readonly preferences: Preferences,
    private readonly data: () => ServerData,
  ) {}

  /** What this server offers. Falls back to the last known answer while it is away. */
  async loadMeta(): Promise<void> {
    const { api, store } = this.context;
    let meta: MetaResponse | null = null;
    try {
      meta = await api.meta();
      await settingsStore.put('meta', meta);
      store.update({ serverReachable: true });
    } catch {
      meta = (await settingsStore.get<MetaResponse>('meta')) ?? null;
      store.update({ serverReachable: false });
    }
    store.update({ meta });
  }

  /** Continues the stored session, or finishes a sign-in that just returned from the provider. */
  async restore(): Promise<void> {
    const { store } = this.context;
    const invited = store.state.invitationCode !== null;
    await this.finishProviderSignIn();
    if (!store.state.user) {
      await this.resume();
      this.explainUnusedInvitation(invited);
    }
    const { pendingProviderLink, user } = store.state;
    if (pendingProviderLink && pendingProviderLink.userId !== user?.id) {
      store.update({ pendingProviderLink: null });
    }
  }

  async signIn(username: string, password: string): Promise<void> {
    const invited = this.context.store.state.invitationCode !== null;
    await this.enter(await this.context.api.login(username, password));
    this.explainUnusedInvitation(invited);
  }

  async setUp({ code, ...account }: NewAccount): Promise<void> {
    const { api, store } = this.context;
    const session = await api.setup({
      ...account,
      bootstrapToken: code,
      preferredLanguage: accountLanguage(store.state.language),
    });
    this.markAsSetUp();
    await this.enter(session);
  }

  /** Somebody else created the first account meanwhile. */
  markAsSetUp(): void {
    const { store } = this.context;
    if (store.state.meta) store.update({ meta: { ...store.state.meta, setupRequired: false } });
  }

  async join({ code, ...account }: NewAccount): Promise<void> {
    const { api, store } = this.context;
    const session = await api.join({
      ...account,
      invitationCode: code,
      preferredLanguage: accountLanguage(store.state.language),
    });
    this.dropInvitation();
    await this.enter(session);
  }

  /** Makes an account current. False if another sign-in or sign-out was faster. */
  async adopt(user: UserIdentity): Promise<boolean> {
    const { identities, tabs } = this.context;
    const adopted = await identities.transition(accountKey(user), async () => {
      await adoptAccount(user);
      this.show(user);
    });
    if (adopted) tabs.tell({ kind: 'account', account: accountKey(user) });
    return adopted;
  }

  /**
   * Asks the server who is signed in. The account may have got another name in the meantime, or on
   * another device it has become somebody's partner. Then it starts anew here too. Returns null if
   * another account is current by now.
   */
  async confirm(): Promise<UserIdentity | null> {
    const { api, storageOf, store } = this.context;
    const known = store.state.user;
    if (!known) return null;
    const user = await this.preferences.matchAccountLanguage(await api.me());
    if (store.state.user !== known) return null;
    if (accountKey(user) !== accountKey(known)) return (await this.adopt(user)) ? user : null;
    const fields = Object.keys(user) as (keyof UserIdentity)[];
    if (fields.every((field) => user[field] === known[field])) return known;
    await storageOf(user).keep({ user });
    if (store.state.user !== known) return null;
    store.update({ user });
    return user;
  }

  /** Ends the running requests first, so nobody has to wait for a server that does not answer. */
  async signOut(): Promise<void> {
    const { api, identities, store, tabs } = this.context;
    const { user } = store.state;
    if (!user) return;
    await api.logout();
    await identities.transition(null, async () => {
      await eraseAccount(user);
      this.showSignedOut();
    });
    tabs.tell({ kind: 'account', account: null });
  }

  /** The server or the provider rejected this session. */
  async expire(): Promise<void> {
    const { identities, store, tabs } = this.context;
    const { user } = store.state;
    if (!user) return;
    const ended = await identities.transitionIfCurrent(accountKey(user), null, () => this.endSession(user));
    if (ended) tabs.tell({ kind: 'account', account: null });
  }

  /** Deletes changes that wait for an account nobody will sign in with again. */
  async discardUnsent(): Promise<void> {
    const owner = await storedAccount();
    if (owner) await eraseAccount(owner);
    this.context.store.update({ unsent: null });
  }

  async startProvider(intent: OidcEnrollmentIntent): Promise<void> {
    const { meta } = this.context.store.state;
    if (!meta || !canStartOidc(meta, intent.kind)) throw new Error('The provider is not available');
    await startOidc(meta, intent);
  }

  /** Confirms with the Lunara password that the returned provider identity belongs here. */
  async confirmProviderLink(password: string): Promise<void> {
    const { api, store } = this.context;
    const pending = this.currentProviderLink();
    if (!pending) throw new Error('The connection expired or belongs to another account');
    await api.linkOidc(pending.token, password);
    store.update({ pendingProviderLink: null, providerLinked: { status: 'ready', value: true } });
  }

  cancelProviderLink(): void {
    this.context.store.update({ pendingProviderLink: null });
  }

  async loadProviderStatus(): Promise<void> {
    const { api, store } = this.context;
    const { user, localMode, meta, providerLinked } = store.state;
    if (!user || localMode || !meta || !canStartOidc(meta, 'link')) return;
    if (providerLinked.status !== 'idle' && providerLinked.status !== 'failed') return;
    store.update({ providerLinked: { status: 'loading', value: null } });
    const loaded = await api.oidcStatus().then(
      (status) => ({ status: 'ready', value: status.linked } as const),
      () => ({ status: 'failed', value: null } as const),
    );
    if (store.state.user?.id === user.id) store.update({ providerLinked: loaded });
  }

  private currentProviderLink() {
    const { pendingProviderLink: pending, user } = this.context.store.state;
    if (!pending) return null;
    if (pending.userId === user?.id && Date.now() - pending.receivedAt <= PROVIDER_LINK_LIFETIME_MS) return pending;
    this.cancelProviderLink();
    return null;
  }

  private async enter(session: AuthResponse): Promise<void> {
    if (!(await this.adopt(session.user))) throw new StaleIdentityError();
    await this.data().showStored();
    await this.data().update();
  }

  /** The stored account shows up at once. Whether its session still counts turns out with the first visit. */
  private async resume(): Promise<void> {
    const { api, identities } = this.context;
    const stored = await storedAccount();
    const session = await api.restoreSession();
    if (!session) {
      // Signing out removes the account, so this session was ended.
      if (stored) await identities.transition(null, () => this.endSession(stored));
      return;
    }
    if (stored && stored.id === session.userId) {
      await this.open(stored);
      return;
    }
    try {
      await this.adopt(await api.me());
    } catch (error) {
      if (stored && error instanceof ApiError && error.status === 401) {
        await identities.transition(null, () => this.endSession(stored));
      } else if (stored && session.userId === null && isTemporaryFailure(error)) {
        // Versions before 1.7.0 did not store whose session it is.
        await this.open(stored);
      }
    }
  }

  /** Goes on with the account whose data is here already. */
  private open(user: UserIdentity): Promise<boolean> {
    return this.context.identities.transition(accountKey(user), async () => this.show(user));
  }

  private show(user: UserIdentity): void {
    this.preferences.followAccount(user);
    this.context.store.update({ ...signedOutState(), user, entryProblem: null });
    // Whoever is connected as a partner cannot follow another invitation.
    if (user.role === 'PARTNER') this.dropInvitation();
  }

  /**
   * An ended session takes its copy of the data along. Changes that never reached the server exist
   * nowhere else. They wait for the same account.
   */
  private async endSession(user: UserIdentity): Promise<void> {
    const { store } = this.context;
    const { entryProblem } = store.state;
    const count = await endAccount(user);
    this.showSignedOut();
    store.update({
      entryProblem: entryProblem ?? 'sessionExpired',
      unsent: count ? { username: user.username, count } : null,
    });
  }

  private dropInvitation(): void {
    clearPendingInvitation(sessionStorage);
    this.context.store.update({ invitationCode: null });
  }

  private explainUnusedInvitation(invited: boolean): void {
    const { announce, store } = this.context;
    if (invited && store.state.user?.role === 'PARTNER') announce('alreadyPartner');
  }

  private async finishProviderSignIn(): Promise<void> {
    const { api, store } = this.context;
    try {
      const result = await finishOidcCallback(api);
      if (!result) return;
      if ('linkAccessToken' in result) {
        store.update({
          pendingProviderLink: { token: result.linkAccessToken, userId: result.linkUserId, receivedAt: result.receivedAt },
          screen: 'settings',
          settingsSection: 'account',
        });
      } else {
        await this.adopt(result.user);
      }
    } catch {
      store.update({ entryProblem: 'providerSignInFailed' satisfies MessageKey });
    }
  }

  private showSignedOut(): void {
    this.context.store.update({
      ...signedOutState(),
      screen: 'today',
      settingsSection: null,
      entry: 'server',
      entryProblem: null,
    });
  }
}

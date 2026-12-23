import { ApiError } from '../http';
import { clearPendingInvitation, pendingInvitation, storeInvitation } from '../invitation-link';
import { normalizeInvitationCode } from '../oidc';
import type { HouseholdResponse, InvitationResponse, SharingSettings, UserIdentity } from '../types';
import { serverTracker, type AppContext } from './context';
import { oneAtATime } from './one-at-a-time';
import type { ServerAccount } from './server-account';
import type { ServerData } from './server-data';
import { unsentChanges, type Household, type Remote } from './state';

/** Only a link that leads back to this address may be passed on. */
function ownInvitationLink({ acceptanceUrl }: InvitationResponse): string | null {
  try {
    const link = new URL(acceptanceUrl);
    const own = link.origin === window.location.origin && !link.username && !link.password
      && link.pathname === '/invite' && link.hash.startsWith('#invite=');
    return own ? link.href : null;
  } catch {
    return null;
  }
}

function otherMember({ members }: HouseholdResponse, user: UserIdentity): Household['other'] {
  const other = members.find((member) => member.userId !== user.id && member.role !== user.role);
  return other ? { displayName: other.displayName } : null;
}

/** Connects two accounts and decides what the partner gets to see. */
export class PartnerLink {
  private readonly householdInOrder = oneAtATime();
  private readonly sharingInOrder = oneAtATime();

  constructor(
    private readonly context: AppContext,
    private readonly account: ServerAccount,
    private readonly data: ServerData,
  ) {}

  async loadHousehold(): Promise<void> {
    if (this.context.store.state.household.status === 'loading') return;
    await this.householdInOrder(() => this.askForHousehold());
  }

  async createInvitation(): Promise<boolean> {
    const { api, store } = this.context;
    const user = serverTracker(store.state);
    if (!user || store.state.invitationBusy) return false;
    store.update({ invitationBusy: true });
    try {
      await this.householdInOrder(async () => {
        const invitation = await api.createInvitation();
        if (store.state.user?.id !== user.id) return;
        store.update({ createdInvitation: { invitation, link: ownInvitationLink(invitation) } });
        await this.askForHousehold();
      });
      return true;
    } catch {
      return false;
    } finally {
      store.update({ invitationBusy: false });
    }
  }

  async revokeInvitation(id: string): Promise<boolean> {
    const { api, store } = this.context;
    try {
      await this.householdInOrder(async () => {
        await api.revokeInvitation(id);
        if (store.state.createdInvitation?.invitation.id === id) store.update({ createdInvitation: null });
        await this.askForHousehold();
      });
      return true;
    } catch {
      return false;
    }
  }

  /** Takes over a code that arrived with the address or was typed in. */
  usePendingInvitation(): void {
    this.context.store.update({ invitationCode: pendingInvitation(sessionStorage)?.invitationCode ?? null });
  }

  enterInvitationCode(input: string): boolean {
    const code = normalizeInvitationCode(input);
    if (!code || !storeInvitation(sessionStorage, code)) return false;
    this.context.store.update({ invitationCode: code, invitationProblem: null });
    return true;
  }

  discardInvitation(): void {
    clearPendingInvitation(sessionStorage);
    this.context.store.update({ invitationCode: null, invitationProblem: null });
  }

  /** Turns this empty account into the partner of whoever sent the invitation. */
  async acceptInvitation(): Promise<void> {
    const { api, store } = this.context;
    const { invitationBusy, invitationCode, localMode, user } = store.state;
    if (!invitationCode || !user || invitationBusy || localMode) return;
    // What has not reached the server would be lost, and the account is not as empty as it looks there.
    if (unsentChanges(store.state)) {
      store.update({ invitationProblem: 'conflict' });
      return;
    }
    store.update({ invitationBusy: true, invitationProblem: null });
    try {
      await api.acceptInvitation(invitationCode);
      // The account has another role now, which is a new start here as well.
      await this.account.confirm();
      this.discardInvitation();
      await this.data.update();
    } catch (error) {
      const conflict = error instanceof ApiError && error.status === 409;
      store.update({ invitationProblem: conflict ? 'conflict' : 'failed' });
    } finally {
      store.update({ invitationBusy: false });
    }
  }

  async loadSharing(): Promise<void> {
    const { api, store } = this.context;
    const user = serverTracker(store.state);
    const known = store.state.sharing;
    if (!user || known.status === 'loading' || known.status === 'saving') return;
    if (!known.value) store.update({ sharing: { status: 'loading', value: null } });
    const sharing = await this.sharingInOrder(() => api.sharingSettings().then<Remote<SharingSettings>, Remote<SharingSettings>>(
      (value) => ({ status: 'ready', value }),
      () => (known.value ? known : { status: 'failed', value: null }),
    ));
    if (store.state.user?.id === user.id && store.state.sharing.status !== 'saving') store.update({ sharing });
  }

  /**
   * One change at a time, or an older "share" could win over a newer "stop sharing". If no answer
   * arrives, nobody knows whether the server has made the change, so it has to say what applies.
   */
  async changeSharing(patch: Partial<SharingSettings>): Promise<void> {
    const { announce, api, store } = this.context;
    const { sharing } = store.state;
    const user = serverTracker(store.state);
    if (!user || sharing.status !== 'ready') return;
    store.update({ sharing: { status: 'saving', value: { ...sharing.value, ...patch } } });
    const current = await this.sharingInOrder(() =>
      api.updateSharingSettings(patch).catch(() => api.sharingSettings()).catch(() => null));
    if (store.state.user?.id !== user.id) return;
    store.update({ sharing: current ? { status: 'ready', value: current } : { status: 'failed', value: null } });
    const settings = Object.keys(patch) as (keyof SharingSettings)[];
    if (!current || settings.some((setting) => current[setting] !== patch[setting])) announce('changeNotSaved');
  }

  /** An unknown relationship never offers to create an invitation, see `status: failed`. */
  private async askForHousehold(): Promise<void> {
    const { api, store } = this.context;
    const { household: known, localMode, user } = store.state;
    if (!user || localMode) return;
    if (!known.value) store.update({ household: { status: 'loading', value: null } });
    let household: Remote<Household>;
    try {
      const [relationship, openInvitations] = await Promise.all([
        api.household(),
        user.role === 'TRACKER' ? api.openInvitations() : [],
      ]);
      household = { status: 'ready', value: { other: otherMember(relationship, user), openInvitations } };
    } catch {
      household = known.value ? known : { status: 'failed', value: null };
    }
    if (store.state.user?.id === user.id) store.update({ household });
  }
}

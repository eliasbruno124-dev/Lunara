import { exchange } from './http';
import type { ProviderTokens } from './oidc';
import { Session, type SessionEvents } from './session';
import { BrowserSessionStore, type SessionStore } from './session-store';
import type {
  AuthResponse,
  CheckIn,
  CycleProfile,
  HouseholdResponse,
  InvitationResponse,
  MetaResponse,
  OidcEnrollmentIntent,
  OpenInvitation,
  PartnerDashboard,
  PartnerTip,
  PeriodEvent,
  Prediction,
  PreferredLanguage,
  SharingSettings,
  SyncMutation,
  SyncResponse,
  UserIdentity,
} from './types';

const DEVICE = { deviceName: 'Lunara Web App' };

interface NewAccount {
  username: string;
  password: string;
  displayName: string;
  preferredLanguage: PreferredLanguage;
}

/** What somebody wants who comes from the provider without an account. */
function enrollment(intent: OidcEnrollmentIntent) {
  switch (intent.kind) {
    case 'login':
    case 'link':
      return {};
    case 'new-tracker':
      return { createIfMissing: true, preferredLanguage: intent.preferredLanguage };
    case 'partner':
      return { invitationCode: intent.invitationCode, preferredLanguage: intent.preferredLanguage };
  }
}

/** Every request the app sends to its server. */
export class LunaraApi {
  private readonly session: Session;

  constructor(private readonly origin: string, events: SessionEvents, store: SessionStore = new BrowserSessionStore()) {
    this.session = new Session(origin, store, events);
  }

  /** Needs no account. */
  meta(): Promise<MetaResponse> {
    return exchange(new URL('/api/v1/meta', this.origin), { headers: { Accept: 'application/json' } });
  }

  login(username: string, password: string): Promise<AuthResponse> {
    return this.session.open('/api/v1/auth/login', { username, password, ...DEVICE });
  }

  /** First account on an empty server; needs the one-time setup code from the server log. */
  setup(account: NewAccount & { bootstrapToken: string }): Promise<AuthResponse> {
    return this.session.open('/api/v1/setup', { ...account, ...DEVICE });
  }

  /** New partner account that redeems an invitation in one step. */
  join(account: NewAccount & { invitationCode: string }): Promise<AuthResponse> {
    return this.session.open('/api/v1/household/join', { ...account, ...DEVICE });
  }

  oidcLogin(provider: ProviderTokens, intent: OidcEnrollmentIntent = { kind: 'login' }): Promise<AuthResponse> {
    const { accessToken } = provider.session;
    return this.session.open('/api/v1/auth/oidc/login', { accessToken, ...DEVICE, ...enrollment(intent) }, provider);
  }

  restoreSession(): Promise<{ userId: string | null } | null> {
    return this.session.restore();
  }

  logout(): Promise<void> {
    return this.session.end();
  }

  oidcStatus(): Promise<{ enabled: boolean; providerName?: string; linked: boolean }> {
    return this.session.request('/api/v1/auth/oidc/status');
  }

  /** Connects the signed-in account to the provider identity; needs the current password. */
  linkOidc(accessToken: string, currentPassword: string): Promise<{ linked: boolean }> {
    return this.session.request('/api/v1/auth/oidc/link', { method: 'POST', body: { accessToken, currentPassword } });
  }

  me(): Promise<UserIdentity> {
    return this.session.request('/api/v1/me');
  }

  /** The server writes tips and check-in questions in the language of the account. */
  updateLanguage(preferredLanguage: PreferredLanguage): Promise<UserIdentity> {
    return this.session.request('/api/v1/me', { method: 'PATCH', body: { preferredLanguage } });
  }

  sharingSettings(): Promise<SharingSettings> {
    return this.session.request('/api/v1/sharing');
  }

  updateSharingSettings(patch: Partial<SharingSettings>): Promise<SharingSettings> {
    return this.session.request('/api/v1/sharing', { method: 'PATCH', body: patch });
  }

  cycleProfile(): Promise<CycleProfile> {
    return this.session.request('/api/v1/cycle/profile');
  }

  updateCycleProfile(patch: Partial<CycleProfile>): Promise<CycleProfile> {
    return this.session.request('/api/v1/cycle/profile', { method: 'PATCH', body: patch });
  }

  household(): Promise<HouseholdResponse> {
    return this.session.request('/api/v1/household');
  }

  acceptInvitation(invitationCode: string): Promise<{ accepted: true }> {
    return this.session.request('/api/v1/household/invitations/accept', {
      method: 'POST', body: { invitationCode, confirm: true },
    });
  }

  createInvitation(): Promise<InvitationResponse> {
    return this.session.request('/api/v1/household/invitations', { method: 'POST', body: { neverExpires: true } });
  }

  openInvitations(): Promise<OpenInvitation[]> {
    return this.session.request('/api/v1/household/invitations');
  }

  revokeInvitation(id: string): Promise<void> {
    return this.session.request(`/api/v1/household/invitations/${encodeURIComponent(id)}`, { method: 'DELETE' });
  }

  periods(): Promise<PeriodEvent[]> {
    return this.session.request('/api/v1/periods');
  }

  importPeriods(
    periods: Array<{ startDate: string; endDate: string | null }>,
    preview: boolean,
  ): Promise<{ periods: { create: number; duplicates: number; conflicts: number } }> {
    return this.session.request('/api/v1/import', { method: 'POST', body: { data: { periods }, preview } });
  }

  prediction(): Promise<Prediction> {
    return this.session.request('/api/v1/predictions');
  }

  partnerDashboard(): Promise<PartnerDashboard> {
    return this.session.request('/api/v1/partner/dashboard');
  }

  /** Every variant is another suitable tip for the same day. */
  async todayTip(variant = 0): Promise<PartnerTip | null> {
    const { tip } = await this.session.request<{ tip: PartnerTip | null }>(`/api/v1/tips/today?variant=${variant}`);
    return tip;
  }

  rateTip(id: string, rating: { helpful?: boolean; dismissed?: boolean }): Promise<unknown> {
    return this.session.request(`/api/v1/tips/${encodeURIComponent(id)}/feedback`, { method: 'POST', body: rating });
  }

  checkIns(): Promise<CheckIn[]> {
    return this.session.request('/api/v1/check-ins');
  }

  askCheckIn(prompt: string | null): Promise<CheckIn> {
    return this.session.request('/api/v1/check-ins', { method: 'POST', body: prompt === null ? {} : { prompt } });
  }

  answerCheckIn(id: string, response: string): Promise<CheckIn> {
    return this.session.request(`/api/v1/check-ins/${encodeURIComponent(id)}/respond`, { method: 'POST', body: { response } });
  }

  dismissCheckIn(id: string): Promise<void> {
    return this.session.request(`/api/v1/check-ins/${encodeURIComponent(id)}/dismiss`, { method: 'POST' });
  }

  sync(cursor: string, { clientMutationId, entityType, operation, payload }: SyncMutation): Promise<SyncResponse> {
    return this.session.request('/api/v1/sync', {
      method: 'POST',
      body: { cursor, mutations: [{ clientMutationId, entityType, operation, payload }] },
    });
  }
}

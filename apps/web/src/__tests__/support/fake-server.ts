import { periodRangesOverlap } from '../../period-end';
import type {
  CheckIn,
  CycleProfile,
  MetaResponse,
  OpenInvitation,
  PartnerDashboard,
  PartnerTip,
  PeriodEvent,
  Prediction,
  RefusalReason,
  SharingSettings,
  SyncMutation,
  UserIdentity,
} from '../../types';

interface Answer {
  status: number;
  body?: unknown;
}

const PASSWORD = 'Synthetic password 1!';

/** Lunara repeats the status in the body, the pages of a proxy do not. */
const refusal = (status: number, message: string, details: { reason?: RefusalReason; currentVersion?: number } = {}): Answer =>
  ({ status, body: { statusCode: status, message, ...details } });

/** Whoever gives up a request does not have to wait for the server. */
async function orAborted(work: Promise<void> | undefined, signal: AbortSignal | null | undefined): Promise<void> {
  if (!work) return;
  await Promise.race([work, new Promise((_, reject) => {
    signal?.addEventListener('abort', () => reject(signal.reason as Error));
  })]);
}

export const ALEX: UserIdentity = {
  id: 'alex-id', username: 'alex', displayName: 'Alex', preferredLanguage: 'EN', role: 'TRACKER', householdId: 'home-1',
};
export const SAM: UserIdentity = {
  id: 'sam-id', username: 'sam', displayName: 'Sam', preferredLanguage: 'EN', role: 'PARTNER', householdId: 'home-1',
};
export const KIM: UserIdentity = {
  id: 'kim-id', username: 'kim', displayName: 'Kim', preferredLanguage: 'EN', role: 'TRACKER', householdId: 'home-2',
};

/** Everything switched on, so a test only names what it switches off. */
export const SHARING: SharingSettings = {
  sharingPaused: false, sharePeriodDates: true, sharePrediction: true, sharePhase: true, shareFertileWindow: true,
  shareFlow: true, sharePain: true, shareMood: true, shareEnergy: true, shareSleep: true, shareSymptoms: true,
  shareNotes: true, tipsEnabled: true, allowSymptomBasedTips: true, checkInsEnabled: true,
};

/**
 * A small Lunara server in memory. It rotates sessions, checks versions and dates and repeats
 * answers for known ids, because the client relies on exactly that.
 */
export class FakeServer {
  /** 'offline' drops the connection, 'proxy' leaves nobody but the proxy, a number answers every request with that status. */
  outage: 'offline' | 'proxy' | number | null = null;
  /** The next request to this path arrives and is worked on, but its answer gets lost. */
  loseAnswerOf: string | null = null;
  meta: MetaResponse = {
    name: 'Lunara', version: '1.7.0', apiVersion: 'v1', setupRequired: false, registrationEnabled: false,
    serverTime: '2026-12-22T12:00:00.000Z',
  };
  readonly requests: string[] = [];
  readonly accounts = new Map([ALEX, SAM, KIM].map((user) => [user.username, { ...user }]));
  readonly periods = new Map<string, PeriodEvent[]>();
  prediction: Prediction = { available: false, confidence: 'NONE', reason: 'NO_PERIOD_START' };
  dashboard: PartnerDashboard = { sharingPaused: false, prediction: null, periodDates: [], phase: null, todayLog: null };
  sharing: SharingSettings = { ...SHARING };
  profile: CycleProfile = {
    typicalCycleLengthOptional: null, typicalPeriodLengthOptional: null, fertilityPredictionEnabled: false,
    predictionPaused: false, specialMode: 'NONE',
  };
  checkIns: CheckIn[] = [];
  tips: PartnerTip[] = [];
  invitations: OpenInvitation[] = [];
  readonly linkedToProvider = new Set<string>();

  private sessions = new Map<string, { username: string; refreshToken: string }>();
  private readonly renewals = new Map<string, string>();
  private readonly processed = new Map<string, unknown>();
  private readonly deleted = new Set<string>();
  private readonly held = new Map<string, Promise<void>>();
  private counter = 0;

  /** Every session ends, as after a password change or a revocation on another device. */
  revokeSessions(): void {
    this.sessions.clear();
    this.renewals.clear();
  }

  /** Access tokens expire while the session itself stays valid. */
  expireAccessTokens(): void {
    this.sessions = new Map([...this.sessions].map(([, session]) => [this.token('access'), session]));
  }

  /** Holds back the next answers of a path until the returned function is called. */
  hold(path: string): () => void {
    let release!: () => void;
    this.held.set(path, new Promise((resolve) => {
      release = () => {
        this.held.delete(path);
        resolve();
      };
    }));
    return release;
  }

  count(request: string): number {
    return this.requests.filter((entry) => entry === request).length;
  }

  readonly fetch = async (input: URL | RequestInfo, init: RequestInit = {}): Promise<Response> => {
    const url = new URL(String(input));
    const method = init.method ?? 'GET';
    if (this.outage === 'offline') throw new TypeError('Failed to fetch');
    this.requests.push(`${method} ${url.pathname}`);
    await orAborted(this.held.get(url.pathname), init.signal);
    if (this.outage === 'proxy') return new Response('404 page not found\n', { status: 404 });
    const body = init.body ? JSON.parse(String(init.body)) as Record<string, never> : {};
    const token = new Headers(init.headers).get('X-Lunara-Authorization')?.replace('Bearer ', '') ?? '';
    const { status, body: answer } = this.outage === null
      ? this.answer(`${method} ${url.pathname}`, body, token)
      : refusal(this.outage, 'Synthetic outage');
    if (this.loseAnswerOf === url.pathname) {
      this.loseAnswerOf = null;
      throw new TypeError('Failed to fetch');
    }
    return status === 204
      ? new Response(null, { status })
      : new Response(JSON.stringify(answer ?? {}), { status, headers: { 'Content-Type': 'application/json' } });
  };

  private answer(request: string, body: Record<string, never>, token: string): Answer {
    switch (request) {
      case 'GET /api/v1/meta': return { status: 200, body: this.meta };
      case 'POST /api/v1/auth/login': return this.signIn(body);
      case 'POST /api/v1/auth/refresh': return this.renew(body);
      default:
    }
    const session = this.sessions.get(token);
    const user = session ? this.accounts.get(session.username) : undefined;
    if (!user) return refusal(401, 'Unauthorized');
    return this.answerUser(request, body, user, token);
  }

  private answerUser(request: string, body: Record<string, never>, user: UserIdentity, token: string): Answer {
    const answerPath = /^POST \/api\/v1\/check-ins\/([^/]+)\/(respond|dismiss)$/u.exec(request);
    if (answerPath) return this.settleCheckIn(answerPath[1]!, answerPath[2]!, body);
    if (/^POST \/api\/v1\/tips\/[^/]+\/feedback$/u.test(request)) return { status: 201, body: {} };
    switch (request) {
      case 'POST /api/v1/auth/logout':
        this.sessions.delete(token);
        return { status: 204 };
      case 'GET /api/v1/me': return { status: 200, body: user };
      case 'PATCH /api/v1/me':
        Object.assign(user, body);
        return { status: 200, body: user };
      case 'GET /api/v1/periods': return { status: 200, body: this.periodsOf(user) };
      case 'GET /api/v1/predictions': return { status: 200, body: this.prediction };
      case 'GET /api/v1/check-ins': return { status: 200, body: this.checkIns };
      case 'POST /api/v1/check-ins': return this.ask(body);
      case 'GET /api/v1/cycle/profile': return { status: 200, body: this.profile };
      case 'PATCH /api/v1/cycle/profile':
        this.profile = { ...this.profile, ...body };
        return { status: 200, body: this.profile };
      case 'GET /api/v1/sharing': return { status: 200, body: this.sharing };
      case 'PATCH /api/v1/sharing':
        this.sharing = { ...this.sharing, ...body };
        return { status: 200, body: this.sharing };
      case 'GET /api/v1/auth/oidc/status': return { status: 200, body: { enabled: true, linked: this.linkedToProvider.has(user.id) } };
      case 'POST /api/v1/auth/oidc/link':
        if (body.currentPassword !== PASSWORD) return refusal(403, 'Not linked');
        this.linkedToProvider.add(user.id);
        return { status: 201, body: { enabled: true, linked: true } };
      case 'GET /api/v1/household': return { status: 200, body: this.household(user) };
      case 'GET /api/v1/household/invitations': return { status: 200, body: this.invitations };
      case 'POST /api/v1/household/invitations': return this.invite();
      case 'POST /api/v1/household/invitations/accept': return this.acceptInvitation(user);
      case 'GET /api/v1/partner/dashboard': return { status: 200, body: this.dashboard };
      case 'GET /api/v1/tips/today': return { status: 200, body: { tip: this.tips[0] ?? null } };
      case 'POST /api/v1/sync': return this.sync(user, (body as unknown as { mutations: [SyncMutation] }).mutations[0]);
      default: return refusal(404, `No synthetic answer for ${request}`);
    }
  }

  private signIn({ username, password }: Record<string, string>): Answer {
    if (!this.accounts.has(username!) || password !== PASSWORD) return refusal(401, 'Invalid credentials');
    return { status: 201, body: this.openSession(username!) };
  }

  private openSession(username: string) {
    const accessToken = this.token('access');
    const refreshToken = this.token('refresh');
    this.sessions.set(accessToken, { username, refreshToken });
    return { accessToken, refreshToken, tokenType: 'Bearer', expiresInSeconds: 900, sessionId: accessToken, user: this.accounts.get(username) };
  }

  private renew({ refreshToken, refreshRequestId }: Record<string, string>): Answer {
    const known = this.renewals.get(refreshRequestId!);
    const [accessToken, session] = [...this.sessions].find(([, { refreshToken: current }]) =>
      current === (known ?? refreshToken)) ?? [];
    if (!accessToken || !session) return refusal(401, 'Invalid or expired refresh token');
    if (known) {
      const user = this.accounts.get(session.username);
      return { status: 201, body: { accessToken, refreshToken: known, tokenType: 'Bearer', expiresInSeconds: 900, sessionId: accessToken, user } };
    }
    this.sessions.delete(accessToken);
    const renewed = this.openSession(session.username);
    this.renewals.set(refreshRequestId!, renewed.refreshToken);
    return { status: 201, body: renewed };
  }

  private periodsOf({ id }: UserIdentity): PeriodEvent[] {
    if (!this.periods.has(id)) this.periods.set(id, []);
    return this.periods.get(id)!;
  }

  private sync(user: UserIdentity, mutation: SyncMutation): Answer {
    if (user.role !== 'TRACKER') return refusal(403, 'Forbidden resource');
    const { clientMutationId } = mutation;
    const repeated = this.processed.get(clientMutationId);
    if (repeated) return { status: 201, body: repeated };
    const result = this.apply(user, mutation);
    if ('status' in result) return result;
    const answer = {
      cursor: String(++this.counter), hasMore: false, changes: [], results: [{ clientMutationId, ...result }],
    };
    this.processed.set(clientMutationId, answer);
    return { status: 201, body: answer };
  }

  private apply(user: UserIdentity, { operation, payload }: SyncMutation): Answer | { entity: PeriodEvent } | { id: string; deleted: true } {
    const periods = this.periodsOf(user);
    const current = periods.find(({ id }) => id === payload.id);
    const others = periods.filter(({ id }) => id !== payload.id);
    if (operation === 'DELETE') {
      if (!current && !this.deleted.has(payload.id)) return refusal(404, 'Period entry not found', { reason: 'DELETED' });
      if (current && current.version !== payload.version) return this.changed(current);
      this.deleted.add(payload.id);
      this.periods.set(user.id, others);
      return { id: payload.id, deleted: true };
    }
    if (!current && payload.version !== undefined) return refusal(404, 'Period entry not found', { reason: 'DELETED' });
    if (!current && this.deleted.has(payload.id)) return refusal(409, 'Client identifier is already in use', { reason: 'DELETED' });
    const entity: PeriodEvent = {
      ...current, id: payload.id, startDate: payload.startDate ?? current!.startDate,
      endDate: payload.endDate === undefined ? current?.endDate ?? null : payload.endDate, version: (current?.version ?? 0) + 1,
    };
    if (current && payload.version === undefined) {
      const isRepeated = current.startDate === entity.startDate && current.endDate === entity.endDate;
      return isRepeated ? { entity: current } : this.changed(current);
    }
    if (current && current.version !== payload.version) return this.changed(current);
    if ((entity.endDate ?? entity.startDate) > this.today) return refusal(400, 'Period dates must not be in the future', { reason: 'FUTURE_DATE' });
    if (others.some(({ startDate }) => startDate === entity.startDate)) return refusal(409, 'Same start', { reason: 'SAME_DATE' });
    if (others.some((other) => periodRangesOverlap(other, entity))) return refusal(409, 'Overlap', { reason: 'OVERLAP' });
    this.periods.set(user.id, [entity, ...others]);
    return { entity };
  }

  private changed({ version }: PeriodEvent): Answer {
    return refusal(409, 'Period entry was changed on another device', { reason: 'CHANGED', ...(version === undefined ? {} : { currentVersion: version }) });
  }

  /** The day it is in the zone of the profile. */
  private get today(): string {
    return new Intl.DateTimeFormat('en-CA', { timeZone: this.profile.timezone }).format(new Date());
  }

  private household({ householdId }: UserIdentity) {
    const members = [...this.accounts.values()].filter((user) => user.householdId === householdId);
    return {
      id: householdId,
      members: members.map(({ id, username, displayName, role }) => ({ membershipId: id, userId: id, username, displayName, role, disabled: false })),
    };
  }

  private acceptInvitation(user: UserIdentity): Answer {
    if (user.role === 'PARTNER') return refusal(409, 'Already connected');
    Object.assign(user, { role: 'PARTNER', householdId: 'home-3' });
    return { status: 201, body: { accepted: true } };
  }

  private invite(): Answer {
    const id = this.token('invitation');
    const invitation = { id, createdAt: '2026-12-22T12:00:00.000Z', expiresAt: null };
    this.invitations = [invitation, ...this.invitations];
    return {
      status: 201,
      body: { ...invitation, code: 'ABCD2345', acceptanceUrl: `${window.location.origin}/invite#invite=ABCD2345`, assignedRole: 'PARTNER' },
    };
  }

  private ask({ prompt }: Record<string, string | undefined>): Answer {
    if (this.checkIns.some(({ status }) => status === 'PENDING')) return refusal(409, 'Still open');
    const checkIn: CheckIn = {
      id: this.token('check-in'), direction: 'SENT', prompt: prompt ?? 'How can I support you right now?', response: null,
      status: 'PENDING', createdAt: '2026-12-22T12:00:00.000Z', expiresAt: '2026-12-23T00:00:00.000Z', answeredAt: null,
    };
    this.checkIns = [checkIn];
    return { status: 201, body: checkIn };
  }

  private settleCheckIn(id: string, action: string, { response }: Record<string, string>): Answer {
    const checkIn = this.checkIns.find((candidate) => candidate.id === id);
    if (!checkIn) return refusal(404, 'Not found');
    if (action === 'dismiss') {
      this.checkIns = [];
      return { status: 204 };
    }
    const answered: CheckIn = { ...checkIn, response: response!, status: 'ANSWERED', answeredAt: '2026-12-22T12:05:00.000Z' };
    this.checkIns = [answered];
    return { status: 201, body: answered };
  }

  private token(kind: string): string {
    return `synthetic-${kind}-${++this.counter}`;
  }
}

export { PASSWORD };

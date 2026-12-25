import { ANSWER_TIME_MS, ApiError, exchange, ForeignError } from './http';
import { StaleIdentityError } from './identity-epoch';
import { renewProvider, type ProviderTokens } from './oidc';
import type { SessionStore, SessionTokens } from './session-store';
import type { AuthResponse } from './types';

/** A token that ends any moment would not be valid any more when the request arrives. */
const RESERVE_MS = 30_000;

/** The first 401 can mean that a token ended, the next one that another tab renewed at the same time. */
const ATTEMPTS = 3;

interface Message {
  method?: 'GET' | 'POST' | 'PATCH' | 'DELETE';
  body?: unknown;
  /** The request goes on even if the page is closed. */
  keepalive?: boolean;
}

/** Lunara wants its own token, a proxy in front of it the one of the provider. */
type Credentials = Partial<Pick<SessionTokens, 'accessToken' | 'oidc'>>;

/** Stores the next tokens in the place of the previous ones. */
type Keep = (previous: SessionTokens, next: SessionTokens) => Promise<void>;

/** What happens to a session without this tab asking for it. */
export interface SessionEvents {
  /** Another tab signed out, or somebody signed in there. */
  onReplaced: () => void;
  /** The server or the provider accepts it no longer. */
  onEnded: () => void;
}

function areValid({ validFrom, validUntil }: SessionTokens): boolean {
  const now = Date.now();
  // After a clock was set back, an old token would look as if it had just been issued.
  return now >= validFrom && now < validUntil - RESERVE_MS;
}

function tokensOf(answer: AuthResponse, provider?: ProviderTokens): SessionTokens {
  const validFrom = Date.now();
  return {
    accessToken: answer.accessToken,
    refreshToken: answer.refreshToken,
    renewalId: crypto.randomUUID(),
    userId: answer.user.id,
    validFrom,
    validUntil: validFrom + Math.min(answer.expiresInSeconds, provider?.lifetimeSeconds ?? Infinity) * 1_000,
    ...(provider ? { oidc: provider.session } : {}),
  };
}

function isUnauthorized(error: unknown): boolean {
  return error instanceof ForeignError ? error.foreignStatus === 401 : error instanceof ApiError && error.status === 401;
}

/** Only an explicit answer ends a session. Outages, rate limits and the pages of a proxy do not. */
function endsSession(error: unknown): boolean {
  return error instanceof ApiError && [400, 401, 403].includes(error.status);
}

/**
 * All tabs share one stored session, and a refresh token is good for one renewal only. A tab that the
 * browser has suspended can keep the lock for good, so the others wait no longer than a renewal takes.
 */
async function oneTabAtATime<Result>(work: (exclusive: boolean) => Promise<Result>): Promise<Result> {
  const locks = navigator.locks as LockManager | undefined;
  if (!locks) return work(false);
  let running = false;
  try {
    return await locks.request('lunara-session-renewal', { signal: AbortSignal.timeout(2 * ANSWER_TIME_MS) }, () => {
      running = true;
      return work(true);
    });
  } catch (error) {
    if (running) throw error;
    return work(false);
  }
}

/** The signed-in session of this browser. Other tabs change it too, so the stored record has the last word. */
export class Session {
  private tokens: SessionTokens | null = null;
  /** Ends the requests of a session that is over, with the reason for it. */
  private running = new AbortController();
  private renewal: Promise<void> | null = null;

  constructor(
    private readonly origin: string,
    private readonly store: SessionStore,
    private readonly events: SessionEvents,
  ) {}

  /** Continues the stored session without asking the server, and says whose it is if that is known. */
  async restore(): Promise<{ userId: string | null } | null> {
    this.close();
    const { signal } = this.running = new AbortController();
    const tokens = await this.store.load();
    signal.throwIfAborted();
    this.tokens = tokens;
    return tokens && { userId: tokens.userId };
  }

  /** Signs in with whatever proves who it is. A failed attempt changes nothing. */
  async open(path: string, body: unknown, provider?: ProviderTokens): Promise<AuthResponse> {
    this.close();
    const { signal } = this.running = new AbortController();
    const answer = await this.send<AuthResponse>(path, { method: 'POST', body }, provider ? { oidc: provider.session } : {}, signal);
    const tokens = tokensOf(answer, provider);
    await this.store.save(tokens);
    if (signal.aborted) await this.store.remove(tokens);
    signal.throwIfAborted();
    this.tokens = tokens;
    return answer;
  }

  /** Forgets the session in this browser at once. The server hears of it afterwards and may take its time. */
  async end(): Promise<void> {
    const own = this.tokens;
    this.close();
    if (!own) return;
    const tokens = await this.take(own);
    void this.revoke(tokens).catch(() => undefined);
  }

  /** Sends a request for the person who is signed in, and renews the session first where that is due. */
  async request<Answer>(path: string, message: Message = {}): Promise<Answer> {
    const { signal } = this.running;
    for (let attempt = 1; ; attempt += 1) {
      if (this.tokens && !areValid(this.tokens)) await this.renew(this.tokens);
      signal.throwIfAborted();
      const { tokens } = this;
      if (!tokens) throw new StaleIdentityError();
      try {
        return await this.send<Answer>(path, message, tokens, signal);
      } catch (error) {
        if (!isUnauthorized(error)) throw error;
        // Whoever reports a 401 to the app makes it end the session, and nobody has rejected that one.
        if (attempt === ATTEMPTS) throw new ApiError(503, 'The server does not accept the renewed session');
        await this.renew(tokens);
      }
    }
  }

  private close(reason: Error = new StaleIdentityError()): void {
    this.running.abort(reason);
    this.tokens = null;
    this.renewal = null;
  }

  /** Requests that run side by side share one renewal. */
  private async renew(used: SessionTokens): Promise<void> {
    if (this.tokens !== used) return;
    const { signal } = this.running;
    const renewal = this.renewal ?? oneTabAtATime((exclusive) => this.renewStored(used, signal, exclusive)).finally(() => {
      if (this.renewal === renewal) this.renewal = null;
    });
    this.renewal = renewal;
    await renewal;
  }

  private async renewStored(used: SessionTokens, signal: AbortSignal, exclusive: boolean): Promise<void> {
    signal.throwIfAborted();
    const stored = await this.store.load();
    signal.throwIfAborted();
    if (!stored || !this.isSameSession(stored, used)) return this.giveWay();
    // Another tab was faster.
    if (stored.renewalId !== used.renewalId && areValid(stored)) {
      this.tokens = stored;
      return;
    }
    // Lunara's own rotation is idempotent, but the external provider's token
    // is single-use. Never fall back to an unlocked provider exchange when
    // the browser suspended another tab or has no Web Locks.
    if (stored.oidc && !exclusive) throw new ApiError(503, 'Another tab may be renewing the identity provider session');
    try {
      const renewed = await this.trade(stored, async (previous, next) => {
        if (!(await this.store.replace(previous, next))) {
          signal.throwIfAborted();
          this.giveWay();
        }
      }, signal);
      signal.throwIfAborted();
      this.tokens = renewed;
    } catch (error) {
      if (!endsSession(error)) throw error;
      if (!(await this.store.remove(stored))) this.giveWay();
      const ended = new ApiError(401, 'The session has ended');
      this.close(ended);
      this.events.onEnded();
      throw ended;
    }
  }

  /** New tokens for old ones. The provider comes first, because its token opens the way to Lunara. */
  private async trade(tokens: SessionTokens, keep: Keep, signal?: AbortSignal): Promise<SessionTokens> {
    signal?.throwIfAborted();
    // A caller may disappear after the provider consumes its old token. Let
    // the bounded provider request finish and persist rotation under the lock,
    // without borrowing or overwriting another account's credentials.
    const provider = tokens.oidc && await renewProvider(tokens.oidc);
    // The provider accepts the previous token no longer, so the new one is kept even if Lunara does not answer.
    if (provider) await keep(tokens, { ...tokens, oidc: provider.session });
    const answer = await this.send<AuthResponse>('/api/v1/auth/refresh', {
      method: 'POST',
      body: {
        refreshToken: tokens.refreshToken,
        refreshRequestId: tokens.renewalId,
        ...(provider ? { oidcAccessToken: provider.session.accessToken } : {}),
      },
    }, provider ? { oidc: provider.session } : {}, signal);
    const renewed = tokensOf(answer, provider);
    await keep(tokens, renewed);
    return renewed;
  }

  /** Takes the session out of the browser. Another tab may have renewed it, or signed in as somebody else. */
  private async take(own: SessionTokens): Promise<SessionTokens> {
    for (;;) {
      const stored = await this.store.load();
      if (!stored || !this.isSameSession(stored, own)) return own;
      if (await this.store.remove(stored)) return stored;
    }
  }

  private async revoke(tokens: SessionTokens): Promise<void> {
    const { refreshToken, ...credentials } = areValid(tokens) ? tokens : await this.trade(tokens, () => Promise.resolve());
    await this.send('/api/v1/auth/logout', { method: 'POST', body: { refreshToken }, keepalive: true }, credentials);
  }

  private isSameSession(stored: SessionTokens, own: SessionTokens): boolean {
    return stored.renewalId === own.renewalId || (own.userId !== null && stored.userId === own.userId);
  }

  private giveWay(): never {
    this.close();
    this.events.onReplaced();
    throw new StaleIdentityError();
  }

  private async send<Answer>(
    path: string,
    { method = 'GET', body, keepalive = false }: Message,
    { accessToken, oidc }: Credentials,
    signal?: AbortSignal,
  ): Promise<Answer> {
    const url = new URL(path, this.origin);
    if (url.origin !== this.origin) throw new Error('A token never leaves for another server');
    const headers = new Headers({ Accept: 'application/json' });
    if (body !== undefined) headers.set('Content-Type', 'application/json');
    if (accessToken) headers.set('X-Lunara-Authorization', `Bearer ${accessToken}`);
    if (oidc) headers.set('Authorization', `Bearer ${oidc.accessToken}`);
    return exchange(url, { method, headers, keepalive, ...(body === undefined ? {} : { body: JSON.stringify(body) }) }, signal);
  }
}

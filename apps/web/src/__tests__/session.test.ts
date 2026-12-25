import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { isTemporaryFailure } from '../http';
import { StaleIdentityError } from '../identity-epoch';
import { Session } from '../session';
import { BrowserSessionStore } from '../session-store';
import { emptyDatabase } from './support/database';
import { FakeServer, PASSWORD } from './support/fake-server';

const ORIGIN = 'https://lunara.example.test';
const LOGIN = '/api/v1/auth/login';
const REFRESH = '/api/v1/auth/refresh';
const PERIODS = '/api/v1/periods';
const MINUTE = 60_000;

type Respond = (url: URL, init: RequestInit) => Promise<Response> | Response | undefined;

const store = new BrowserSessionStore();
let server: FakeServer;

/** One tab of the browser. All of them share the stored session. */
function openTab() {
  const onReplaced = vi.fn();
  const onEnded = vi.fn();
  return { session: new Session(ORIGIN, store, { onReplaced, onEnded }), onReplaced, onEnded };
}

function signIn(session: Session, username = 'alex') {
  return session.open(LOGIN, { username, password: PASSWORD });
}

async function signedInTab(username?: string) {
  const tab = openTab();
  await signIn(tab.session, username);
  return tab;
}

/** Another tab, or the same one after a reload. */
async function restoredTab() {
  const tab = openTab();
  await tab.session.restore();
  return tab;
}

/** Answers some requests in the place of the server. */
function intercept(respond: Respond): void {
  const answer = server.fetch;
  vi.stubGlobal('fetch', vi.fn(async (input: URL, init: RequestInit) => (await respond(input, init)) ?? answer(input, init)));
}

const json = (body: unknown, status = 200) => new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } });
const page = (status: number) => new Response('<html>Synthetic page</html>', { status, headers: { 'Content-Type': 'text/html' } });

/** An answer that waits until it is let go, and says when it has been asked for. */
function held(response: () => Response) {
  let release!: () => void;
  let notify!: () => void;
  const released = new Promise<void>((resolve) => { release = resolve; });
  const requested = new Promise<void>((resolve) => { notify = resolve; });
  return {
    release, requested,
    answer: async () => {
      notify();
      await released;
      return response();
    },
  };
}

const passTime = (milliseconds: number) => vi.setSystemTime(Date.now() + milliseconds);

beforeEach(async () => {
  vi.useFakeTimers({ toFake: ['Date'] });
  await emptyDatabase();
  server = new FakeServer();
  vi.stubGlobal('fetch', server.fetch);
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

describe('a signed-in session', () => {
  it('shows its token to its own server only', async () => {
    const { session } = await signedInTab();
    const sent: Array<string | null> = [];
    intercept((_url, init) => {
      sent.push(new Headers(init.headers).get('X-Lunara-Authorization'));
      return undefined;
    });
    await session.request(PERIODS);
    await expect(session.request('https://lunara.example.test.evil.invalid/api/v1/me')).rejects.toThrow();
    await expect(session.request('//evil.invalid/api/v1/me')).rejects.toThrow();
    expect(sent).toEqual([expect.stringMatching(/^Bearer synthetic-access-/u)]);
  });

  it('is renewed shortly before its token ends, without a refused request', async () => {
    const { session } = await signedInTab();
    passTime(14 * MINUTE);
    await session.request(PERIODS);
    expect(server.count(`POST ${REFRESH}`)).toBe(0);
    passTime(MINUTE);
    await session.request(PERIODS);
    expect(server.requests.slice(-3)).toEqual([`GET ${PERIODS}`, `POST ${REFRESH}`, `GET ${PERIODS}`]);
  });

  it('is renewed first if the clock was set back, because nobody knows its age', async () => {
    const { session } = await signedInTab();
    passTime(-2 * 60 * MINUTE);
    await session.request(PERIODS);
    expect(server.requests.slice(-2)).toEqual([`POST ${REFRESH}`, `GET ${PERIODS}`]);
  });

  it('is renewed once for all requests that run side by side', async () => {
    const { session } = await signedInTab();
    server.expireAccessTokens();
    await Promise.all([session.request(PERIODS), session.request('/api/v1/me'), session.request('/api/v1/predictions')]);
    expect(server.count(`POST ${REFRESH}`)).toBe(1);
  });

  it('survives a server that does not accept what it has just issued', async () => {
    const { session, onEnded } = await signedInTab();
    intercept(({ pathname }) => (pathname === PERIODS ? json({ statusCode: 401, message: 'Unauthorized' }, 401) : undefined));
    const failure = await session.request(PERIODS).catch((error: unknown) => error);
    expect(isTemporaryFailure(failure)).toBe(true);
    expect(server.count(`POST ${REFRESH}`)).toBe(2);
    expect(onEnded).not.toHaveBeenCalled();
    await expect(store.load()).resolves.not.toBeNull();
  });
});

describe('a renewal', () => {
  it.each(['offline', 'proxy', 429, 500, 503] as const)('that meets an outage keeps the session (%s)', async (outage) => {
    const { session, onEnded } = await signedInTab();
    passTime(16 * MINUTE);
    server.outage = outage;
    const failure = await session.request(PERIODS).catch((error: unknown) => error);
    // The app deletes its copy of the data when a session ends, so an outage must never look like that.
    expect(isTemporaryFailure(failure)).toBe(true);
    expect(onEnded).not.toHaveBeenCalled();
    server.outage = null;
    await expect(session.request(PERIODS)).resolves.toEqual([]);
  });

  it.each([200, 400, 401, 403])('that is answered by the page of a proxy keeps the session (%i)', async (status) => {
    const { session, onEnded } = await signedInTab();
    passTime(16 * MINUTE);
    intercept(({ pathname }) => (pathname === REFRESH ? page(status) : undefined));
    const failure = await session.request(PERIODS).catch((error: unknown) => error);
    expect(isTemporaryFailure(failure)).toBe(true);
    expect(onEnded).not.toHaveBeenCalled();
    vi.stubGlobal('fetch', server.fetch);
    await expect(session.request(PERIODS)).resolves.toEqual([]);
  });

  it.each([400, 401, 403])('that Lunara refuses ends the session (%i)', async (status) => {
    const { session, onEnded } = await signedInTab();
    passTime(16 * MINUTE);
    intercept(({ pathname }) => (pathname === REFRESH ? json({ statusCode: status, message: 'Synthetic refusal' }, status) : undefined));
    const requests = [session.request(PERIODS), session.request('/api/v1/me')].map((request) => expect(request).rejects.toMatchObject({ status: 401 }));
    await Promise.all(requests);
    expect(onEnded).toHaveBeenCalledTimes(1);
    await expect(store.load()).resolves.toBeNull();
  });

  it('whose answer got lost is repeated, also after a reload', async () => {
    const { session } = await signedInTab();
    passTime(16 * MINUTE);
    server.loseAnswerOf = REFRESH;
    await expect(session.request(PERIODS)).rejects.toMatchObject({ status: 0 });

    const reloaded = await restoredTab();
    await expect(reloaded.session.request(PERIODS)).resolves.toEqual([]);
    expect(reloaded.onEnded).not.toHaveBeenCalled();
  });
});

describe('several tabs', () => {
  it('share one renewal, and a tab takes over what another one has renewed', async () => {
    const first = await signedInTab();
    const second = await restoredTab();
    passTime(16 * MINUTE);
    await Promise.all([first, second].map(({ session }) => session.request(PERIODS)));
    expect(server.count(`POST ${REFRESH}`)).toBe(1);
    for (const { onEnded, onReplaced } of [first, second]) {
      expect(onEnded).not.toHaveBeenCalled();
      expect(onReplaced).not.toHaveBeenCalled();
    }
  });

  it('stay signed in although every renewal ends the token of the others', async () => {
    const tabs = [await signedInTab(), await restoredTab(), await restoredTab()];
    for (let visit = 0; visit < 5; visit += 1) {
      server.expireAccessTokens();
      await Promise.all(tabs.map(({ session }) => session.request(PERIODS)));
    }
    for (const { onEnded } of tabs) expect(onEnded).not.toHaveBeenCalled();
  });

  it('notice that somebody else has signed in, and leave that session alone', async () => {
    const { session, onReplaced } = await signedInTab();
    await signedInTab('kim');
    server.expireAccessTokens();
    await expect(session.request(PERIODS)).rejects.toThrow(StaleIdentityError);
    expect(onReplaced).toHaveBeenCalledTimes(1);
    const { session: current } = await restoredTab();
    await expect(current.request('/api/v1/me')).resolves.toMatchObject({ username: 'kim' });
  });

  it('notice that another one has signed out', async () => {
    const { session, onReplaced } = await signedInTab();
    const other = await restoredTab();
    await other.session.end();
    await vi.waitFor(() => expect(server.count('POST /api/v1/auth/logout')).toBe(1));
    await expect(session.request(PERIODS)).rejects.toThrow(StaleIdentityError);
    expect(onReplaced).toHaveBeenCalledTimes(1);
  });

  it('do not wait for ever for one that the browser has suspended', async () => {
    const { session } = await signedInTab();
    vi.spyOn(AbortSignal, 'timeout').mockReturnValue(AbortSignal.abort());
    let resume!: () => void;
    const suspended = navigator.locks.request('lunara-session-renewal', () => new Promise<void>((resolve) => { resume = resolve; }));
    passTime(16 * MINUTE);
    await expect(session.request(PERIODS)).resolves.toEqual([]);
    resume();
    await suspended;
  });
});

describe('signing in', () => {
  it.each([
    ['data', () => json([{ id: 'private' }])], ['nothing', () => new Response(null, { status: 204 })],
    ['a refusal', () => json({ statusCode: 403, message: 'private' }, 403)], ['a 401', () => json({ statusCode: 401, message: 'Unauthorized' }, 401)],
  ])('keeps a late answer for the previous account away from the next one (%s)', async (_, response) => {
    const { session } = await signedInTab();
    const late = held(response);
    intercept(({ pathname }) => (pathname === '/api/v1/import' ? late.answer() : undefined));
    const request = expect(session.request('/api/v1/import', { method: 'POST', body: {} })).rejects.toThrow(StaleIdentityError);
    await late.requested;
    await signIn(session, 'kim');
    late.release();
    await request;
    // The account of the request has changed, so nobody sends it again or renews anything for it.
    expect(server.count(`POST ${REFRESH}`)).toBe(0);
    await expect(session.request('/api/v1/me')).resolves.toMatchObject({ username: 'kim' });
  });

  it('counts for the last attempt only', async () => {
    const { session } = openTab();
    const late = held(() => json({}));
    let attempts = 0;
    intercept(({ pathname }) => (pathname === LOGIN && (attempts += 1) === 1 ? late.answer() : undefined));
    const first = expect(signIn(session, 'alex')).rejects.toThrow(StaleIdentityError);
    await late.requested;
    await signIn(session, 'kim');
    late.release();
    await first;
    await expect(store.load()).resolves.toMatchObject({ userId: 'kim-id' });
  });

  it('with a wrong password leaves the session of another tab alone', async () => {
    const { session } = await signedInTab();
    const other = openTab();
    await expect(other.session.open(LOGIN, { username: 'kim', password: 'wrong' })).rejects.toMatchObject({ status: 401 });
    expect(other.onEnded).not.toHaveBeenCalled();
    await expect(session.request('/api/v1/me')).resolves.toMatchObject({ username: 'alex' });
  });
});

describe('signing out', () => {
  it('takes effect here at once, and the server hears of it later', async () => {
    const { session } = await signedInTab();
    const release = server.hold('/api/v1/auth/logout');
    await session.end();
    await expect(store.load()).resolves.toBeNull();
    await expect(session.request(PERIODS)).rejects.toThrow(StaleIdentityError);
    release();
  });

  it('also ends a session on the server whose token has expired', async () => {
    const { session } = await signedInTab();
    passTime(16 * MINUTE);
    await session.end();
    await vi.waitFor(() => expect(server.requests.slice(-2)).toEqual([`POST ${REFRESH}`, 'POST /api/v1/auth/logout']));
    await expect(store.load()).resolves.toBeNull();
  });

  it('is not undone by a renewal that was under way', async () => {
    const { session } = await signedInTab();
    passTime(16 * MINUTE);
    const release = server.hold(REFRESH);
    const request = expect(session.request(PERIODS)).rejects.toThrow(StaleIdentityError);
    await vi.waitFor(() => expect(server.count(`POST ${REFRESH}`)).toBe(1));
    await session.end();
    release();
    await request;
    await expect(store.load()).resolves.toBeNull();
  });
});

describe('a session with an identity provider', () => {
  const PROVIDER = 'https://id.example.test';
  const provider = {
    session: { accessToken: 'provider-access', refreshToken: 'provider-refresh', tokenEndpoint: `${PROVIDER}/token`, clientId: 'lunara-web' },
    lifetimeSeconds: 300,
  };
  let renewals: string[];

  /** The proxy in front of Lunara lets requests pass that carry the current token of the provider. */
  function standBehindProxy(answerProvider?: () => Response): { endToken: () => void } {
    let current = provider.session.accessToken;
    renewals = [];
    intercept(({ origin }, init) => {
      if (origin === PROVIDER) {
        renewals.push(new URLSearchParams(String(init.body)).get('refresh_token')!);
        if (answerProvider) return answerProvider();
        current = `provider-access-${renewals.length + 1}`;
        return json({ access_token: current, refresh_token: `provider-refresh-${renewals.length + 1}`, expires_in: 300 });
      }
      return new Headers(init.headers).get('Authorization') === `Bearer ${current}` ? undefined : page(401);
    });
    return { endToken: () => { current = ''; } };
  }

  async function signedInWithProvider() {
    const tab = openTab();
    await tab.session.open(LOGIN, { username: 'alex', password: PASSWORD }, provider);
    return tab;
  }

  it('renews both tokens before the first one of them ends', async () => {
    standBehindProxy();
    const { session } = await signedInWithProvider();
    await session.request(PERIODS);
    expect(renewals).toEqual([]);
    passTime(5 * MINUTE);
    await session.request(PERIODS);
    expect(renewals).toEqual(['provider-refresh']);
    expect(server.count(`POST ${REFRESH}`)).toBe(1);
  });

  it('does not replay a provider token when the cross-tab lock times out', async () => {
    standBehindProxy();
    const { session, onEnded } = await signedInWithProvider();
    let resume!: () => void;
    const suspended = navigator.locks.request('lunara-session-renewal', () => new Promise<void>((resolve) => { resume = resolve; }));
    const timeout = vi.spyOn(AbortSignal, 'timeout').mockReturnValue(AbortSignal.abort());
    passTime(5 * MINUTE);
    await expect(session.request(PERIODS)).rejects.toMatchObject({ status: 503 });
    expect(renewals).toEqual([]);
    expect(onEnded).not.toHaveBeenCalled();
    await expect(store.load()).resolves.toMatchObject({ oidc: provider.session });
    timeout.mockRestore();
    resume();
    await suspended;
    await expect(session.request(PERIODS)).resolves.toEqual([]);
    expect(renewals).toEqual(['provider-refresh']);
  });

  it('renews when the proxy refuses a token earlier than announced', async () => {
    const proxy = standBehindProxy();
    const { session, onEnded } = await signedInWithProvider();
    proxy.endToken();
    await expect(session.request(PERIODS)).resolves.toEqual([]);
    expect(renewals).toEqual(['provider-refresh']);
    expect(onEnded).not.toHaveBeenCalled();
  });

  it('keeps a renewed token of the provider although Lunara does not answer', async () => {
    standBehindProxy();
    const { session } = await signedInWithProvider();
    passTime(5 * MINUTE);
    server.outage = 503;
    await expect(session.request(PERIODS)).rejects.toMatchObject({ status: 503 });
    server.outage = null;
    await expect(session.request(PERIODS)).resolves.toEqual([]);
    expect(renewals).toEqual(['provider-refresh', 'provider-refresh-2']);
  });

  it('ends when the provider says so', async () => {
    standBehindProxy(() => json({ error: 'invalid_grant' }, 400));
    const { session, onEnded } = await signedInWithProvider();
    passTime(5 * MINUTE);
    await expect(session.request(PERIODS)).rejects.toMatchObject({ status: 401 });
    expect(onEnded).toHaveBeenCalledTimes(1);
    await expect(store.load()).resolves.toBeNull();
  });

  it.each([
    ['a page', () => page(400)], ['an error of its own', () => json({ error: 'server_error' }, 500)],
    ['a temporary one', () => json({ error: 'temporarily_unavailable' }, 400)], ['no token', () => json({})],
  ])('goes on when the provider answers with %s', async (_, answer) => {
    standBehindProxy(answer);
    const { session, onEnded } = await signedInWithProvider();
    passTime(5 * MINUTE);
    const failure = await session.request(PERIODS).catch((error: unknown) => error);
    expect(isTemporaryFailure(failure)).toBe(true);
    expect(onEnded).not.toHaveBeenCalled();
    await expect(store.load()).resolves.toMatchObject({ oidc: provider.session });
  });
});

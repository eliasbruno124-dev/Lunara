// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { LunaraApi } from '../api';
import { canStartOidc, finishOidcCallback, normalizeInvitationCode, startOidc, supportsOidcEnrollment } from '../oidc';
import type { SessionStore } from '../session-store';
import type { MetaResponse, OidcEnrollmentIntent } from '../types';
import { ALEX } from './support/fake-server';

const APP_ORIGIN = window.location.origin;
const ISSUER = 'https://auth.example.test/application/o/lunara/';
const PENDING = 'lunara-oidc-pkce';

function meta(enrollment = true): MetaResponse {
  return {
    name: 'Lunara', version: '1.7.0', apiVersion: 'v1', setupRequired: false, registrationEnabled: true,
    serverTime: '2026-12-22T12:00:00.000Z', gatewayMode: 'authentik', authenticationMethods: ['OIDC', 'PASSWORD'],
    ...(enrollment ? { primaryAuthenticationMethod: 'OIDC' as const } : {}),
    oidc: {
      providerName: 'Authentik', issuer: ISSUER, audience: 'lunara-api', clientId: 'lunara-web',
      discoveryUrl: `${ISSUER}.well-known/openid-configuration`, scopes: ['openid', 'profile', 'offline_access'],
      ...(enrollment
        ? { enrollment: { registration: true, invitation: true, localPasswordRequired: false, createIfMissingRequired: true } }
        : {}),
    },
  };
}

const session = { accessToken: 'provider-access', refreshToken: 'provider-refresh', tokenEndpoint: `${ISSUER}token/`, clientId: 'lunara-web' };

let requests: Array<{ url: string; body: unknown }>;
let answers: Record<string, unknown>;

/** Nothing is stored, so every test starts without a session. */
const store: SessionStore = {
  load: () => Promise.resolve(null), save: () => Promise.resolve(),
  replace: () => Promise.resolve(true), remove: () => Promise.resolve(true),
};

const openApi = () => new LunaraApi(APP_ORIGIN, { onReplaced: vi.fn(), onEnded: vi.fn() }, store);

beforeEach(() => {
  sessionStorage.clear();
  history.replaceState(null, '', '/');
  requests = [];
  answers = {
    [`${ISSUER}.well-known/openid-configuration`]: {
      issuer: ISSUER, authorization_endpoint: `${ISSUER}authorize/`, token_endpoint: `${ISSUER}token/`,
      code_challenge_methods_supported: ['S256'],
    },
    [`${ISSUER}token/`]: { access_token: 'provider-access', refresh_token: 'provider-refresh', expires_in: 300 },
    [`${APP_ORIGIN}/api/v1/auth/oidc/login`]: {
      accessToken: 'lunara-access', refreshToken: 'lunara-refresh', tokenType: 'Bearer', expiresInSeconds: 900, sessionId: 'session-id', user: ALEX,
    },
  };
  vi.stubGlobal('fetch', (url: URL, { body }: RequestInit) => {
    requests.push({ url: url.href, body: body instanceof URLSearchParams ? Object.fromEntries(body) : JSON.parse(String(body ?? 'null')) });
    return Promise.resolve(new Response(JSON.stringify(answers[url.href]), { headers: { 'Content-Type': 'application/json' } }));
  });
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
  vi.restoreAllMocks();
});

/** Leaves for the provider and comes back with what it adds to the address. */
async function visitProvider(intent: OidcEnrollmentIntent, answer: Record<string, string> = { code: 'synthetic-code' }): Promise<URL> {
  const assign = vi.spyOn(window.location, 'assign').mockImplementation(() => undefined);
  await startOidc(meta(), intent);
  const authorization = new URL(String(assign.mock.lastCall![0]));
  const query = new URLSearchParams({ state: authorization.searchParams.get('state')!, ...answer });
  history.replaceState(null, '', `/auth/callback?${query}`);
  return authorization;
}

describe('what somebody can do at an identity provider', () => {
  it('is only to sign in, unless the server says that it creates accounts', () => {
    const intents = ['login', 'new-tracker', 'partner'] as const;
    expect(intents.map((intent) => canStartOidc(meta(false), intent))).toEqual([true, false, false]);
    expect(intents.map((intent) => canStartOidc(meta(), intent))).toEqual([true, true, true]);
    expect([meta(false), meta()].map(supportsOidcEnrollment)).toEqual([false, true]);
  });

  it('needs a session that can be renewed', () => {
    const { oidc, ...rest } = meta();
    expect(canStartOidc({ ...rest, oidc: { ...oidc!, scopes: ['openid'] } })).toBe(false);
    expect(canStartOidc(rest)).toBe(false);
  });

  it.each([
    [{ kind: 'login' }, {}],
    [{ kind: 'new-tracker', preferredLanguage: 'EN' }, { createIfMissing: true, preferredLanguage: 'EN' }],
    [{ kind: 'partner', invitationCode: 'ABCD2345', preferredLanguage: 'DE' }, { invitationCode: 'ABCD2345', preferredLanguage: 'DE' }],
  ] satisfies Array<[OidcEnrollmentIntent, object]>)('tells the server exactly one wish (%o)', async (intent, fields) => {
    await openApi().oidcLogin({ session, lifetimeSeconds: 300 }, intent);
    expect(requests).toEqual([{
      url: `${APP_ORIGIN}/api/v1/auth/oidc/login`,
      body: { accessToken: 'provider-access', deviceName: 'Lunara Web App', ...fields },
    }]);
  });
});

describe('an invitation code', () => {
  it('is accepted in any spelling, but only with letters that nobody mixes up', () => {
    expect(normalizeInvitationCode(' abcd2345 ')).toBe('ABCD2345');
    expect(normalizeInvitationCode('ABCO2345')).toBeNull();
    expect(normalizeInvitationCode('ABC123')).toBeNull();
  });
});

describe('the way to the provider and back', () => {
  it('ends with the wish it began with, and works only once', async () => {
    const authorization = await visitProvider({ kind: 'partner', invitationCode: ' abcd2345 ', preferredLanguage: 'EN' });
    expect(Object.fromEntries(authorization.searchParams)).toMatchObject({
      client_id: 'lunara-web', response_type: 'code', code_challenge_method: 'S256', redirect_uri: `${APP_ORIGIN}/auth/callback`,
    });
    // The code stays in the browser, the provider has no business with it.
    expect(authorization.href).not.toContain('ABCD2345');

    const api = openApi();
    await expect(finishOidcCallback(api)).resolves.toMatchObject({ user: ALEX });
    expect(requests.slice(-2)).toMatchObject([
      { body: { grant_type: 'authorization_code', code: 'synthetic-code', client_id: 'lunara-web' } },
      { body: { accessToken: 'provider-access', invitationCode: 'ABCD2345', preferredLanguage: 'EN' } },
    ]);
    expect(window.location.href).toBe(`${APP_ORIGIN}/`);
    expect(sessionStorage.getItem(PENDING)).toBeNull();

    history.replaceState(null, '', `/auth/callback?code=synthetic-code&state=${authorization.searchParams.get('state')}`);
    await expect(finishOidcCallback(api)).rejects.toThrow('Incomplete');
  });

  it('starts a session that is renewed before the token of the provider ends', async () => {
    const save = vi.spyOn(store, 'save');
    await visitProvider({ kind: 'login' });
    await finishOidcCallback(openApi());
    const [tokens] = save.mock.lastCall!;
    expect(tokens).toMatchObject({ accessToken: 'lunara-access', oidc: session });
    expect(tokens.validUntil - tokens.validFrom).toBe(300_000);
  });

  it('hands over a token instead of signing in if an account is to be connected', async () => {
    await visitProvider({ kind: 'link', userId: ALEX.id });
    await expect(finishOidcCallback(openApi())).resolves.toMatchObject({ linkAccessToken: 'provider-access', linkUserId: ALEX.id });
    expect(requests.filter(({ url }) => url.startsWith(APP_ORIGIN))).toEqual([]);
  });

  it.each([
    ['somebody declines', { error: 'access_denied' }], ['the answer belongs to another attempt', { code: 'synthetic-code', state: 'other' }],
    ['there is no code', {}],
  ])('signs nobody in if %s', async (_, answer: Record<string, string>) => {
    await visitProvider({ kind: 'login' }, answer);
    await expect(finishOidcCallback(openApi())).rejects.toThrow();
    expect(requests).toHaveLength(1);
    expect(window.location.pathname).toBe('/');
  });

  it('is only valid for ten minutes', async () => {
    vi.useFakeTimers({ toFake: ['Date'] });
    await visitProvider({ kind: 'login' });
    vi.setSystemTime(Date.now() + 10 * 60_000 + 1);
    await expect(finishOidcCallback(openApi())).rejects.toThrow('could not be verified');
  });

  it.each([
    ['another issuer', { issuer: 'https://evil.invalid/' }], ['no encryption', { token_endpoint: 'http://auth.example.test/token/' }],
    ['no protection of the code', { code_challenge_methods_supported: ['plain'] }],
  ])('is not taken to a provider with %s', async (_, change) => {
    const assign = vi.spyOn(window.location, 'assign').mockImplementation(() => undefined);
    const discovery = `${ISSUER}.well-known/openid-configuration`;
    answers[discovery] = { ...(answers[discovery] as object), ...change };
    await expect(startOidc(meta())).rejects.toThrow();
    expect(assign).not.toHaveBeenCalled();
  });

  it('is not needed anywhere else', async () => {
    await expect(finishOidcCallback(openApi())).resolves.toBeNull();
  });
});

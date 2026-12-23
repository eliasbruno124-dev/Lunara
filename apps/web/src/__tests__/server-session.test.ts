// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { freshBrowser, openApp, setOnline, signedIn } from './support/browser';
import { stored } from './support/database';
import { ALEX, KIM, PASSWORD, SAM, type FakeServer } from './support/fake-server';

const PERIOD = { id: 'period-1', startDate: '2026-12-01', endDate: '2026-12-05', version: 1 };

let server: FakeServer;

beforeEach(async () => {
  server = await freshBrowser();
  server.periods.set(ALEX.id, [PERIOD]);
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.unstubAllEnvs();
  vi.useRealTimers();
});

describe('a session that the server ended', () => {
  /** Alex enters something without a connection and afterwards the session is over. */
  async function endedWithUnsentEntry() {
    const lunara = await signedIn();
    setOnline(false);
    await lunara.periods.add('2026-11-01', '2026-11-04');
    setOnline(true);
    server.revokeSessions();
    await lunara.data.update();
    await vi.waitFor(() => expect(lunara.store.state.user).toBeNull());
    return lunara;
  }

  it('takes the copy of the data along, also at the next start', async () => {
    await signedIn();
    await expect(stored('periods')).resolves.toHaveLength(1);
    server.revokeSessions();

    const reopened = await openApp();
    await vi.waitFor(() => expect(reopened.store.state).toMatchObject({
      user: null, periods: [], entryProblem: 'sessionExpired', unsent: null,
    }));
    await expect(stored('periods')).resolves.toEqual([]);
    await expect(stored('secrets')).resolves.toEqual([]);
    await expect(stored('settings')).resolves.toEqual([false, server.meta]);

    // The message belongs to the ended session. Later visits start with a plain sign-in page.
    expect((await openApp()).store.state.entryProblem).toBeNull();
  });

  it('keeps changes that never arrived and sends them after the next sign-in', async () => {
    const lunara = await endedWithUnsentEntry();
    expect(lunara.store.state).toMatchObject({
      periods: [], entryProblem: 'sessionExpired', unsent: { username: 'alex', count: 1 },
    });
    await expect(stored('periods')).resolves.toEqual([]);

    const reopened = await openApp();
    expect(reopened.store.state.unsent).toEqual({ username: 'alex', count: 1 });
    await reopened.account.signIn('alex', PASSWORD);
    expect(server.periods.get(ALEX.id)?.map(({ startDate }) => startDate)).toEqual(['2026-11-01', '2026-12-01']);
    expect(reopened.store.state).toMatchObject({ unsent: null, sync: { waiting: 0, refused: [] } });
    await expect(stored('mutations')).resolves.toEqual([]);
  });

  it('never sends the waiting changes for another account', async () => {
    const lunara = await endedWithUnsentEntry();
    const attempts = server.count('POST /api/v1/sync');
    await lunara.account.signIn('kim', PASSWORD);
    expect(lunara.store.state).toMatchObject({ user: { username: 'kim' }, periods: [], unsent: null });
    await expect(stored('mutations')).resolves.toEqual([]);
    expect(server.periods.get(KIM.id)).toEqual([]);
    expect(server.count('POST /api/v1/sync')).toBe(attempts);
  });

  it('forgets the waiting changes on request', async () => {
    const lunara = await endedWithUnsentEntry();
    await lunara.account.discardUnsent();
    expect(lunara.store.state.unsent).toBeNull();
    await expect(stored('mutations')).resolves.toEqual([]);
    expect((await openApp()).store.state).toMatchObject({ unsent: null, entryProblem: null });
  });
});

describe('a server that is away', () => {
  it.each(['offline', 'proxy', 429, 500, 502] as const)('keeps the session and the last known data (%s)', async (outage) => {
    await signedIn();
    server.outage = outage;
    const reopened = await openApp();
    expect(reopened.store.state).toMatchObject({ user: { username: 'alex' }, serverReachable: false, entryProblem: null });
    expect(reopened.store.state.periods).toMatchObject([{ startDate: '2026-12-01' }]);

    server.outage = null;
    await reopened.data.update();
    expect(reopened.store.state.serverReachable).toBe(true);
  });

  it.each(['offline', 'proxy', 429, 500, 502] as const)('gets what somebody wrote meanwhile once it is back (%s)', async (outage) => {
    const lunara = await signedIn();
    server.outage = outage;
    await lunara.periods.add('2026-11-01', '2026-11-04');
    await lunara.data.update();
    expect(lunara.store.state.sync).toMatchObject({ waiting: 1, refused: [] });

    server.outage = null;
    await lunara.data.update({ force: true });
    expect(lunara.store.state.sync).toMatchObject({ waiting: 0, refused: [] });
    expect(server.periods.get(ALEX.id)).toHaveLength(2);
  });

  it.each([200, 400, 401, 403, 404, 405, 413, 502])('is not mistaken for a page that a proxy sends instead (%i)', async (status) => {
    const lunara = await signedIn();
    vi.stubGlobal('fetch', () =>
      Promise.resolve(new Response('<html>Synthetic page</html>', { status, headers: { 'Content-Type': 'text/html' } })));
    await lunara.periods.add('2026-11-01', '2026-11-04');
    await lunara.data.update({ force: true });
    for (const app of [lunara, await openApp()]) {
      expect(app.store.state).toMatchObject({
        user: { username: 'alex' }, entryProblem: null, serverReachable: false, sync: { waiting: 1, refused: [] },
        periods: [{ startDate: '2026-12-01' }, { startDate: '2026-11-01' }],
      });
    }
  });
});

describe('signing out', () => {
  it('works without a connection', async () => {
    const lunara = await signedIn();
    setOnline(false);
    await lunara.account.signOut();
    await expect(stored('periods')).resolves.toEqual([]);
    setOnline(true);
    expect((await openApp()).store.state).toMatchObject({ user: null, entryProblem: null });
  });

  it('does not wait for a server that keeps silent', async () => {
    const lunara = await signedIn();
    server.hold('/api/v1/periods');
    server.hold('/api/v1/auth/logout');
    const visit = lunara.data.update();
    await vi.waitFor(() => expect(server.count('GET /api/v1/periods')).toBe(2));
    await lunara.account.signOut();
    expect(lunara.store.state).toMatchObject({ user: null, periods: [], entryProblem: null });
    for (const store of ['periods', 'mutations', 'secrets'] as const) await expect(stored(store)).resolves.toEqual([]);
    await visit;
    expect((await openApp()).store.state).toMatchObject({ user: null, entryProblem: null });
  });
});

describe('an invitation in the address', () => {
  it('is not offered to somebody who is already connected as a partner', async () => {
    history.replaceState(null, '', '/#invite=ABCD2345');
    const lunara = await openApp();
    expect(lunara.store.state.invitationCode).toBe('ABCD2345');
    await lunara.account.signIn('sam', PASSWORD);
    expect(lunara.store.state).toMatchObject({ user: { id: SAM.id }, invitationCode: null, toast: { message: 'alreadyPartner' } });
    expect(sessionStorage).toHaveLength(0);
  });

  it('waits for the confirmation of an account that could still follow it', async () => {
    history.replaceState(null, '', '/#invite=ABCD2345');
    const lunara = await openApp();
    expect(window.location.hash).toBe('');
    await lunara.account.signIn('kim', PASSWORD);
    expect(lunara.store.state).toMatchObject({ user: { role: 'TRACKER' }, invitationCode: 'ABCD2345', toast: null });

    await lunara.partner.acceptInvitation();
    expect(lunara.store.state).toMatchObject({ user: { username: 'kim', role: 'PARTNER' }, invitationCode: null, invitationProblem: null });
  });
});

describe('an entry of today', () => {
  it('counts as today for the server as well, also after a trip', async () => {
    // It is eight in the morning of the 24th in Auckland and still the evening of the 23rd in Berlin.
    vi.stubEnv('TZ', 'Pacific/Auckland');
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-23T19:00:00Z') });
    server.profile.timezone = 'Europe/Berlin';
    const lunara = await signedIn();
    await lunara.periods.add(lunara.store.state.today);
    await lunara.data.update();
    expect(lunara.store.state.sync).toMatchObject({ waiting: 0, refused: [] });
    expect(server.periods.get(ALEX.id)?.[0]).toMatchObject({ startDate: '2026-12-24' });
    expect(server.profile.timezone).toBe('Pacific/Auckland');
  });
});

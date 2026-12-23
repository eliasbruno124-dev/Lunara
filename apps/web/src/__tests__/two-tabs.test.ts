// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { freshBrowser, muteTabs, setOnline, Tab } from './support/browser';
import { stored } from './support/database';
import { ALEX, KIM, PASSWORD, type FakeServer } from './support/fake-server';

const ALEX_PERIOD = { id: 'alex-period', startDate: '2026-12-01', endDate: '2026-12-05', version: 1 };
const KIM_PERIOD = { id: 'kim-period', startDate: '2026-11-11', endDate: '2026-11-15', version: 1 };

let server: FakeServer;

beforeEach(async () => {
  server = await freshBrowser();
  server.periods.set(ALEX.id, [ALEX_PERIOD]);
  server.periods.set(KIM.id, [KIM_PERIOD]);
});

afterEach(() => {
  vi.restoreAllMocks();
});

/** Alex has signed in, and two tabs of this browser show it. */
async function twoTabs(): Promise<[Tab, Tab]> {
  const first = await Tab.open();
  await first.lunara.account.signIn('alex', PASSWORD);
  return [first, await Tab.open()];
}

const userIn = ({ lunara }: Tab) => lunara.store.state.user?.username ?? null;
const startsIn = ({ lunara }: Tab) => lunara.store.state.periods.map(({ startDate }) => startDate);
const startsAt = (id: string) => server.periods.get(id)?.map(({ startDate }) => startDate);

describe('two tabs of one browser', () => {
  it('show what the other one has entered', async () => {
    const [first, second] = await twoTabs();
    await first.lunara.periods.add('2026-11-01', '2026-11-04');
    await first.lunara.data.update();
    await second.lunara.data.update();
    expect(startsIn(second)).toEqual(['2026-12-01', '2026-11-01']);
    expect(startsAt(ALEX.id)).toEqual(['2026-11-01', '2026-12-01']);
  });

  it('stay signed in when both start with a token that is no longer good', async () => {
    await twoTabs();
    server.expireAccessTokens();
    for (const tab of await Promise.all([Tab.open(), Tab.open()])) {
      expect(tab.lunara.store.state).toMatchObject({ user: { username: 'alex' }, entryProblem: null, serverReachable: true });
      expect(startsIn(tab)).toEqual(['2026-12-01']);
    }
    expect(server.count('POST /api/v1/auth/refresh')).toBe(1);
  });

  it('speak the same language and look the same', async () => {
    const [first, second] = await twoTabs();
    await first.lunara.setLanguage('de');
    await first.lunara.setTheme('dark');
    // The browser tells every tab but the one that has changed something.
    window.dispatchEvent(new Event('storage'));
    expect(second.lunara.store.state).toMatchObject({ language: 'de', theme: 'dark' });
  });

  it('both sign out', async () => {
    const [first, second] = await twoTabs();
    await second.lunara.account.signOut();
    await vi.waitFor(() => expect(first.lunara.store.state).toMatchObject({ user: null, periods: [], starting: false }));
    expect(first.lunara.store.state.entryProblem).toBeNull();
  });

  it('both change to another account', async () => {
    const [first, second] = await twoTabs();
    await second.lunara.account.signOut();
    await second.lunara.account.signIn('kim', PASSWORD);
    await vi.waitFor(() => expect(startsIn(first)).toEqual(['2026-11-11']));
    expect(userIn(first)).toBe('kim');
  });
});

describe('a tab that has not heard of the other one', () => {
  it('saves nothing for an account that has taken the place of its own', async () => {
    const [first, second] = await twoTabs();
    muteTabs();
    await second.lunara.account.signOut();
    await second.lunara.account.signIn('kim', PASSWORD);
    expect(userIn(first)).toBe('alex');

    setOnline(false);
    await expect(first.lunara.periods.add('2026-12-20')).resolves.toBe(false);
    await vi.waitFor(() => expect(userIn(first)).toBe('kim'));
    setOnline(true);
    await second.lunara.data.update();
    expect(startsAt(KIM.id)).toEqual(['2026-11-11']);
    expect(startsAt(ALEX.id)).toEqual(['2026-12-01']);
  });

  it('leaves the language that was chosen there', async () => {
    const [first, second] = await twoTabs();
    await first.lunara.setLanguage('de');
    await second.lunara.data.update();
    expect(server.accounts.get('alex')?.preferredLanguage).toBe('DE');
  });

  it('starts anew with its next visit to the server', async () => {
    const [first, second] = await twoTabs();
    muteTabs();
    await second.lunara.account.signOut();
    await second.lunara.account.signIn('sam', PASSWORD);
    await first.lunara.data.update();
    await vi.waitFor(() => expect(userIn(first)).toBe('sam'));
    expect(first.reloads).toBe(1);
  });

  it.each([['sends it', 'alex', ['2026-12-20', '2026-12-01']], ['keeps it from everybody else', 'kim', ['2026-12-01']]])(
    'still takes an entry after the session has ended, and %s',
    async (_, username, expected) => {
      const [first, second] = await twoTabs();
      muteTabs();
      server.revokeSessions();
      await first.lunara.data.update();
      await vi.waitFor(() => expect(userIn(first)).toBeNull());

      setOnline(false);
      await expect(second.lunara.periods.add('2026-12-20')).resolves.toBe(true);
      setOnline(true);
      await second.lunara.data.update();
      await vi.waitFor(() => expect(second.lunara.store.state).toMatchObject({ user: null, unsent: { username: 'alex', count: 1 } }));

      await second.lunara.account.signIn(username, PASSWORD);
      expect(startsAt(ALEX.id)).toEqual(expected);
      expect(startsAt(KIM.id)).toEqual(['2026-11-11']);
      await expect(stored('mutations')).resolves.toEqual([]);
    },
  );
});

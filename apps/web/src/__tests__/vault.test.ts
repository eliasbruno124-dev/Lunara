// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { VaultExistsError } from '../app/local-vault';
import { storedVault } from '../vault-storage';
import { freshBrowser, muteTabs, openApp, setToday, setVisible } from './support/browser';
import { stored } from './support/database';
import { PASSWORD, type FakeServer } from './support/fake-server';

const PASSPHRASE = 'synthetic vault passphrase';
const MINUTE = 60_000;

let server: FakeServer;

beforeEach(async () => {
  server = await freshBrowser();
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.useRealTimers();
});

async function createVault() {
  const lunara = await openApp();
  await lunara.vault.create(PASSPHRASE);
  return lunara;
}

async function openVault() {
  const lunara = await openApp();
  await lunara.vault.unlock(PASSPHRASE);
  return lunara;
}

type App = Awaited<ReturnType<typeof openApp>>;

const startsIn = ({ store }: App) => store.state.periods.map(({ startDate }) => startDate);

describe('the vault in this browser', () => {
  it('stores nothing readable and needs the passphrase after a reload', async () => {
    const lunara = await createVault();
    await lunara.periods.add('2026-10-02', '2026-10-06');
    expect(JSON.stringify(await stored('secrets'))).not.toContain('2026-10-02');
    expect(await stored('periods')).toEqual([]);

    const reopened = await openApp();
    expect(reopened.store.state).toMatchObject({ localMode: true, vaultExists: true, user: null, periods: [], entry: 'local' });
    await expect(reopened.vault.unlock('another passphrase')).rejects.toThrow();
    expect(reopened.store.state.user).toBeNull();
    await reopened.vault.unlock(PASSPHRASE);
    expect(reopened.store.state.periods).toMatchObject([{ startDate: '2026-10-02', endDate: '2026-10-06' }]);
  });

  it('never talks to a server', async () => {
    const lunara = await createVault();
    const before = server.requests.length;
    await lunara.periods.add('2026-10-02');
    await lunara.data.update();
    await openApp();
    expect(server.requests).toHaveLength(before);
  });

  it('keeps cycle settings', async () => {
    const lunara = await createVault();
    await lunara.cycle.load();
    await lunara.cycle.save({ typicalCycleLengthOptional: 31, specialMode: 'POSTPARTUM' });
    const reopened = await openVault();
    await reopened.cycle.load();
    expect(reopened.store.state.profile.value).toMatchObject({ typicalCycleLengthOptional: 31, specialMode: 'POSTPARTUM' });
  });

  it('opens in a place where it is still yesterday', async () => {
    setToday('2026-12-24');
    await (await createVault()).periods.add('2026-12-24');
    setToday('2026-12-23');
    expect(startsIn(await openVault())).toEqual(['2026-12-24']);
  });

  it('is gone after deleting it', async () => {
    const lunara = await createVault();
    await lunara.periods.add('2026-10-02');
    await lunara.vault.erase();
    expect(lunara.store.state).toMatchObject({ localMode: false, vaultExists: false, user: null, periods: [], entry: 'server' });
    await expect(storedVault()).resolves.toBeUndefined();
    expect((await openApp()).store.state.localMode).toBe(false);
  });
});

describe('an open vault', () => {
  it('locks as soon as the page is hidden', async () => {
    const lunara = await createVault();
    await lunara.periods.add('2026-10-02');
    setVisible(false);
    expect(lunara.store.state).toMatchObject({ user: null, periods: [], prediction: null });
    await expect(lunara.vault.save((contents) => ({ ...contents, periods: [] }))).rejects.toThrow();
  });

  it('was never open if the page was hidden while the key was derived', async () => {
    const lunara = await openApp();
    const creating = lunara.vault.create(PASSPHRASE);
    setVisible(false);
    await expect(creating).rejects.toThrow();
    expect(lunara.store.state.user).toBeNull();
    await expect(storedVault()).resolves.toBeUndefined();
  });

  it('waits five minutes for a file, because phones hide the page while somebody looks for it', async () => {
    const lunara = await createVault();
    vi.useFakeTimers();
    lunara.vault.awaitFile(true);
    setVisible(false);
    vi.advanceTimersByTime(4 * MINUTE);
    expect(lunara.store.state.user).not.toBeNull();
    vi.advanceTimersByTime(MINUTE);
    expect(lunara.store.state.user).toBeNull();
  });

  it('is open for a file only until it has arrived', async () => {
    const lunara = await createVault();
    lunara.vault.awaitFile(true);
    setVisible(false);
    setVisible(true);
    lunara.vault.awaitFile(false);
    expect(lunara.store.state.user).not.toBeNull();
    setVisible(false);
    expect(lunara.store.state.user).toBeNull();
  });

  it('locks after a quarter of an hour without input', async () => {
    const lunara = await createVault();
    vi.useFakeTimers();
    lunara.vault.postponeLock();
    vi.advanceTimersByTime(14 * MINUTE);
    window.dispatchEvent(new Event('pointerdown'));
    vi.advanceTimersByTime(14 * MINUTE);
    expect(lunara.store.state.user).not.toBeNull();
    vi.advanceTimersByTime(MINUTE);
    expect(lunara.store.state.user).toBeNull();
  });
});

describe('a vault in two tabs', () => {
  it('shows in one of them what the other one has saved', async () => {
    const first = await createVault();
    const second = await openVault();
    await first.periods.add('2026-10-02', '2026-10-06');
    await vi.waitFor(() => expect(startsIn(second)).toEqual(['2026-10-02']));
  });

  it('keeps the entries of both, although neither has heard of the other', async () => {
    const first = await createVault();
    const second = await openVault();
    muteTabs();
    await first.periods.add('2026-10-02', '2026-10-06');
    await expect(second.periods.add('2026-11-01', '2026-11-05')).resolves.toBe(true);
    expect(startsIn(second)).toEqual(['2026-11-01', '2026-10-02']);
    expect(startsIn(await openVault())).toEqual(['2026-11-01', '2026-10-02']);
  });

  it('loses nothing that is saved while the other one is opening it', async () => {
    const first = await createVault();
    const second = await openApp();
    const [, saved] = await Promise.all([second.vault.unlock(PASSPHRASE), first.periods.add('2026-10-02', '2026-10-06')]);
    expect(saved).toBe(true);
    expect(startsIn(await openVault())).toEqual(['2026-10-02']);
  });

  it('is not replaced from a page that was opened before it existed', async () => {
    const early = await openApp();
    muteTabs();
    const later = await createVault();
    await later.periods.add('2026-10-02', '2026-10-06');
    expect(early.store.state.vaultExists).toBe(false);
    await expect(early.vault.create('another synthetic passphrase')).rejects.toThrow(VaultExistsError);
    expect(early.store.state).toMatchObject({ user: null, vaultExists: true });
    expect(startsIn(await openVault())).toEqual(['2026-10-02']);
  });

  it.each([['at once', false], ['with its next change', true]])('is gone in both after one has deleted it (%s)', async (_, asleep) => {
    const first = await createVault();
    await first.periods.add('2026-10-02', '2026-10-06');
    const second = await openVault();
    if (asleep) muteTabs();
    await first.vault.erase();
    if (asleep) await expect(second.periods.add('2026-11-01')).resolves.toBe(false);
    await vi.waitFor(() => expect(second.store.state).toMatchObject({ user: null, periods: [], vaultExists: false }));
    await expect(stored('secrets')).resolves.toEqual([]);
  });

  it('locks where the passphrase no longer fits', async () => {
    const first = await createVault();
    const second = await openVault();
    await first.vault.erase();
    await first.vault.create('another synthetic passphrase');
    await vi.waitFor(() => expect(second.store.state).toMatchObject({ user: null, vaultExists: true }));
  });
});

describe('a vault beside an account', () => {
  async function followInvitation(username: string) {
    history.replaceState(null, '', '/#invite=ABCD2345');
    const lunara = await openApp();
    await lunara.account.signIn(username, PASSWORD);
    return lunara;
  }

  it('stays when somebody signs in and out', async () => {
    await (await createVault()).periods.add('2026-10-02', '2026-10-06');
    const vault = await storedVault();
    const lunara = await followInvitation('alex');
    await lunara.account.signOut();
    expect(lunara.store.state).toMatchObject({ user: null, periods: [], entryProblem: null });
    await expect(storedVault()).resolves.toEqual(vault);
    await lunara.vault.unlock(PASSPHRASE);
    expect(startsIn(lunara)).toEqual(['2026-10-02']);
  });

  it('does not hide the account after a reload', async () => {
    await createVault();
    await followInvitation('sam');
    expect((await openApp()).store.state).toMatchObject({ localMode: false, vaultExists: true, user: { username: 'sam' } });
  });
});

describe('a backup', () => {
  it.each<[string, (lunara: App, id: string) => Promise<unknown>]>([
    ['deleted and brought back', async (lunara, id) => {
      await lunara.periods.remove(id);
      await lunara.store.state.toast?.undo?.();
    }],
    ['moved to another month', async (lunara, id) => {
      await lunara.periods.change(id, { startDate: '2026-09-02', endDate: '2026-09-06' });
      await lunara.periods.add('2026-11-01', '2026-11-05');
    }],
  ])('restores what was there before, also if an entry was %s', async (_, change) => {
    const lunara = await createVault();
    await lunara.periods.add('2026-10-02', '2026-10-06');
    const file = new File([await lunara.vault.exportBackup(PASSPHRASE)], 'synthetic.lunarabackup');
    await change(lunara, lunara.store.state.periods[0]!.id);
    const contents = await lunara.vault.readBackup(file, PASSPHRASE);
    await lunara.vault.save(() => contents);
    expect(lunara.store.state.periods).toMatchObject([{ startDate: '2026-10-02', endDate: '2026-10-06' }]);
  });
});

// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { SharingSettings } from '../types';
import { ALEX, PASSWORD, type FakeServer } from './support/fake-server';
import { freshBrowser, openApp, setOnline, signedIn } from './support/browser';

let server: FakeServer;

beforeEach(async () => {
  server = await freshBrowser();
});

afterEach(() => {
  vi.restoreAllMocks();
  vi.useRealTimers();
});

describe('entries', () => {
  it('made during a synchronization are sent right after it', async () => {
    const lunara = await signedIn();
    const release = server.hold('/api/v1/predictions');
    const running = lunara.data.update();
    await vi.waitFor(() => expect(server.count('GET /api/v1/predictions')).toBe(2));
    await lunara.periods.add('2026-12-01');
    release();
    await running;
    expect(server.periods.get(ALEX.id)).toMatchObject([{ startDate: '2026-12-01' }]);
    expect(lunara.store.state).toMatchObject({ syncing: false, sync: { waiting: 0 } });
  });

  it('can be taken back right after saving and deleting', async () => {
    const lunara = await signedIn();
    await lunara.periods.add('2026-12-01', '2026-12-04');
    await lunara.data.update();
    const [saved] = lunara.store.state.periods;
    await lunara.periods.change(saved!.id, { endDate: '2026-12-05' });
    await lunara.store.state.toast?.undo?.();
    expect(lunara.store.state.periods).toMatchObject([{ endDate: '2026-12-04' }]);

    await lunara.data.update();
    await lunara.periods.remove(saved!.id);
    expect(lunara.store.state.periods).toEqual([]);
    await lunara.store.state.toast?.undo?.();
    expect(lunara.store.state.periods).toMatchObject([{ startDate: '2026-12-01', endDate: '2026-12-04' }]);
  });

  it('refuses an overlap and dates in the future before anything is stored', async () => {
    const lunara = await signedIn();
    await lunara.periods.add('2026-12-01', '2026-12-04');
    expect(lunara.periods.problem({ startDate: '2026-12-03', endDate: null })).toBe('overlap');
    await expect(lunara.periods.add('2026-12-03')).resolves.toBe(false);
    await expect(lunara.periods.add('2999-01-01')).resolves.toBe(false);
    expect(lunara.store.state.periods).toHaveLength(1);
  });

  it('are only imported once every waiting change has been sent', async () => {
    const lunara = await signedIn();
    const file = new File(['startDate,endDate\n2026-09-01,2026-09-05\n'], 'periods.csv');
    setOnline(false);
    await lunara.periods.add('2026-12-01');
    setOnline(true);
    await expect(lunara.periods.previewImport(file)).rejects.toMatchObject({ name: 'UnsyncedChangesError' });
    expect(server.count('POST /api/v1/import')).toBe(0);
  });
});

describe('sharing', () => {
  it('shows what applies on the server if the answer to a change got lost', async () => {
    const lunara = await signedIn();
    await lunara.partner.loadSharing();
    server.loseAnswerOf = '/api/v1/sharing';
    await lunara.partner.changeSharing({ shareNotes: false });
    expect(server.sharing.shareNotes).toBe(false);
    expect(lunara.store.state).toMatchObject({ sharing: { status: 'ready', value: { shareNotes: false } }, toast: null });
  });

  it('claims nothing while nobody knows whether a change has arrived', async () => {
    const lunara = await signedIn();
    await lunara.partner.loadSharing();
    server.outage = 503;
    await lunara.partner.changeSharing({ sharePeriodDates: false });
    expect(lunara.store.state).toMatchObject({ sharing: { status: 'failed', value: null }, toast: { message: 'changeNotSaved' } });
    server.outage = null;
    await lunara.partner.loadSharing();
    expect(lunara.store.state.sharing).toMatchObject({ status: 'ready', value: { sharePeriodDates: true } });
  });

  it('sends one change at a time', async () => {
    const lunara = await signedIn();
    await lunara.partner.loadSharing();
    const release = server.hold('/api/v1/sharing');
    const first = lunara.partner.changeSharing({ sharePeriodDates: false });
    await lunara.partner.changeSharing({ sharePeriodDates: true });
    release();
    await first;
    expect(server.count('PATCH /api/v1/sharing')).toBe(1);
    expect(lunara.store.state.sharing.value?.sharePeriodDates).toBe(false);
  });

  it('of the fertile window ends together with its estimate', async () => {
    const lunara = await signedIn();
    server.profile = { ...server.profile, fertilityPredictionEnabled: true };
    await Promise.all([lunara.partner.loadSharing(), lunara.cycle.load()]);
    await lunara.cycle.save({ fertilityPredictionEnabled: false });
    expect(lunara.store.state.sharing.value).toMatchObject({ shareFertileWindow: false } satisfies Partial<SharingSettings>);
  });
});

describe('the forecast', () => {
  it('does not come back from the cache after it was switched off', async () => {
    server.prediction = { available: true, predictedStartFrom: '2026-12-28', predictedStartTo: '2027-01-01', confidence: 'MEDIUM' };
    const lunara = await signedIn();
    await lunara.cycle.load();
    const answer = server.fetch;
    vi.stubGlobal('fetch', (input: URL, init?: RequestInit) =>
      (input.pathname === '/api/v1/predictions' ? Promise.resolve(new Response('{}', { status: 503 })) : answer(input, init)));
    await lunara.cycle.save({ specialMode: 'PREGNANCY' });
    expect(lunara.store.state.prediction).toMatchObject({ available: false, reason: 'SPECIAL_MODE' });
    server.outage = 'offline';
    vi.stubGlobal('fetch', server.fetch);
    expect((await openApp()).store.state.prediction).toMatchObject({ available: false, reason: 'SPECIAL_MODE' });
  });
});

describe('a new day', () => {
  it('begins within a minute, although the device has slept past midnight', async () => {
    vi.useFakeTimers({ toFake: ['Date', 'setInterval'], now: new Date('2026-12-22T23:50:00') });
    const lunara = await signedIn();
    expect(lunara.store.state.today).toBe('2026-12-22');
    vi.setSystemTime(new Date('2026-12-23T07:00:00'));
    vi.advanceTimersByTime(60_000);
    expect(lunara.store.state.today).toBe('2026-12-23');
  });
});

describe('the language', () => {
  it('chosen here also becomes the language of tips and questions', async () => {
    const lunara = await signedIn();
    await lunara.setLanguage('de');
    expect(server.accounts.get('alex')?.preferredLanguage).toBe('DE');
    expect(document.documentElement.lang).toBe('de');
  });

  it('follows the account as long as nobody chose one here', async () => {
    server.accounts.set('alex', { ...ALEX, preferredLanguage: 'DE' });
    const lunara = await signedIn();
    expect(lunara.store.state.language).toBe('de');
    expect(server.count('PATCH /api/v1/me')).toBe(0);
  });
});

describe('moving between screens', () => {
  it('puts every screen into the browser history without naming it in the address', async () => {
    const lunara = await signedIn();
    const before = history.length;
    lunara.navigation.go('calendar', { date: '2026-11-03' });
    lunara.navigation.go('settings', { section: 'partner' });
    lunara.navigation.go('settings', { section: 'partner' });
    expect(history.length).toBe(before + 2);
    expect(window.location.pathname + window.location.search + window.location.hash).toBe('/');

    window.dispatchEvent(new PopStateEvent('popstate', { state: { lunara: { screen: 'calendar', settingsSection: null } } }));
    expect(lunara.store.state).toMatchObject({ screen: 'calendar', settingsSection: null, calendarMonth: '2026-11' });
    window.dispatchEvent(new PopStateEvent('popstate', { state: { lunara: { screen: 'elsewhere' } } }));
    expect(lunara.store.state.screen).toBe('calendar');
  });

  it('still knows the first screen after returning from the identity provider', async () => {
    history.replaceState(null, '', '/auth/callback?error=access_denied&state=synthetic');
    const lunara = await openApp();
    expect(lunara.store.state.entryProblem).toBe('providerSignInFailed');
    expect(window.location.pathname).toBe('/');
    expect(history.state).toEqual({ lunara: { screen: 'today', settingsSection: null } });
  });

  it('opens a new entry when the app icon asked for it, once somebody is signed in', async () => {
    history.replaceState(null, '', '/?action=period');
    const lunara = await openApp();
    expect(window.location.search).toBe('');
    expect(lunara.store.state.dialog).toBeNull();
    await lunara.account.signIn('alex', PASSWORD);
    await vi.waitFor(() => expect(lunara.store.state.dialog).toMatchObject({ kind: 'period', period: null }));
    lunara.closeDialog();
    lunara.navigation.go('calendar');
    await Promise.resolve();
    expect(lunara.store.state.dialog).toBeNull();
  });
});

describe('questions between both', () => {
  it('disappear when the server no longer knows them', async () => {
    server.checkIns = [{
      id: 'gone', direction: 'RECEIVED', prompt: 'How are you?', response: null, status: 'PENDING',
      createdAt: '2026-12-22T08:00:00.000Z', expiresAt: '2026-12-22T20:00:00.000Z', answeredAt: null,
    }];
    const lunara = await signedIn();
    server.checkIns = [];
    await expect(lunara.companion.answerCheckIn('gone', 'Fine')).resolves.toBe(false);
    expect(lunara.store.state).toMatchObject({ checkIns: [], toast: { message: 'checkInExpired' } });
  });

  it('cannot be asked twice while one is open', async () => {
    const lunara = await signedIn('sam');
    await expect(lunara.companion.askCheckIn('How are you?')).resolves.toBe(true);
    await expect(lunara.companion.askCheckIn('And now?')).resolves.toBe(false);
    expect(lunara.store.state.checkIns).toHaveLength(1);
    expect(lunara.store.state.toast?.message).toBe('checkInNotPossible');
  });
});

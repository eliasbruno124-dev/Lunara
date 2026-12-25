// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { PartnerDashboard, PartnerTip } from '../../types';
import { type FakeServer } from '../support/fake-server';
import { freshBrowser, openApp, setToday, signedIn } from '../support/browser';
import { Screen } from '../support/screen';

const SHARED: PartnerDashboard = {
  sharingPaused: false, checkInsEnabled: true, calendarAccess: { periodDates: true, fertileWindow: true },
  periodDates: [{ startDate: '2026-12-07', endDate: '2026-12-11' }],
  prediction: {
    available: true, confidence: 'MEDIUM', basedOnCycleCount: 3,
    predictedStartFrom: '2027-01-02', predictedStartTo: '2027-01-06', predictedEndFrom: '2027-01-06', predictedEndTo: '2027-01-10',
  },
  phase: 'LUTEAL_ESTIMATE',
  todayLog: { localDate: '2026-12-22', flowLevel: null, painLevel: 0, mood: 'calm', energy: null, sleepQuality: 7, customSymptoms: ['Headache', 'Cramps'], note: null },
};
const TIP: PartnerTip = {
  id: 'tip-1', title: 'Synthetic tip', body: 'Synthetic body.', callToAction: 'Synthetic action.', selectionReason: 'GENERAL',
  source: { title: 'NHS: Period pain', url: 'https://www.nhs.uk/symptoms/period-pain/' },
} as PartnerTip;

let server: FakeServer;
let screen: Screen | null = null;

beforeEach(async () => {
  setToday('2026-12-22');
  server = await freshBrowser();
  server.dashboard = SHARED;
});

afterEach(() => {
  screen?.close();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

async function open() {
  const lunara = await signedIn('sam');
  screen = await new Screen(lunara).open();
  return { lunara, screen };
}

describe('today for the partner', () => {
  it('shows what is shared and nothing about what is not', async () => {
    const { screen } = await open();
    expect(screen.heading).toBe('Cycle day 16');
    expect(screen.text).toContain('Second half of the cycle (estimate)');
    expect(screen.text).toContain('Alex is sharing today Pain 0 out of 10 Mood calm Sleep 7 out of 10 Symptoms Headache, Cramps');
    expect(screen.text).not.toMatch(/Bleeding|Energy|Note/u);
    expect(screen.names('h2')).not.toContain('Fertile window');
  });

  it('does not call yesterday’s entry today’s while there is no connection', async () => {
    const { screen } = await open();
    expect(screen.text).toContain('Alex is sharing today');
    screen.close();
    server.outage = 'offline';
    setToday('2026-12-23');
    const next = await new Screen(await openApp()).open();
    expect(next.heading).toBe('Cycle day 17');
    // Nobody has told the name yet, and "Ask The other person" is no sentence.
    expect(next.names('h2')).toContain('Ask a question');
    expect(next.text).not.toMatch(/Alex is sharing|Second half of the cycle|calm/u);
    expect(next.text).toContain("Estimate"); // The dated prediction is not yesterday's phase.
    next.close();
  });

  it('claims nothing as long as there is no answer', async () => {
    const { lunara, screen } = await open();
    lunara.store.update({ dashboard: null, periods: [], prediction: null });
    await screen.settled();
    expect(screen.heading).toBe('Today');
    expect(screen.text).toContain('Loading…');
    lunara.store.update({ serverReachable: false });
    await screen.settled();
    expect(screen.text).toContain('The data has not been loaded yet.');
  });

  it('is empty while sharing is paused, whatever the answer still contains', async () => {
    server.dashboard = { ...SHARED, sharingPaused: true, phase: null, todayLog: null };
    const { screen } = await open();
    expect(screen.heading).toBe('Sharing is paused');
    expect(screen.text).toContain('Alex is not sharing anything right now.');
    expect(screen.text).not.toMatch(/January|December \d|Cycle day/u);
  });

  it('does not guess why there is no estimate', async () => {
    server.dashboard = { ...SHARED, prediction: { available: false, confidence: 'NONE', reason: 'UNAVAILABLE' } };
    const { screen } = await open();
    expect(screen.heading).toBe('Cycle day 16');
    expect(screen.names('h2')).not.toContain('Start of the next period');
  });

  it('offers no entry that only the tracking person can make', async () => {
    const { lunara, screen } = await open();
    expect(screen.names('button').filter((name) => /period|entry/iu.test(name))).toEqual([]);
    expect(screen.all('.month-days, .cycle-date-grid, .bar-row')).toEqual([]);
    await screen.press('Open calendar');
    expect(screen.heading).toContain('December');
    expect(screen.names('main button').filter((name) => /starts|ends today|edit entry/iu.test(name))).toEqual([]);
    lunara.navigation.go('history');
    await screen.settled();
    expect(screen.heading).toBe('History');
    expect(screen.names('main button')).toEqual([]);
  });
});

describe('the tip of the day', () => {
  it('links to its source and can be rated once', async () => {
    server.tips = [TIP];
    const { screen } = await open();
    const link = screen.find<HTMLAnchorElement>('a', 'NHS: Period pain (opens a new tab)');
    expect([link.href, link.target, link.rel]).toEqual([TIP.source!.url, '_blank', 'noopener noreferrer']);
    await screen.press('Helpful');
    expect(screen.text).toContain('Noted, thanks');
    expect(screen.names('button')).not.toContain('Helpful');
    expect(server.count('POST /api/v1/tips/tip-1/feedback')).toBe(1);
  });

  it('never links to an address nobody has checked', async () => {
    server.tips = [{ ...TIP, source: { title: 'Elsewhere', url: 'https://example.com/tip' } } as PartnerTip];
    const { screen } = await open();
    expect(screen.text).toContain('Elsewhere');
    expect(screen.all('main a')).toEqual([]);
  });

  it('claims no source where there is none', async () => {
    server.tips = [{ ...TIP, source: null }];
    const { screen } = await open();
    expect(screen.text).toContain('Synthetic tip');
    expect(screen.text).not.toContain('Source:');
  });

  it('is replaced when somebody does not want to see it again', async () => {
    server.tips = [TIP];
    const { screen } = await open();
    server.tips = [{ ...TIP, id: 'tip-2', title: 'Another synthetic tip' }];
    await screen.press('Don’t show again');
    expect(screen.text).toContain('Another synthetic tip');
  });
});

describe('a question', () => {
  it('waits for its answer before the next one can be asked', async () => {
    const { screen } = await open();
    const field = screen.all<HTMLInputElement>('input')[0]!;
    expect(field.placeholder).toBe('How can I support you right now?');
    await screen.press('Send question');
    expect(screen.text).toContain('“How can I support you right now?” is still open. You can ask again from');
    expect(screen.names('button')).not.toContain('Send question');
  });

  it('is not offered while questions are switched off', async () => {
    server.dashboard = { ...SHARED, checkInsEnabled: false };
    const { screen } = await open();
    expect(screen.names('h2')).not.toContain('Ask Alex');
  });
});

describe('the sharing settings of the partner', () => {
  async function openSettings() {
    const { lunara, screen } = await open();
    lunara.navigation.go('settings', { section: 'partner' });
    await screen.settled();
    return screen;
  }

  it('list the current permissions without a way to change them', async () => {
    server.dashboard = { ...SHARED, calendarAccess: { periodDates: true, fertileWindow: false } };
    const screen = await openSettings();
    expect(screen.names('.settings-section dt')).toEqual(['Period days', 'Fertile window', 'Asking questions']);
    expect(screen.names('.settings-section dd')).toEqual(['shared', 'not shared', 'possible']);
    expect(screen.all('.settings-section input')).toEqual([]);
  });

  it('do not claim anything an older server does not report', async () => {
    const { calendarAccess: _access, checkInsEnabled: _questions, ...older } = SHARED;
    server.dashboard = older;
    const screen = await openSettings();
    expect(screen.names('.settings-section dt')).toEqual([]);
  });

  it('follow a permission that was taken back', async () => {
    const screen = await openSettings();
    server.dashboard = { ...SHARED, calendarAccess: { periodDates: false, fertileWindow: false } };
    document.dispatchEvent(new Event('visibilitychange'));
    await screen.settled();
    expect(screen.names('.settings-section dd')).toEqual(['not shared', 'not shared', 'possible']);
  });
});

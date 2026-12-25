// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { addDays } from '../../date';
import { translate } from '../../i18n';
import type { PeriodEvent, Prediction } from '../../types';
import { ALEX, type FakeServer } from '../support/fake-server';
import { freshBrowser, setOnline, setToday, signedIn } from '../support/browser';
import { Screen } from '../support/screen';

const TODAY = '2026-12-22';
const RANGE: Prediction = {
  available: true, confidence: 'MEDIUM', basedOnCycleCount: 3,
  predictedStartFrom: '2027-01-02', predictedStartTo: '2027-01-06', predictedEndFrom: '2027-01-06', predictedEndTo: '2027-01-10',
};

let server: FakeServer;
let screen: Screen | null = null;

beforeEach(async () => {
  setToday(TODAY);
  server = await freshBrowser();
});

afterEach(() => {
  screen?.close();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

function period(startDate: string, endDate: string | null): PeriodEvent {
  return { id: `period-${startDate}`, startDate, endDate, version: 1 };
}

async function open(periods: PeriodEvent[], prediction: Partial<Prediction> = {}) {
  server.periods.set(ALEX.id, periods);
  server.prediction = { ...server.prediction, ...prediction };
  const lunara = await signedIn();
  screen = await new Screen(lunara).open();
  return { lunara, screen };
}

describe('the first entry', () => {
  it('is all an empty account offers', async () => {
    const { screen } = await open([]);
    expect(screen.heading).toBe('No period recorded yet');
    expect(screen.names('h2')).toEqual([]);
    expect(screen.names('main button')).toEqual(['Period starts today', 'Another day', 'Import a file']);
    await screen.press('Period starts today');
    expect(server.periods.get(ALEX.id)).toMatchObject([{ startDate: TODAY, endDate: null }]);
    expect(screen.heading).toBe('Cycle day 1');
    expect(screen.text).toContain('The period started today');
  });
});

describe('the main action', () => {
  it('ends the period that is still running', async () => {
    const { screen } = await open([period('2026-12-20', null)]);
    expect(screen.names('button')).not.toContain('Period starts today');
    await screen.press('Period ends today');
    expect(server.periods.get(ALEX.id)).toMatchObject([{ startDate: '2026-12-20', endDate: TODAY }]);
    expect(screen.text).toContain('Last period 20 to 22 December');
  });

  it('starts a new one and can be taken back', async () => {
    const { screen } = await open([period('2026-11-24', '2026-11-28')]);
    await screen.press('Period starts today');
    expect(screen.heading).toBe('Cycle day 1');
    await screen.press('Undo');
    expect(screen.heading).toBe('Cycle day 29');
    expect(server.periods.get(ALEX.id)).toHaveLength(1);
  });
});

describe('a period without a recorded end', () => {
  it('asks once whether the assumed end is right', async () => {
    const { screen } = await open([period('2026-12-10', null)]);
    expect(screen.text).toContain('Did your period end on 14 December?');
    await screen.press('Yes');
    expect(server.periods.get(ALEX.id)).toMatchObject([{ endDate: '2026-12-14' }]);
    expect(screen.text).not.toContain('Did your period end');
  });

  it('stays open if somebody wants it that way', async () => {
    const { lunara, screen: first } = await open([period('2026-12-10', null)]);
    await first.press('Leave open');
    expect(first.text).not.toContain('Did your period end');
    expect(server.periods.get(ALEX.id)).toMatchObject([{ endDate: null }]);
    first.close();
    screen = await new Screen(lunara).open();
    expect(screen.text).not.toContain('Did your period end');
  });
});

describe('the estimate', () => {
  const cycles = [period('2026-12-07', '2026-12-11'), period('2026-11-09', '2026-11-13'), period('2026-10-12', '2026-10-16'), period('2026-09-13', '2026-09-17')];

  it('names the range, the distance and what it is based on', async () => {
    const { screen } = await open(cycles, RANGE);
    expect(screen.text).toContain('2 to 6 January In 11 to 15 days. Based on 3 cycles of 28 to 29 days.');
  });

  it.each([
    ['INSUFFICIENT_DATA', 'This needs two entries, or your usual cycle length.'],
    ['UNRELIABLE_RANGE', 'Your recent cycles lasted 28 to 29 days.'],
    ['PREDICTION_PAUSED', 'Switched off.'],
  ] as const)('says why it is missing: %s', async (reason, text) => {
    const { screen } = await open(cycles, { ...RANGE, available: false, confidence: 'NONE', reason, fertilityEstimate: true });
    expect(screen.names('h2')).toContain('Start of the next period');
    expect(screen.text).toContain(text);
    expect(screen.names('h2')).not.toContain('Fertile window');
    expect(screen.text).not.toContain('January');
  });

  it('names the setting that switched it off', async () => {
    server.profile = { ...server.profile, specialMode: 'POSTPARTUM' };
    const { lunara, screen } = await open(cycles, { available: false, reason: 'SPECIAL_MODE' });
    expect(screen.text).toContain('Switched off because “After birth, breastfeeding” is selected.');
    await screen.press('Change');
    expect(lunara.store.state).toMatchObject({ screen: 'settings', settingsSection: 'cycle' });
  });

  it('steps back while the server does not know the latest entry', async () => {
    const { screen } = await open(cycles, RANGE);
    setOnline(false);
    await screen.press('Period starts today');
    expect(screen.text).toContain('Your latest changes have not reached the server yet.');
    expect(screen.text).not.toContain('6 January');
  });

  it('admits that it was wrong once the range has passed', async () => {
    const { screen } = await open(cycles, { ...RANGE, predictedStartFrom: '2026-12-10', predictedStartTo: '2026-12-14', predictedEndFrom: '2026-12-14', predictedEndTo: '2026-12-18' });
    expect(screen.text).toContain('The estimated dates have passed.');
  });
});

describe('Today is a briefing, not a second calendar or history', () => {
  it('keeps Today fixed and delegates date selection and editing to Calendar', async () => {
    const { screen } = await open([period('2026-12-10', '2026-12-14')], RANGE);
    expect(screen.heading).toBe('Cycle day 13');
    expect(screen.all('.month-days, .cycle-date-grid, .bar-row')).toEqual([]);
    expect(screen.text).toContain('Estimate');
    await screen.press('Open calendar');
    expect(screen.heading).toBe('December 2026');
    const selection = () => screen.all<HTMLButtonElement>('.day[aria-pressed="true"]')[0]!;
    expect(selection().dataset.date).toBe(TODAY);
    await screen.key(selection(), 'ArrowLeft');
    expect(selection().dataset.date).toBe('2026-12-21');
    expect(server.periods.get(ALEX.id)).toMatchObject([{ startDate: '2026-12-10', endDate: '2026-12-14' }]);
    await screen.press('Today');
    expect(screen.heading).toBe('Cycle day 13');
    expect(screen.names('main button')).toContain('Period starts today');
    await screen.press('Period starts today');
    expect(server.periods.get(ALEX.id)).toEqual(expect.arrayContaining([expect.objectContaining({ startDate: TODAY, endDate: null })]));
    expect(server.periods.get(ALEX.id)?.some((entry) => entry.startDate === '2026-12-21')).toBe(false);
    await screen.press('Open history');
    expect(screen.heading).toBe('History');
    expect(screen.all('.bar-row')).toHaveLength(2);
    expect(screen.text).toContain('Select a row to edit its entry.');
  });
});

describe('midnight', () => {
  it('moves the cycle day on without touching the entry', async () => {
    const entry = Object.freeze(period('2026-12-20', null));
    const { lunara, screen } = await open([entry]);
    for (const [date, heading] of [[addDays(TODAY, 1), 'Cycle day 4'], [addDays(TODAY, 3), 'Cycle day 6']] as const) {
      setToday(date);
      document.dispatchEvent(new Event('visibilitychange'));
      await screen.settled();
      expect(screen.heading).toBe(heading);
    }
    expect(screen.text).toContain('Did your period end on 24 December?');
    expect(lunara.store.state.periods).toMatchObject([{ startDate: '2026-12-20', endDate: null }]);
  });
});

describe('a question from the partner', () => {
  const question = {
    id: 'question-1', direction: 'RECEIVED', prompt: 'How can I support you right now?', response: null, status: 'PENDING',
    createdAt: '2026-12-22T08:00:00.000Z', expiresAt: '2026-12-22T20:00:00.000Z', answeredAt: null,
  } as const;

  it('comes with short answers that can still be changed before sending', async () => {
    server.checkIns = [question];
    const { screen } = await open([period('2026-12-20', null)]);
    expect(screen.text).toContain('Sam asks How can I support you right now?');
    expect(screen.button('Send answer').disabled).toBe(true);
    await screen.press('A hug would be nice.');
    expect(server.count('POST /api/v1/check-ins/question-1/respond')).toBe(0);
    expect(screen.field('Your answer').value).toBe('A hug would be nice.');
    await screen.press('Send answer');
    expect(screen.text).toContain('Your answer to Sam A hug would be nice.');
  });

  it('can be closed without an answer', async () => {
    server.checkIns = [question];
    const { screen } = await open([period('2026-12-20', null)]);
    await screen.press('Close question');
    expect(screen.text).not.toContain('Sam asks');
    expect(server.checkIns).toEqual([]);
  });
});

describe('in German', () => {
  it('uses the same words as the catalog and German dates', async () => {
    const { lunara, screen } = await open([period('2026-12-20', null)], RANGE);
    await lunara.setLanguage('de');
    await screen.settled();
    expect(screen.heading).toBe(translate('de', 'cycleDay', { day: 3 }));
    expect(screen.text).toContain('Dienstag, 22. Dezember');
    expect(screen.names('button')).toContain(translate('de', 'periodEndsToday'));
  });
});

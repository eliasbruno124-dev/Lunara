// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { addMonths } from '../../date';
import type { PartnerDashboard, PeriodEvent, Prediction } from '../../types';
import { ALEX, type FakeServer } from '../support/fake-server';
import { freshBrowser, setOnline, setToday, signedIn } from '../support/browser';
import { nameOf, Screen } from '../support/screen';

const TODAY = '2026-09-14';
const ESTIMATE: Prediction = {
  available: true, confidence: 'MEDIUM', basedOnCycleCount: 3,
  predictedStartFrom: '2026-09-28', predictedStartTo: '2026-10-02', predictedEndFrom: '2026-10-02', predictedEndTo: '2026-10-06',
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

async function open({ periods = [], prediction = {}, username = 'alex' }: {
  periods?: PeriodEvent[]; prediction?: Partial<Prediction>; username?: string;
} = {}) {
  server.periods.set(ALEX.id, periods);
  server.prediction = { ...server.prediction, ...prediction };
  const lunara = await signedIn(username);
  lunara.navigation.go('calendar');
  screen = await new Screen(lunara).open();
  return { lunara, screen };
}

const day = (screen: Screen, date: string) => screen.all(`[data-date="${date}"]`)[0]!;
const describeDay = (screen: Screen, date: string) => nameOf(day(screen, date));
/** The drawn mark. Styles only know these four classes. */
const markOf = (screen: Screen, date: string) =>
  [...day(screen, date).classList].filter((name) => ['recorded', 'assumed', 'expected', 'fertile'].includes(name));

describe('a day in the calendar', () => {
  it('says in words what its colour and pattern show', async () => {
    const { screen } = await open({
      periods: [period('2026-09-01', '2026-09-04')],
      prediction: { ...ESTIMATE, fertilityEstimate: true, fertileWindowFrom: '2026-09-10', fertileWindowTo: '2026-09-18' },
    });
    expect(describeDay(screen, '2026-09-04')).toBe('Friday, 4 September 2026, Cycle day 4, Period recorded');
    expect(describeDay(screen, '2026-09-05')).toBe('Saturday, 5 September 2026, Cycle day 5, No period recorded on this day');
    expect(describeDay(screen, TODAY)).toBe('Monday, 14 September 2026, Cycle day 14, Fertile window (rough estimate), Today');
    expect(describeDay(screen, '2026-09-28')).toBe('Monday, 28 September 2026, Expected period (estimate)');
  });

  it('draws one mark and still mentions everything that overlaps', async () => {
    const { screen } = await open({
      periods: [period('2026-09-10', '2026-09-12')],
      prediction: {
        ...ESTIMATE, predictedStartFrom: '2026-09-11', predictedStartTo: '2026-09-14', predictedEndFrom: '2026-09-14', predictedEndTo: '2026-09-15',
        fertilityEstimate: true, fertileWindowFrom: '2026-09-12', fertileWindowTo: '2026-09-16',
      },
    });
    expect(['12', '13', '15', '16'].map((date) => markOf(screen, `2026-09-${date}`)))
      .toEqual([['recorded'], ['expected'], ['expected'], ['fertile']]);
    expect(describeDay(screen, '2026-09-12'))
      .toContain('Period recorded, Expected period (estimate), Fertile window (rough estimate)');
  });

  it('continues an estimate across the turn of the year', async () => {
    setToday('2026-12-20');
    const { screen } = await open({
      periods: [period('2026-12-01', '2026-12-05')],
      prediction: { ...ESTIMATE, predictedStartFrom: '2026-12-29', predictedStartTo: '2027-01-02', predictedEndFrom: '2027-01-01', predictedEndTo: '2027-01-06' },
    });
    expect(screen.all('.day.expected').map(({ dataset }) => dataset.date)).toEqual(['2026-12-29', '2026-12-30', '2026-12-31']);
    await screen.press('Next month');
    expect(screen.all('.day.expected').map(({ dataset }) => dataset.date?.slice(8))).toEqual(['01', '02', '03', '04', '05', '06']);
  });

  it('has no estimate while the server does not know the latest entry', async () => {
    const { screen } = await open({ periods: [period('2026-08-17', '2026-08-21')], prediction: ESTIMATE });
    expect(markOf(screen, '2026-09-28')).toEqual(['expected']);
    setOnline(false);
    await screen.press('Period starts today');
    expect(markOf(screen, TODAY)).toEqual(['recorded']);
    expect(markOf(screen, '2026-09-28')).toEqual([]);
    expect(screen.names('.legend li')).toEqual(['Recorded period']);
  });

  it('counts an open period up to today and never further than five days', async () => {
    const entry = Object.freeze(period('2026-09-12', null));
    const { lunara, screen } = await open({ periods: [entry] });
    const bleeding = () => screen.all('.day.recorded, .day.assumed').map(({ dataset }) => dataset.date?.slice(8));
    expect(bleeding()).toEqual(['12', '13', '14']);
    setToday('2026-09-20');
    document.dispatchEvent(new Event('visibilitychange'));
    await screen.settled();
    expect(bleeding()).toEqual(['12', '13', '14', '15', '16']);
    expect(markOf(screen, '2026-09-16')).toEqual(['assumed']);
    expect(lunara.store.state.periods).toMatchObject([{ endDate: null }]);
  });

  it('keeps its mark while it is chosen and is also today', async () => {
    const { screen } = await open({ periods: [period('2026-09-12', '2026-09-14')] });
    await screen.click(day(screen, TODAY));
    expect(markOf(screen, TODAY)).toEqual(['recorded']);
    expect(day(screen, TODAY).getAttribute('aria-pressed')).toBe('true');
    expect(day(screen, TODAY).getAttribute('aria-current')).toBe('date');
  });
});

describe('the legend', () => {
  it('only names what can appear', async () => {
    const { lunara, screen } = await open({ periods: [period('2026-09-01', '2026-09-04')], prediction: ESTIMATE });
    const legend = () => screen.names('.legend li');
    expect(legend()).toEqual(['Recorded period', 'Expected period (estimate)']);
    lunara.store.update({
      periods: [period('2026-09-01', null)],
      prediction: { ...ESTIMATE, fertilityEstimate: true, fertileWindowFrom: '2026-09-10', fertileWindowTo: '2026-09-18' },
    });
    await screen.settled();
    expect(legend()).toEqual(['Recorded period', 'Period, end assumed', 'Expected period (estimate)', 'Fertile window (estimate)']);
  });
});

describe('turning the pages', () => {
  it('works with buttons and leads back to today', async () => {
    const { screen } = await open();
    await screen.press('Next month');
    expect(screen.heading).toBe('October 2026');
    expect(screen.text).toContain('Choose a day for details.');
    await screen.press('Show today');
    expect(screen.heading).toBe('September 2026');
    expect(document.activeElement).toBe(day(screen, TODAY));
  });

  it('works with a horizontal swipe of a finger, not of a mouse', async () => {
    const { screen } = await open();
    const swipe = async (from: number, to: number, pointerType = 'touch') => {
      const table = screen.all('.month-days')[0]!;
      table.dispatchEvent(new PointerEvent('pointerdown', { clientX: from, pointerType, bubbles: true }));
      table.dispatchEvent(new PointerEvent('pointerup', { clientX: to, pointerType, bubbles: true }));
      await screen.settled();
      return screen.heading;
    };
    expect(await swipe(260, 110)).toBe('October 2026');
    expect(await swipe(80, 220)).toBe('September 2026');
    expect(await swipe(200, 170)).toBe('September 2026');
    expect(await swipe(260, 110, 'mouse')).toBe('September 2026');
  });

  it('ends ten years back and five years ahead', async () => {
    const { lunara, screen } = await open();
    lunara.store.update({ calendarMonth: addMonths('2026-09', -120) });
    await screen.settled();
    expect(screen.button('Previous month').disabled).toBe(true);
    lunara.store.update({ calendarMonth: addMonths('2026-09', 60) });
    await screen.settled();
    expect(screen.button('Next month').disabled).toBe(true);
    await screen.key(day(screen, '2031-09-30'), 'ArrowRight');
    expect(screen.heading).toBe('September 2031');
  });

  it('works with the keys of a date grid', async () => {
    const { lunara, screen } = await open();
    const press = async (key: string) => {
      await screen.key(document.activeElement!, key);
      expect(document.activeElement).toBe(day(screen, lunara.store.state.selectedDate!));
      return lunara.store.state.selectedDate;
    };
    day(screen, TODAY).focus();
    expect(await press('ArrowRight')).toBe('2026-09-15');
    expect(await press('ArrowUp')).toBe('2026-09-08');
    expect(await press('End')).toBe('2026-09-13');
    expect(await press('Home')).toBe('2026-09-07');
    lunara.store.update({ calendarMonth: '2026-10', selectedDate: '2026-10-31' });
    await screen.settled();
    day(screen, '2026-10-31').focus();
    expect(await press('PageDown')).toBe('2026-11-30');
    expect(await press('ArrowRight')).toBe('2026-12-01');
    // One tab stop for the whole grid.
    expect(screen.all('.day[tabindex="0"]')).toHaveLength(1);
  });
});

describe('entries from the calendar', () => {
  it('start and end on the chosen day', async () => {
    const { screen } = await open();
    await screen.click(day(screen, '2026-09-11'));
    await screen.press('Record start');
    await screen.click(day(screen, '2026-09-13'));
    await screen.press('Edit entry');
    expect(screen.names('dialog h2')).toEqual(['Edit entry']);
    await screen.type('Last day', '2026-09-13');
    await screen.press('Save');
    expect(server.periods.get(ALEX.id)).toMatchObject([{ startDate: '2026-09-11', endDate: '2026-09-13' }]);
    await screen.click(day(screen, '2026-09-20'));
    expect(screen.names('.day-panel button')).toEqual([]);
  });

  it('are refused in the form before anything is sent', async () => {
    const { screen } = await open({ periods: [period('2026-09-01', '2026-09-04')] });
    await screen.click(day(screen, '2026-09-08'));
    await screen.press('Record start');
    await screen.press('Edit entry');
    await screen.type('First day', '2026-09-03');
    expect(screen.text).toContain('These dates overlap with another entry.');
    expect(screen.button('Save').disabled).toBe(true);
    await screen.type('First day', '2026-09-08');
    await screen.type('Last day', '2026-09-07');
    expect(screen.text).toContain('The last day is before the first.');
    expect(screen.field('Last day').getAttribute('aria-invalid')).toBe('true');
  });
});

describe('the calendar of the partner', () => {
  const fertility = { enabled: true, available: true, estimated: true, notContraception: true, doesNotConfirmOvulation: true, reason: 'AVAILABLE' } as const;
  const dashboard: PartnerDashboard = {
    sharingPaused: false, calendarAccess: { periodDates: true, fertileWindow: true }, periodDates: [{ startDate: '2026-09-01', endDate: '2026-09-04' }],
    prediction: { available: false, confidence: 'NONE', fertilityEstimate: fertility, fertileWindowFrom: '2026-09-12', fertileWindowTo: '2026-09-16' },
    phase: null, todayLog: null,
  };

  it('is for reading only', async () => {
    server.dashboard = dashboard;
    const { screen } = await open({ username: 'sam' });
    expect(screen.all('.day.fertile')).toHaveLength(5);
    await screen.click(day(screen, '2026-09-02'));
    expect(screen.names('.day-panel button')).toEqual([]);
    expect(screen.text).toContain('Period 1 to 4 September');
  });

  it('shows no fertile days unless the estimate is switched on', async () => {
    server.dashboard = { ...dashboard, prediction: { ...dashboard.prediction, fertilityEstimate: { ...fertility, enabled: false } } as Prediction };
    const { screen } = await open({ username: 'sam' });
    expect(screen.all('.day.fertile')).toEqual([]);
    expect(screen.names('.legend li')).toEqual(['Recorded period']);
  });

  it('says what is not shared', async () => {
    server.dashboard = { ...dashboard, calendarAccess: { periodDates: false, fertileWindow: false } };
    const { screen } = await open({ username: 'sam' });
    expect(screen.all('.day.recorded, .day.fertile')).toEqual([]);
    expect(screen.text).toContain('Period days are not shared. The fertile window is not shared.');
    expect(screen.names('.legend li')).toEqual([]);
  });

  it('does not say that nothing was recorded when it is not shared', async () => {
    server.dashboard = { ...dashboard, calendarAccess: { periodDates: false, fertileWindow: true } };
    const { screen } = await open({ username: 'sam' });
    expect(describeDay(screen, '2026-09-02')).toBe('Wednesday, 2 September 2026');
    expect(describeDay(screen, TODAY)).toBe('Monday, 14 September 2026, Fertile window (rough estimate), Today');
    await screen.click(day(screen, '2026-09-02'));
    expect(screen.text).not.toContain('No period recorded');
    expect(screen.names('.legend li')).toEqual(['Fertile window (estimate)']);
  });
});

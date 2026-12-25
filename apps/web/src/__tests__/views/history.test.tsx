// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { PeriodEvent } from '../../types';
import { ALEX, type FakeServer } from '../support/fake-server';
import { freshBrowser, setToday, signedIn } from '../support/browser';
import { Screen } from '../support/screen';

let server: FakeServer;
let screen: Screen | null = null;

beforeEach(async () => {
  setToday('2026-09-14');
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

async function open(periods: PeriodEvent[]): Promise<Screen> {
  server.periods.set(ALEX.id, periods);
  const lunara = await signedIn('alex');
  lunara.navigation.go('history');
  screen = await new Screen(lunara).open();
  return screen;
}

describe('past cycles', () => {
  it('describes every bar in words', async () => {
    const history = await open([period('2026-09-01', '2026-09-04'), period('2026-08-03', null)]);
    expect(history.text).toContain('The bar length shows the length of each cycle.');
    expect(history.text).toContain('Select a row to edit its entry.');
    expect(history.text).toContain('Period, end assumed');
    expect(history.names('.bar-row')).toEqual([
      'Started on 1 September, 4 days of bleeding. Still running, today is day 14. Edit',
      'Started on 3 August, end not recorded, 5 days assumed. The cycle took 29 days. Edit',
    ]);
  });

  it('does not press real cycles together because entries are missing', async () => {
    const history = await open([
      period('2026-09-01', '2026-09-04'), period('2026-08-03', '2026-08-07'), period('2026-01-05', '2026-01-09'),
    ]);
    const [, cycle, gap] = history.all('.bar-cycle');
    expect(cycle!.style.width).toBe('100%');
    expect(gap!.style.width).toBe('100%');
    expect(gap!.classList.contains('cut')).toBe(true);
    expect(cycle!.classList.contains('cut')).toBe(false);
    expect(history.names('.bar-row')[2]).toContain('The next entry follows 210 days later, which does not count as a cycle.');
  });
});

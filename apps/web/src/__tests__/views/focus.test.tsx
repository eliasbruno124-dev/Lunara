// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { PeriodEvent } from '../../types';
import { ALEX, type FakeServer } from '../support/fake-server';
import { freshBrowser, setToday, setWidth, signedIn } from '../support/browser';
import { nameOf, Screen } from '../support/screen';

let server: FakeServer;
let screen: Screen | null = null;

beforeEach(async () => {
  setToday('2026-12-22');
  server = await freshBrowser();
  server.periods.set(ALEX.id, ENTRIES);
});

afterEach(() => {
  screen?.close();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

const ENTRIES: PeriodEvent[] = [
  { id: 'period-2', startDate: '2026-12-07', endDate: '2026-12-11', version: 1 },
  { id: 'period-1', startDate: '2026-11-09', endDate: '2026-11-13', version: 1 },
];

async function open() {
  const lunara = await signedIn();
  screen = await new Screen(lunara).open();
  return { lunara, screen };
}

/** Where a screen reader goes on from: "h1 History". */
function focused(): string {
  const element = document.activeElement!;
  return element.className === 'dialog-content' ? 'the dialog' : `${element.tagName.toLowerCase()} ${nameOf(element)}`.trim();
}

describe('the keyboard focus', () => {
  it('goes to the headline of every new place', async () => {
    const { screen } = await open();
    expect(document.activeElement).toBe(document.body);
    await screen.press('History');
    expect(focused()).toBe('h1 History');
    await screen.press('Settings');
    expect(focused()).toBe('h1 Settings');
    await screen.click(screen.all('.settings-item')[2]!);
    expect(focused()).toBe('h2 Data');
  });

  it('goes back to the list of settings on a phone', async () => {
    setWidth(390);
    const { screen } = await open();
    await screen.press('Settings');
    await screen.click(screen.all('.settings-item')[2]!);
    await screen.click(screen.all('.settings-back')[0]!);
    expect(focused()).toBe('h1 Settings');
  });

  it('goes to the headline when the entry it came from is gone', async () => {
    const { screen } = await open();
    await screen.press('History');
    await screen.click(screen.all('.bar-row')[0]!);
    await screen.press('Delete entry');
    await screen.press('Delete');
    expect(screen.all('.bar-row')).toHaveLength(1);
    expect(focused()).toBe('h1 History');
  });

  it('stays in the dialog when only a part of it is gone', async () => {
    const { lunara, screen } = await open();
    server.periods.set(ALEX.id, ENTRIES.map((entry) => ({ ...entry, version: 7 })));
    await lunara.periods.change('period-2', { endDate: '2026-12-10' });
    await lunara.periods.change('period-1', { endDate: '2026-11-12' });
    await vi.waitFor(() => expect(lunara.store.state.sync.refused).toHaveLength(2));
    await screen.settled();
    await screen.press('Change refused');
    await screen.click(screen.all('dialog button').find((button) => nameOf(button) === 'Send anyway')!);
    expect(lunara.store.state.sync.refused).toHaveLength(1);
    expect(focused()).toBe('the dialog');
  });
});

// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { PeriodEvent } from '../../types';
import { ALEX, type FakeServer } from '../support/fake-server';
import { freshBrowser, setToday, signedIn } from '../support/browser';
import { Screen } from '../support/screen';

let server: FakeServer;
let screen: Screen;

beforeEach(async () => {
  setToday('2026-12-22');
  server = await freshBrowser();
  server.periods.set(ALEX.id, [ENTRY]);
  const lunara = await signedIn();
  lunara.navigation.go('history');
  screen = await new Screen(lunara).open();
});

afterEach(() => {
  screen.close();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

const ENTRY: PeriodEvent = { id: 'period-1', startDate: '2026-12-07', endDate: '2026-12-11', version: 1 };

const dialog = () => screen.all('dialog')[0]!;
const beside = () => screen.drag(dialog(), dialog());
const titles = () => screen.names('dialog');

describe('a form', () => {
  it('is not lost by a click beside it', async () => {
    await screen.press('Record a period');
    await screen.type('First day', '2026-12-20');
    await beside();
    expect(screen.field('First day').value).toBe('2026-12-20');
    await screen.press('Close');
    expect(titles()).toEqual([]);
  });

  it('stays open with everything in it when saving fails', async () => {
    await screen.press('Record a period');
    await screen.type('First day', '2026-12-20');
    const full = vi.spyOn(IDBObjectStore.prototype, 'put').mockImplementation(() => {
      throw new DOMException('Synthetic full disk', 'QuotaExceededError');
    });
    await screen.press('Save');
    expect(titles()).toEqual(['Record a period']);
    expect(screen.text).toContain('The entry could not be saved.');
    expect(screen.field('First day').value).toBe('2026-12-20');
    full.mockRestore();
    await screen.press('Save');
    expect(titles()).toEqual([]);
    expect(screen.names('.bar-row')[0]).toContain('Started on 20 December');
  });
});

describe('a question', () => {
  beforeEach(async () => {
    await screen.click(screen.all('.bar-row')[0]!);
    await screen.press('Delete entry');
    expect(titles()).toEqual(['Delete this entry?']);
  });

  it('is put aside by a click beside it, but not by selecting its text', async () => {
    await screen.drag(dialog().querySelector('p')!, dialog());
    expect(titles()).toEqual(['Delete this entry?']);
    await beside();
    expect(titles()).toEqual(['Edit entry']);
  });

  it('says so when it could not be done', async () => {
    vi.spyOn(IDBObjectStore.prototype, 'put').mockImplementation(() => {
      throw new DOMException('Synthetic full disk', 'QuotaExceededError');
    });
    await screen.press('Delete');
    expect(titles()).toEqual(['Delete this entry?']);
    expect(screen.text).toContain('The entry could not be saved.');
  });

  it('is only answered once by a double click', async () => {
    const release = server.hold('/api/v1/sync');
    const button = screen.button('Delete');
    button.click();
    button.click();
    await screen.settled();
    release();
    await screen.settled();
    expect(server.periods.get(ALEX.id)).toEqual([]);
    expect(server.count('POST /api/v1/sync')).toBe(1);
  });
});

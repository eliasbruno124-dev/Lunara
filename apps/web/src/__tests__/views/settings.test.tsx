// @vitest-environment happy-dom
import { readFileSync } from 'node:fs';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { SettingsSection } from '../../app/state';
import { DONATION_URL } from '../../donation';
import type { PeriodEvent } from '../../types';
import { ALEX, type FakeServer } from '../support/fake-server';
import { freshBrowser, openApp, setOnline, setToday, setWidth, signedIn } from '../support/browser';
import { stored } from '../support/database';
import { Screen } from '../support/screen';

let server: FakeServer;
let screen: Screen | null = null;

beforeEach(async () => {
  setToday('2026-12-22');
  server = await freshBrowser();
});

afterEach(() => {
  screen?.close();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

async function open(section: SettingsSection | null, periods: PeriodEvent[] = []) {
  server.periods.set(ALEX.id, periods);
  const lunara = await signedIn();
  lunara.navigation.go('settings', { section });
  screen = await new Screen(lunara).open();
  return { lunara, screen };
}

const ENTRY: PeriodEvent = { id: 'period-1', startDate: '2026-12-07', endDate: '2026-12-11', version: 1 };

describe('the list of settings', () => {
  it('depends on what the account can do', async () => {
    const { screen } = await open(null);
    const titles = () => screen.all('.settings-item-title').map((item) => item.textContent);
    expect(titles()).toEqual(['Cycle and estimate', 'Partner', 'Data', 'Appearance', 'Account', 'About Lunara']);
    screen.close();
    const lunara = await signedIn('sam');
    lunara.navigation.go('settings');
    await screen.settled();
    await new Screen(lunara).open();
    expect([...document.querySelectorAll('.settings-item-title')].map((item) => item.textContent))
      .toEqual(['Sharing', 'Appearance', 'Account', 'About Lunara']);
  });

  it('comes first on a phone', async () => {
    setWidth(390);
    const { lunara, screen } = await open(null);
    expect(screen.names('h1, h2')).toEqual(['Settings']);
    await screen.click(screen.all('.settings-item')[2]!);
    expect(screen.names('h2')).toEqual(['Data']);
    await screen.click(screen.all('.settings-back')[0]!);
    expect(lunara.store.state.settingsSection).toBeNull();
    expect(screen.names('h1, h2')).toEqual(['Settings']);
  });

  it('stands next to the first section where there is room for both', async () => {
    setWidth(390);
    const { lunara, screen } = await open(null);
    setWidth(1280);
    await screen.settled();
    expect(screen.names('h1, h2')).toEqual(['Settings', 'Cycle and estimate']);
    // Nobody has chosen it, so a narrow window shows the list again.
    expect(lunara.store.state.settingsSection).toBeNull();
  });
});

describe('sharing', () => {
  it('names the other person and takes effect right away', async () => {
    const { screen } = await open('partner');
    expect(screen.text).toContain('Connected with Sam. Sam only sees what is switched on here.');
    const days = screen.field('Period days');
    expect(days.checked).toBe(true);
    await screen.click(days);
    expect(server.sharing.sharePeriodDates).toBe(false);
    expect(screen.field('Period days').checked).toBe(false);
  });

  it('can always stop the fertile window but only start it together with the estimate', async () => {
    const { screen } = await open('partner');
    const fertility = () => screen.field('Fertile window');
    expect(fertility().disabled).toBe(false);
    await screen.click(fertility());
    expect(server.sharing.shareFertileWindow).toBe(false);
    expect(fertility().disabled).toBe(true);
    expect(screen.text).toContain('Only possible if Lunara estimates it');
  });

  it('is locked without a connection', async () => {
    const { screen } = await open('partner');
    setOnline(false);
    window.dispatchEvent(new Event('offline'));
    await screen.settled();
    expect(screen.all<HTMLInputElement>('[role="switch"]').every(({ disabled }) => disabled)).toBe(true);
    expect(screen.text).toContain('Changing this needs a connection to the server.');
  });
});

describe('cycle settings', () => {
  it('only save a length that makes sense', async () => {
    const { screen } = await open('cycle');
    await screen.type('Usual cycle length in days', '9');
    expect(screen.text).toContain('Enter a number from 15 to 90.');
    expect(screen.button('Save').disabled).toBe(true);
    await screen.type('Usual cycle length in days', '31');
    await screen.press('Save');
    expect(server.profile.typicalCycleLengthOptional).toBe(31);
    expect(screen.names('button')).not.toContain('Save');
  });
});

describe('data', () => {
  it('leaves Lunara unencrypted only after somebody agreed', async () => {
    const saved: string[] = [];
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(function download(this: HTMLAnchorElement) {
      saved.push(this.download);
    });
    const { screen } = await open('data', [ENTRY]);
    expect(screen.button('Save as CSV').disabled).toBe(true);
    await screen.click(screen.all('.checkbox input')[0]!);
    await screen.press('Save as CSV');
    await screen.press('Save as JSON');
    expect(saved).toEqual(['lunara-2026-12-22.csv', 'lunara-2026-12-22.json']);
  });
});

describe('signing out', () => {
  it('warns about changes that would be lost', async () => {
    const { lunara, screen } = await open('account', [ENTRY]);
    expect(screen.text).toContain('Signing out removes all cycle data from this browser. It stays on the server.');
    setOnline(false);
    await lunara.periods.change(ENTRY.id, { endDate: '2026-12-10' });
    await screen.settled();
    expect(screen.text).toContain('One change is not on the server yet and gets lost if you sign out now.');
    await screen.press('Sign out');
    expect(screen.names('dialog')).toEqual(['Sign out now?']);
    await screen.press('Cancel');
    expect(lunara.store.state.user).not.toBeNull();
    await screen.press('Sign out');
    await screen.press('Sign out anyway');
    expect(lunara.store.state.user).toBeNull();
    await expect(stored('mutations')).resolves.toEqual([]);
  });

  it('asks nothing while there is nothing to lose', async () => {
    const { lunara, screen } = await open('account', [ENTRY]);
    await screen.press('Sign out');
    expect(lunara.store.state.user).toBeNull();
    expect(screen.heading).toBe('Sign in');
  });
});

describe('about Lunara', () => {
  it('downloads the Android app from the same server like any other file', async () => {
    const { screen } = await open('about');
    const link = screen.find<HTMLAnchorElement>('a', 'Download APK');
    expect(link.getAttribute('href')).toBe('/api/v1/downloads/lunara.apk');
    expect(link.download).toBe('lunara.apk');
    const requests = server.requests.length;
    const click = new MouseEvent('click', { bubbles: true, cancelable: true });
    link.dispatchEvent(click);
    expect(click.defaultPrevented).toBe(false);
    expect(server.requests).toHaveLength(requests);
  });

  it('says where the donation link leads before anything opens', async () => {
    const { lunara, screen } = await open('about');
    await screen.press('Support the development');
    expect(screen.text).toContain('This opens PayPal in a new tab.');
    expect(screen.text).toContain(DONATION_URL);
    const link = screen.find<HTMLAnchorElement>('a', 'Open PayPal');
    expect([link.href, link.target, link.rel]).toEqual([DONATION_URL, '_blank', 'noopener noreferrer']);
    await screen.press('Cancel');
    expect(lunara.store.state.dialog).toBeNull();
    expect(screen.all('dialog')).toEqual([]);
  });

  it('uses the donation address of the Android app', () => {
    const brand = readFileSync('../android/app/src/main/res/values/brand.xml', 'utf8');
    expect(brand).toContain(`<string name="donation_url" translatable="false">${DONATION_URL}</string>`);
  });
});

describe('the connection', () => {
  it('explains a refused change and lets go of it after a question', async () => {
    const { lunara, screen } = await open(null, [ENTRY]);
    server.periods.set(ALEX.id, [{ ...ENTRY, version: 7 }]);
    await lunara.periods.change(ENTRY.id, { endDate: '2026-12-10' });
    await screen.settled();
    await screen.press('Change refused');
    expect(screen.text).toContain('The server has not accepted one change. Until you decide, it only exists on this device.');
    expect(screen.text).toContain('Another device has changed this entry in the meantime.');
    await screen.press('Discard');
    expect(screen.text).toContain('Period 7 to 10 December: your version is lost, and the one on the server applies again.');
    await screen.press('Cancel');
    expect(lunara.store.state.periods).toMatchObject([{ endDate: '2026-12-10' }]);
    await screen.press('Discard');
    await screen.press('Discard');
    expect(lunara.store.state).toMatchObject({ sync: { waiting: 0, refused: [] }, periods: [{ endDate: '2026-12-11', version: 7 }] });
    expect(screen.text).toContain('This device and the server are in sync.');
  });

  it('can send a refused change again', async () => {
    const { lunara, screen } = await open(null, [ENTRY]);
    server.periods.set(ALEX.id, [{ ...ENTRY, version: 7 }]);
    await lunara.periods.change(ENTRY.id, { endDate: '2026-12-10' });
    await screen.settled();
    await screen.press('Change refused');
    await screen.press('Send anyway');
    expect(server.periods.get(ALEX.id)).toMatchObject([{ endDate: '2026-12-10', version: 8 }]);
    expect(screen.text).toContain('This device and the server are in sync.');
  });

  it('has nothing to send again for an entry that is gone', async () => {
    const { lunara, screen } = await open(null, [ENTRY]);
    server.periods.set(ALEX.id, []);
    await lunara.periods.change(ENTRY.id, { endDate: '2026-12-10' });
    await screen.settled();
    await screen.press('Change refused');
    expect(screen.text).toContain('Another device has deleted this entry in the meantime.');
    expect(screen.names('dialog button')).toEqual(['Close', 'Discard']);
  });
});

describe('a backup of this browser', () => {
  const PASSPHRASE = 'synthetic backup passphrase';

  async function openVault() {
    const lunara = await openApp();
    await lunara.vault.create('synthetic vault passphrase');
    await lunara.periods.add('2026-12-07', '2026-12-11');
    lunara.navigation.go('settings', { section: 'data' });
    screen = await new Screen(lunara).open();
    return { lunara, screen };
  }

  it('is saved under a passphrase that was typed twice and brings everything back', async () => {
    let file!: File;
    vi.spyOn(URL, 'createObjectURL').mockImplementation((data) => {
      file = new File([data as Blob], 'synthetic.lunarabackup');
      return 'blob:synthetic';
    });
    vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => undefined);
    const { lunara, screen } = await openVault();
    await screen.press('Save backup');
    await screen.type('Backup passphrase', PASSPHRASE);
    await screen.type('Repeat passphrase', 'synthetic backup passphrasE');
    await screen.press('Save');
    expect(screen.text).toContain('The two passphrases differ.');
    await screen.type('Repeat passphrase', PASSPHRASE);
    await screen.press('Save');
    await vi.waitFor(() => expect(lunara.store.state.toast?.message).toBe('backupSaved'), { timeout: 5_000 });
    expect(await file.text()).not.toContain('2026-12-07');

    await lunara.periods.remove(lunara.store.state.periods[0]!.id);
    await screen.choose('Restore backup', file);
    expect(screen.text).toContain('The backup replaces all entries and settings that are stored here.');
    const restore = () => screen.click(screen.all('dialog [type="submit"]')[0]!);
    await screen.type('Backup passphrase', 'another passphrase');
    await restore();
    await vi.waitFor(() => expect(screen.text).toContain('The passphrase does not match this backup.'), { timeout: 5_000 });
    expect(lunara.store.state.periods).toEqual([]);
    await screen.type('Backup passphrase', PASSPHRASE);
    await restore();
    await vi.waitFor(() => expect(lunara.store.state.toast?.message).toBe('backupRestored'), { timeout: 5_000 });
    expect(lunara.store.state.periods).toMatchObject([{ startDate: '2026-12-07', endDate: '2026-12-11' }]);
    expect(screen.all('dialog')).toEqual([]);
  });

  it('is refused when it is something else', async () => {
    const { screen } = await openVault();
    await screen.choose('Restore backup', new File(['{"format":"synthetic"}'], 'other.json'));
    await screen.type('Backup passphrase', PASSPHRASE);
    await screen.click(screen.all('dialog [type="submit"]')[0]!);
    expect(screen.text).toContain('This file is not a Lunara backup, or it is damaged.');
  });
});

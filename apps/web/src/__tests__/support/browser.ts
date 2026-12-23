import { locks } from 'node:worker_threads';
import { vi } from 'vitest';
import { Lunara } from '../../app/lunara';
import { signedOutState } from '../../app/state';
import { emptyDatabase } from './database';
import { FakeServer, PASSWORD } from './fake-server';

/** Connects the tabs of one test. The channel of Node would also reach the tests that run next to it. */
class TabChannel {
  private static readonly open = new Set<TabChannel>();
  static muted = false;
  onmessage: ((event: { data: unknown }) => void) | null = null;

  constructor(private readonly name: string) {
    TabChannel.open.add(this);
  }

  static closeAll(): void {
    TabChannel.open.clear();
    TabChannel.muted = false;
  }

  postMessage(data: unknown): void {
    if (TabChannel.muted) return;
    for (const other of TabChannel.open) {
      if (other !== this && other.name === this.name) queueMicrotask(() => other.onmessage?.({ data: structuredClone(data) }));
    }
  }
}

vi.stubGlobal('BroadcastChannel', TabChannel);
// Every browser has them, but not the one that is simulated here.
Object.defineProperty(navigator, 'locks', { configurable: true, value: locks });

/** From now on no tab hears of the others, as if the browser had put them to sleep. */
export function muteTabs(): void {
  TabChannel.muted = true;
}

/** A tab knows nothing but what the browser has stored. Loading the page again starts a new app in it. */
export class Tab {
  private static readonly all: Tab[] = [];
  lunara!: Lunara;
  reloads = 0;

  static async open(): Promise<Tab> {
    const tab = new Tab();
    Tab.all.push(tab);
    await tab.load();
    return tab;
  }

  /** Ends the apps of an earlier test. They would go on and visit the server of the next one. */
  static async closeAll(): Promise<void> {
    TabChannel.closeAll();
    for (const { lunara } of Tab.all.splice(0)) {
      lunara.store.update(signedOutState());
      // Waits for a visit that is still under way. Without a user there is no other one.
      await lunara.data.update();
    }
  }

  private load(): Promise<void> {
    const lunara = new Lunara(() => {
      if (this.lunara !== lunara) return;
      this.reloads += 1;
      lunara.store.update(signedOutState());
      void this.load();
    });
    this.lunara = lunara;
    return lunara.start();
  }
}

/** Leaves nothing of an earlier test behind and answers all requests from a fresh server. */
export async function freshBrowser(path = '/'): Promise<FakeServer> {
  await Tab.closeAll();
  setWidth(1280);
  localStorage.clear();
  sessionStorage.clear();
  history.replaceState(null, '', path);
  setOnline(true);
  await emptyDatabase();
  const server = new FakeServer();
  vi.stubGlobal('fetch', server.fetch);
  return server;
}

export function setOnline(online: boolean): void {
  vi.spyOn(navigator, 'onLine', 'get').mockReturnValue(online);
}

/** Phones have about 390 pixels. */
export function setWidth(width: number): void {
  (window as unknown as { happyDOM: { setViewport: (size: { width: number }) => void } }).happyDOM.setViewport({ width });
}

/** Another app or another tab is in front of the page, or no longer. */
export function setVisible(visible: boolean): void {
  vi.spyOn(document, 'visibilityState', 'get').mockReturnValue(visible ? 'visible' : 'hidden');
  document.dispatchEvent(new Event('visibilitychange'));
}

/** Opens the app in a new tab. */
export async function openApp(): Promise<Lunara> {
  return (await Tab.open()).lunara;
}

/** Midday in the reader's time zone. Only the date is fixed, timers keep running. */
export function setToday(date: string): void {
  vi.useFakeTimers({ toFake: ['Date'], now: new Date(`${date}T12:00:00`) });
}

export async function signedIn(username = 'alex'): Promise<Lunara> {
  const lunara = await openApp();
  await lunara.account.signIn(username, PASSWORD);
  return lunara;
}

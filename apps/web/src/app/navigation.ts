import { monthKey } from '../date';
import type { AppState, Screen, SettingsSection } from './state';
import type { Store } from './store';

interface Place {
  screen: Screen;
  settingsSection: SettingsSection | null;
}

const SCREENS: readonly Screen[] = ['today', 'calendar', 'history', 'settings'];

function storedPlace(state: unknown): Place | null {
  const place = (state as { lunara?: Partial<Place> } | null)?.lunara;
  if (!place || !SCREENS.includes(place.screen!)) return null;
  return { screen: place.screen!, settingsSection: place.settingsSection ?? null };
}

/**
 * Lets the browser's back button walk through the screens. The address stays
 * the same, so neither the history nor a proxy log shows what was opened.
 */
export class Navigation {
  constructor(private readonly store: Store<AppState>) {}

  listen(): void {
    this.rememberStart();
    window.addEventListener('popstate', (event) => {
      const place = storedPlace(event.state);
      if (place) this.store.update({ ...place, dialog: null });
    });
  }

  /** Returning from the identity provider replaces the first entry, so it is written once more. */
  rememberStart(): void {
    this.remember('replaceState');
  }

  go(screen: Screen, details: { section?: SettingsSection | null; date?: string } = {}): void {
    const { date, section = null } = details;
    const { screen: from, settingsSection } = this.store.state;
    this.store.update({
      screen,
      settingsSection: section,
      dialog: null,
      ...(date ? { selectedDate: date, calendarMonth: date.slice(0, 7) } : {}),
      ...(screen === 'calendar' && !date && from !== 'calendar' ? { selectedDate: null, calendarMonth: monthKey() } : {}),
    });
    if (from !== screen || settingsSection !== section) this.remember('pushState');
  }

  private remember(method: 'pushState' | 'replaceState'): void {
    const { screen, settingsSection } = this.store.state;
    history[method]({ lunara: { screen, settingsSection } satisfies Place }, '');
  }
}

import type { LunaraApi } from '../api';
import { optional } from '../http';
import type { Language, PreferredLanguage, UserIdentity } from '../types';
import type { AppState, ThemePreference } from './state';
import type { Store } from './store';

const LANGUAGE_KEY = 'lunara-language';
const LANGUAGE_DEFAULT_KEY = 'lunara-language-default';
const THEME_KEY = 'lunara-theme';

/** Has to match --paper in tokens.css, the browser paints its bars with it. */
const BAR_COLORS = { light: '#FFFFFF', dark: '#10191C' } as const;

/** New browsers start in English. An explicit choice is kept. */
export function storedLanguage(): Language {
  return localStorage.getItem(LANGUAGE_KEY) === 'de' ? 'de' : 'en';
}

export function storedTheme(): ThemePreference {
  const stored = localStorage.getItem(THEME_KEY);
  return stored === 'light' || stored === 'dark' ? stored : 'system';
}

export function accountLanguage(language: Language): PreferredLanguage {
  return language === 'de' ? 'DE' : 'EN';
}

/** Language and appearance. Both belong to the browser, not to the account. */
export class Preferences {
  constructor(
    private readonly store: Store<AppState>,
    private readonly api: Pick<LunaraApi, 'updateLanguage'>,
  ) {}

  apply(): void {
    const { language, theme } = this.store.state;
    const root = document.documentElement;
    root.lang = language;
    root.dataset.theme = theme;
    for (const meta of document.querySelectorAll<HTMLMetaElement>('meta[name="theme-color"]')) {
      const scheme = meta.media.includes('dark') ? 'dark' : 'light';
      meta.content = BAR_COLORS[theme === 'system' ? scheme : theme];
    }
  }

  /**
   * Before 1.3.5 the web app defaulted to German. Browsers that already held
   * Lunara data at their first 1.3.5 start but never stored an explicit choice
   * keep German. The decision is recorded once, so data created later in a new
   * English installation is never mistaken for an old setup.
   */
  async keepLegacyLanguage(hasExistingData: () => Promise<boolean>): Promise<void> {
    if (localStorage.getItem(LANGUAGE_KEY) !== null) return;
    if (localStorage.getItem(LANGUAGE_DEFAULT_KEY) === null) {
      localStorage.setItem(LANGUAGE_DEFAULT_KEY, (await hasExistingData()) ? 'legacy-de' : 'en');
    }
    if (localStorage.getItem(LANGUAGE_DEFAULT_KEY) === 'legacy-de') this.show({ language: 'de' });
  }

  /** An explicit choice in this browser wins, otherwise the account decides. */
  followAccount(user: UserIdentity): void {
    if (localStorage.getItem(LANGUAGE_KEY) !== null) return;
    this.show({ language: user.preferredLanguage === 'DE' ? 'de' : 'en' });
  }

  /** Somebody has chosen something else in another tab. */
  followTabs(): void {
    this.show({ theme: storedTheme(), ...(localStorage.getItem(LANGUAGE_KEY) === null ? {} : { language: storedLanguage() }) });
  }

  setLanguage(language: Language): void {
    localStorage.setItem(LANGUAGE_KEY, language);
    this.show({ language });
  }

  /** The server writes tips and questions in the language of the account. A choice in this browser decides it. */
  async matchAccountLanguage(user: UserIdentity): Promise<UserIdentity> {
    const preferredLanguage = accountLanguage(storedLanguage());
    if (localStorage.getItem(LANGUAGE_KEY) === null || user.preferredLanguage === preferredLanguage) return user;
    return optional(this.api.updateLanguage(preferredLanguage), user);
  }

  setTheme(theme: ThemePreference): void {
    localStorage.setItem(THEME_KEY, theme);
    this.show({ theme });
  }

  private show(patch: Partial<Pick<AppState, 'language' | 'theme'>>): void {
    this.store.update(patch);
    this.apply();
  }
}

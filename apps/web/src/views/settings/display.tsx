import type { ThemePreference } from '../../app/state';
import type { Language } from '../../types';
import { useLunara } from '../../ui/context';
import { Choice } from '../../ui/controls';

const LANGUAGES: ReadonlyArray<{ value: Language; label: string }> = [
  { value: 'de', label: 'Deutsch' },
  { value: 'en', label: 'English' },
];

export function DisplaySettings() {
  const { lunara, state: { language, theme }, t } = useLunara();
  const themes: ReadonlyArray<{ value: ThemePreference; label: string }> = [
    { value: 'system', label: t('themeSystem') },
    { value: 'light', label: t('themeLight') },
    { value: 'dark', label: t('themeDark') },
  ];
  return (
    <div class="form">
      <Choice legend={t('language')} options={LANGUAGES} value={language} onChange={(value) => lunara.setLanguage(value)} />
      <Choice legend={t('theme')} options={themes} value={theme} onChange={(value) => lunara.setTheme(value)} />
    </div>
  );
}

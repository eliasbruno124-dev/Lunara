import type { ComponentType } from 'preact';
import type { AppState, SettingsSection } from '../../app/state';
import type { MessageKey } from '../../i18n';
import { useLunara } from '../../ui/context';
import { Icon } from '../../ui/icon';
import { useMediaQuery } from '../../ui/media-query';
import { AboutSettings } from './about';
import { AccountSettings } from './account';
import { CycleProfileSettings } from './cycle';
import { DataSettings } from './data';
import { DisplaySettings } from './display';
import { Sharing, SharedWithMe } from './partner';

interface Section {
  id: SettingsSection;
  title: MessageKey;
  summary: MessageKey;
  view: ComponentType;
  available: (state: AppState) => boolean;
}

const SECTIONS: readonly Section[] = [
  {
    id: 'cycle', title: 'settingsCycle', summary: 'settingsCycleSummary', view: CycleProfileSettings,
    available: ({ user }) => user?.role === 'TRACKER',
  },
  {
    id: 'partner', title: 'settingsPartner', summary: 'settingsPartnerSummary', view: Sharing,
    available: ({ localMode, user }) => !localMode && user?.role === 'TRACKER',
  },
  {
    id: 'partner', title: 'settingsShared', summary: 'settingsSharedSummary', view: SharedWithMe,
    available: ({ user }) => user?.role === 'PARTNER',
  },
  {
    id: 'data', title: 'settingsData', summary: 'settingsDataSummary', view: DataSettings,
    available: ({ user }) => user?.role === 'TRACKER',
  },
  { id: 'display', title: 'settingsDisplay', summary: 'settingsDisplaySummary', view: DisplaySettings, available: () => true },
  {
    id: 'account', title: 'settingsAccount', summary: 'settingsAccountSummary', view: AccountSettings,
    available: ({ localMode }) => !localMode,
  },
  { id: 'about', title: 'settingsAbout', summary: 'settingsAboutSummary', view: AboutSettings, available: () => true },
];

const WIDE = '(min-width: 56rem)';

/** Phones show either the list or one section. With enough room both are visible, and one section is always open. */
export function SettingsView() {
  const { lunara, state, t } = useLunara();
  const wide = useMediaQuery(WIDE);
  const sections = SECTIONS.filter((section) => section.available(state));
  const chosen = sections.find((section) => section.id === state.settingsSection);
  const shown = chosen ?? (wide ? sections[0] : undefined);
  const open = (id: SettingsSection | null) => lunara.navigation.go('settings', { section: id });
  // Only the headline of what somebody has asked for takes the focus.
  return (
    <div class={`settings${shown ? ' has-section' : ''}`}>
      <div class="settings-list">
        <h1 class="title" {...(chosen ? {} : { tabIndex: -1 })}>{t('settings')}</h1>
        <ul>
          {sections.map((section) => (
            <li key={section.id}>
              <button
                type="button" class="settings-item" onClick={() => open(section.id)}
                {...(section === shown ? { 'aria-current': 'true' as const } : {})}
              >
                <span class="settings-item-title">{t(section.title)}</span>
                <span class="small muted">{t(section.summary)}</span>
                <Icon name="forward" size={20} />
              </button>
            </li>
          ))}
        </ul>
      </div>
      {shown ? (
        <div class="settings-section" key={shown.id}>
          <button type="button" class="button quiet settings-back" onClick={() => open(null)}>
            <Icon name="back" size={20} />{t('settings')}
          </button>
          <h2 class="value" {...(chosen ? { tabIndex: -1 } : {})}>{t(shown.title)}</h2>
          <shown.view />
        </div>
      ) : null}
    </div>
  );
}

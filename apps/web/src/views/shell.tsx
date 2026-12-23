import type { ComponentType } from 'preact';
import { useEffect } from 'preact/hooks';
import type { Screen } from '../app/state';
import type { MessageKey } from '../i18n';
import { useLunara } from '../ui/context';
import { useArrival } from '../ui/focus';
import { BrandMark, Icon, type IconName } from '../ui/icon';
import { CalendarView } from './calendar-view';
import { HistoryView } from './history-view';
import { PartnerToday } from './partner-today';
import { PeriodDialog } from './period-dialog';
import { EraseVaultDialog, SupportDialog } from './settings/dialogs';
import { SettingsView } from './settings/settings-view';
import { SyncButton, SyncDialog } from './sync-status';
import { TrackerToday } from './tracker-today';

const SCREENS: ReadonlyArray<{ screen: Screen; label: MessageKey; icon: IconName }> = [
  { screen: 'today', label: 'today', icon: 'today' },
  { screen: 'calendar', label: 'calendar', icon: 'calendar' },
  { screen: 'history', label: 'history', icon: 'history' },
  { screen: 'settings', label: 'settings', icon: 'settings' },
];

function Today() {
  const { state: { user } } = useLunara();
  return user?.role === 'PARTNER' ? <PartnerToday /> : <TrackerToday />;
}

const VIEWS: Record<Screen, ComponentType> = {
  today: Today, calendar: CalendarView, history: HistoryView, settings: SettingsView,
};

export function Shell() {
  const { lunara, state: { screen, settingsSection }, t } = useLunara();
  const View = VIEWS[screen];
  const title = t(SCREENS.find((item) => item.screen === screen)!.label);

  useEffect(() => {
    document.title = `${title} · Lunara`;
  }, [title]);
  useArrival(`${screen} ${settingsSection ?? ''}`);

  return (
    <div class="shell">
      <header class="top">
        <div class="top-inner">
          <p class="brand"><BrandMark /><span>Lunara</span></p>
          <nav class="tabs" aria-label={t('mainNavigation')}>
            {SCREENS.map((item) => (
              <button
                type="button" key={item.screen} class="tab" onClick={() => lunara.navigation.go(item.screen)}
                {...(item.screen === screen ? { 'aria-current': 'page' as const } : {})}
              >
                <Icon name={item.icon} /><span>{t(item.label)}</span>
              </button>
            ))}
          </nav>
          <SyncButton />
        </div>
      </header>
      <main id="main-content" class="page" tabIndex={-1}>
        <View />
      </main>
      <OpenDialog />
    </div>
  );
}

function OpenDialog() {
  const { state: { dialog } } = useLunara();
  switch (dialog?.kind) {
    case 'period': return <PeriodDialog key={dialog.period?.id ?? 'new'} period={dialog.period} startDate={dialog.startDate} />;
    case 'sync': return <SyncDialog />;
    case 'erase-vault': return <EraseVaultDialog />;
    case 'support': return <SupportDialog />;
    default: return null;
  }
}

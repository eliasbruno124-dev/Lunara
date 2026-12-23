import { defaultPortableExtras, type PortableBackupExtras } from '../backup';
import { monthKey, todayIso } from '../date';
import type { MessageKey, MessageValues } from '../i18n';
import type { RefusedPeriod } from '../outbox';
import type {
  CheckIn,
  CycleProfile,
  InvitationResponse,
  Language,
  MetaResponse,
  OpenInvitation,
  PartnerDashboard,
  PartnerTip,
  PeriodEvent,
  Prediction,
  SharingSettings,
  UserIdentity,
} from '../types';

export type Screen = 'today' | 'calendar' | 'history' | 'settings';
export type SettingsSection = 'cycle' | 'partner' | 'data' | 'display' | 'account' | 'about';
export type ThemePreference = 'system' | 'light' | 'dark';

/** Something only the server knows. It is loaded when a screen needs it. */
export type Remote<Value> =
  | { status: 'idle' | 'loading' | 'failed'; value: null }
  | { status: 'ready' | 'saving'; value: Value };

const IDLE = { status: 'idle', value: null } as const;

export type DialogState =
  | { kind: 'period'; period: PeriodEvent | null; startDate: string }
  | { kind: 'sync' }
  | { kind: 'erase-vault' }
  | { kind: 'support' };

export interface ToastState {
  id: number;
  message: MessageKey;
  values?: MessageValues;
  undo?: () => Promise<void>;
}

/** The other account of the household. A tracker without a partner has none. */
export interface Household {
  other: { displayName: string } | null;
  openInvitations: OpenInvitation[];
}

export interface CreatedInvitation {
  invitation: InvitationResponse;
  /** Null when the server answered with a link that does not lead back to this address. */
  link: string | null;
}

export type InvitationProblem = 'conflict' | 'failed';

/** Changes of an ended session. They are sent once the same account signs in again. */
export interface UnsentChanges {
  username: string;
  count: number;
}

/** What the server does not know yet. */
export interface SyncState {
  /** Changes that go there on their own. */
  waiting: number;
  /** Periods with a change it does not take. They need a decision. */
  refused: readonly RefusedPeriod[];
  lastSuccessfulAt: string | null;
}

const IN_SYNC: SyncState = { waiting: 0, refused: [], lastSuccessfulAt: null };

/** The provider identity waits in memory for the password that confirms it. */
export interface PendingProviderLink {
  token: string;
  userId: string;
  receivedAt: number;
}

export interface BeforeInstallPromptEvent extends Event {
  prompt(): Promise<void>;
  userChoice: Promise<{ outcome: 'accepted' | 'dismissed' }>;
}

export interface AppState {
  starting: boolean;
  language: Language;
  theme: ThemePreference;
  online: boolean;
  /** The device's calendar day. It changes at midnight and when the app comes back. */
  today: string;

  screen: Screen;
  settingsSection: SettingsSection | null;
  calendarMonth: string;
  selectedDate: string | null;
  dialog: DialogState | null;
  toast: ToastState | null;

  /** Data stays in this browser, encrypted with a passphrase. There is no account. */
  localMode: boolean;
  vaultExists: boolean;
  vaultExtras: PortableBackupExtras;

  meta: MetaResponse | null;
  user: UserIdentity | null;
  entry: 'server' | 'local';
  entryProblem: MessageKey | null;
  unsent: UnsentChanges | null;

  periods: PeriodEvent[];
  prediction: Prediction | null;
  sync: SyncState;
  syncing: boolean;
  /** False while Lunara answers with errors, or not at all, although the device is online. */
  serverReachable: boolean;

  dashboard: PartnerDashboard | null;
  tip: PartnerTip | null;
  /** Which of today's suitable tips is shown. */
  tipVariant: number;
  tipRated: boolean;
  checkIns: CheckIn[];

  household: Remote<Household>;
  sharing: Remote<SharingSettings>;
  profile: Remote<CycleProfile>;
  createdInvitation: CreatedInvitation | null;
  invitationCode: string | null;
  invitationProblem: InvitationProblem | null;
  invitationBusy: boolean;

  providerLinked: Remote<boolean>;
  pendingProviderLink: PendingProviderLink | null;

  installPrompt: BeforeInstallPromptEvent | null;
  /** A new version is installed and only waits for a reload. */
  updateReady: boolean;
}

/** Everything that belongs to one account and has to go when the account changes. */
const ACCOUNT_STATE = {
  user: null,
  unsent: null,
  prediction: null,
  sync: IN_SYNC,
  syncing: false,
  serverReachable: true,
  dashboard: null,
  tip: null,
  tipVariant: 0,
  tipRated: false,
  household: IDLE,
  sharing: IDLE,
  profile: IDLE,
  createdInvitation: null,
  invitationProblem: null,
  invitationBusy: false,
  providerLinked: IDLE,
  selectedDate: null,
  dialog: null,
} as const satisfies Partial<AppState>;

/** How many changes exist in this browser only. They are lost if somebody signs out now. */
export function unsentChanges({ sync }: Pick<AppState, 'sync'>): number {
  return sync.waiting + sync.refused.length;
}

/** The server calculates the forecast. While it does not know every entry, the forecast rests on old ones. */
export function forecastOutdated({ localMode, sync }: Pick<AppState, 'localMode' | 'sync'>): boolean {
  return !localMode && unsentChanges({ sync }) > 0;
}

export function signedOutState() {
  return { ...ACCOUNT_STATE, periods: [], checkIns: [] } satisfies Partial<AppState>;
}

export function initialState(language: Language, theme: ThemePreference): AppState {
  return {
    ...signedOutState(),
    starting: true,
    language,
    theme,
    online: navigator.onLine,
    today: todayIso(),
    screen: 'today',
    settingsSection: null,
    calendarMonth: monthKey(),
    toast: null,
    localMode: false,
    vaultExists: false,
    vaultExtras: defaultPortableExtras(),
    meta: null,
    entry: 'server',
    entryProblem: null,
    invitationCode: null,
    pendingProviderLink: null,
    installPrompt: null,
    updateReady: false,
  };
}

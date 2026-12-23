export type Language = 'de' | 'en';
export type Role = 'TRACKER' | 'PARTNER';
export type PreferredLanguage = 'DE' | 'EN';

export type OidcEnrollmentIntent =
  | { kind: 'login'; preferredLanguage?: PreferredLanguage }
  | { kind: 'new-tracker'; preferredLanguage: PreferredLanguage }
  | { kind: 'link'; userId: string; preferredLanguage?: PreferredLanguage }
  | {
      kind: 'partner';
      invitationCode: string;
      preferredLanguage: PreferredLanguage;
    };

export interface MetaResponse {
  name: string;
  version: string;
  apiVersion: 'v1';
  setupRequired: boolean;
  registrationEnabled: boolean;
  serverTime: string;
  gatewayHeaderName?: 'X-Lunara-Authorization';
  gatewayMode?: 'direct' | 'authentik';
  authenticationMethods?: Array<'PASSWORD' | 'OIDC'>;
  primaryAuthenticationMethod?: 'PASSWORD' | 'OIDC';
  oidc?: {
    providerName: string;
    issuer: string;
    audience: string;
    discoveryUrl: string;
    clientId?: string;
    scopes?: string[];
    enrollment?: {
      registration: boolean;
      invitation: boolean;
      localPasswordRequired: boolean;
      createIfMissingRequired: boolean;
    };
  };
}

export interface UserIdentity {
  id: string;
  username: string;
  displayName: string;
  preferredLanguage: PreferredLanguage;
  role: Role;
  householdId: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: 'Bearer';
  expiresInSeconds: number;
  sessionId: string;
  user: UserIdentity;
}

export interface HouseholdResponse {
  id: string;
  name: string;
  createdAt: string;
  updatedAt: string;
  members: Array<{
    membershipId: string;
    userId: string;
    username: string;
    displayName: string;
    role: Role;
    customRoleLabel?: string | null;
    disabled: boolean;
  }>;
}

export interface InvitationResponse {
  id: string;
  code: string;
  acceptanceUrl: string;
  assignedRole: Role;
  expiresAt: string | null;
}

/** The server keeps only a hash of the code, so an open invitation cannot show it again. */
export interface OpenInvitation {
  id: string;
  createdAt: string;
  expiresAt: string | null;
}

export interface PeriodEvent {
  id: string;
  startDate: string;
  endDate: string | null;
  source?: string;
  createdAt?: string;
  updatedAt?: string;
  deletedAt?: string | null;
  version?: number;
}

export interface Prediction {
  available?: boolean;
  predictedStartFrom?: string;
  predictedStartTo?: string;
  predictedEndFrom?: string;
  predictedEndTo?: string;
  fertileWindowFrom?: string | null;
  fertileWindowTo?: string | null;
  fertilityEstimate?: boolean | { enabled: boolean; available: boolean; estimated: boolean; notContraception: boolean; doesNotConfirmOvulation: boolean; reason: string };
  confidence?: 'LOW' | 'MEDIUM' | 'HIGH' | 'NONE';
  basedOnCycleCount?: number;
  variationDays?: number;
  explanation?: string;
  reason?: string;
}

export type CyclePhase =
  | 'MENSTRUATION'
  | 'FOLLICULAR_ESTIMATE'
  | 'OVULATION_ESTIMATE'
  | 'LUTEAL_ESTIMATE'
  | 'PREMENSTRUAL_ESTIMATE'
  | 'UNKNOWN';

/** Today's entry, reduced to the fields that are shared. Everything else is null or empty. */
export interface SharedDailyLog {
  localDate: string;
  flowLevel?: string | null;
  painLevel?: number | null;
  mood?: string | null;
  energy?: number | null;
  sleepQuality?: number | null;
  customSymptoms?: string[] | null;
  note?: string | null;
}

export interface PartnerDashboard {
  sharingPaused?: boolean;
  /** Effective server permissions, not evidence that health records exist. */
  calendarAccess?: { periodDates: boolean; fertileWindow: boolean };
  /** Missing on servers before 1.7.0. */
  checkInsEnabled?: boolean;
  prediction?: Prediction | null;
  phase?: CyclePhase | null;
  periodDates?: Array<{ startDate: string; endDate: string | null }>;
  todayLog?: SharedDailyLog | null;
}

export interface PartnerTip {
  id: string;
  title: string;
  body: string;
  callToAction: string;
  selectionReason?: 'PERSONAL_REQUEST' | 'SHARED_SYMPTOM' | 'SHARED_CONTEXT' | 'CARE_PREFERENCE' | 'GENERAL';
  source?: { title: string; url: string } | null;
}

/** A short question from one person to the other, later with the answer. It disappears on its own. */
export interface CheckIn {
  id: string;
  direction: 'SENT' | 'RECEIVED';
  prompt: string;
  response: string | null;
  status: 'PENDING' | 'ANSWERED';
  createdAt: string;
  expiresAt: string;
  answeredAt: string | null;
}

/** Why the server does not take a change of a period. */
export type RefusalReason = 'CHANGED' | 'DELETED' | 'SAME_DATE' | 'OVERLAP' | 'FUTURE_DATE';

export interface Refusal {
  /** Servers before 1.7.0 do not say, and neither do errors that have nothing to do with the entry. */
  reason: RefusalReason | 'UNKNOWN';
  /** The version of the entry on the server, if another device has changed it. */
  currentVersion?: number;
}

/** A creation has no version, every later change names the one it builds on. */
export interface PeriodMutationPayload {
  id: string;
  version?: number;
  startDate?: string;
  endDate?: string | null;
  source?: string;
}

export interface SyncMutation {
  clientMutationId: string;
  entityId: string;
  entityType: 'PERIOD';
  operation: 'UPSERT' | 'DELETE';
  payload: PeriodMutationPayload;
  createdAt: number;
  attemptCount: number;
  nextAttemptAt: number;
  /** Set before the first transmission and never reset: the server may already have it. */
  sent?: boolean;
  /**
   * The server does not take it, and somebody has to decide. Versions before 1.7.0 only noted that
   * it had failed, sometimes because of an outage. Without a reason a change is simply sent again.
   */
  refusal?: Refusal;
}

export interface SyncResponse {
  cursor: string;
  hasMore: boolean;
  results: Array<{
    clientMutationId: string;
    entity?: PeriodEvent;
    id?: string;
    deleted?: boolean;
  }>;
  changes: Array<{
    entityType: string;
    operation: string;
    entityId: string;
    entity: PeriodEvent | null;
  }>;
}

/** Everything the partner may see. All switches are shown, a hidden one could not be revoked here. */
export interface SharingSettings {
  sharingPaused: boolean;
  sharePeriodDates: boolean;
  sharePrediction: boolean;
  sharePhase: boolean;
  shareFertileWindow: boolean;
  shareFlow: boolean;
  sharePain: boolean;
  shareMood: boolean;
  shareEnergy: boolean;
  shareSleep: boolean;
  shareSymptoms: boolean;
  shareNotes: boolean;
  tipsEnabled: boolean;
  allowSymptomBasedTips: boolean;
  /** Missing on servers before 1.7.0. */
  checkInsEnabled?: boolean;
}

export type SpecialMode = 'NONE' | 'HORMONAL_CONTRACEPTION' | 'PREGNANCY' | 'POSTPARTUM' | 'MENOPAUSE_TRANSITION' | 'PAUSED';

export interface CycleProfile {
  typicalCycleLengthOptional: number | null;
  typicalPeriodLengthOptional: number | null;
  fertilityPredictionEnabled: boolean;
  predictionPaused: boolean;
  specialMode: SpecialMode;
  /** The server needs it to know which calendar day it is for this account. */
  timezone?: string;
}

import {
  CarePreferences,
  CyclePhase,
  PartnerTip,
  SharingSettings,
  TipFeedback,
} from '@prisma/client';
import type { BuiltInTip, CareAction } from './catalog/index.js';
import { builtInTip } from './tip-catalog.js';

export type SelectableTip = PartnerTip & { feedback: TipFeedback[] };

export interface TipSelectionContext {
  applicablePhases: CyclePhase[];
  sharedSymptoms: string[];
  carePreferences: CarePreferences | null;
  privateDay?: boolean;
}

const EMPTY_CONTEXT: TipSelectionContext = {
  applicablePhases: [],
  sharedSymptoms: [],
  carePreferences: null,
};

const LIKES: Record<CareAction, keyof CarePreferences> = {
  warmth: 'likesWarmth',
  cuddling: 'likesCuddling',
  space: 'likesSpace',
  snacks: 'likesSnacks',
  conversation: 'likesConversation',
  household: 'likesHouseholdHelp',
  reminders: 'likesReminders',
};

/** Words people use for an offer whose text may name it differently. */
const OFFER_WORDS: Record<CareAction, readonly string[]> = {
  warmth: ['Wärme', 'Wärmflasche', 'warmth', 'hot water bottle'],
  cuddling: ['Umarmung', 'Kuscheln', 'Berührung', 'hug', 'cuddle', 'touch'],
  space: ['Ruhe', 'Zeit allein', 'space', 'quiet', 'time alone'],
  snacks: ['Snack'],
  conversation: ['Gespräch', 'Zuhören', 'conversation', 'listening'],
  household: ['Haushaltshilfe', 'household help'],
  reminders: ['Erinnerung', 'reminder'],
};

export function eligibleTips(
  tips: SelectableTip[],
  sharing: SharingSettings,
  context: TipSelectionContext = EMPTY_CONTEXT,
): SelectableTip[] {
  if (!sharing.tipsEnabled || sharing.sharingPaused) return [];
  const switches = sharing as unknown as Record<string, unknown>;
  const sharedSymptoms = new Set(context.sharedSymptoms.map(normalize));

  return tips.filter((tip) => {
    if (!tip.enabled || sharing.disabledTipCategories.includes(tip.category)) return false;
    if (tip.feedback.some((feedback) => feedback.dismissed)) return false;
    if (context.privateDay && usesHealthData(tip)) return false;
    if (!tip.requiredSharedFields.every((field) => switches[field] === true)) return false;
    // Also covers wishes that name a phase without the switch it needs. Naming
    // a phase never grants the permission to use it.
    if (tip.applicablePhase) {
      if (!phaseShared(tip.applicablePhase, sharing)) return false;
      if (!context.applicablePhases.includes(tip.applicablePhase)) return false;
    }
    if (tip.applicableSymptoms.length > 0) {
      if (!sharing.allowSymptomBasedTips || !sharing.shareSymptoms) return false;
      if (!tip.applicableSymptoms.some((symptom) => sharedSymptoms.has(normalize(symptom)))) {
        return false;
      }
    }
    return !unwanted(tip, context.carePreferences);
  });
}

function usesHealthData(tip: SelectableTip): boolean {
  return (
    tip.requiredSharedFields.length > 0 ||
    tip.applicablePhase !== null ||
    tip.applicableSymptoms.length > 0
  );
}

function phaseShared(phase: CyclePhase, sharing: SharingSettings): boolean {
  switch (phase) {
    case CyclePhase.OVULATION_ESTIMATE:
      return sharing.shareFertileWindow;
    case CyclePhase.MENSTRUATION:
      return sharing.sharePhase || sharing.sharePeriodDates;
    case CyclePhase.PREMENSTRUAL_ESTIMATE:
      return sharing.sharePhase || sharing.sharePrediction;
    default:
      return sharing.sharePhase;
  }
}

/** Zero means unknown. A switch that is off is not a dislike. */
export function carePreferenceScore(tip: SelectableTip, care: CarePreferences | null): number {
  const builtIn = builtInTip(tip);
  if (!care || !builtIn) return 0;
  const liked = (builtIn.offers ?? []).filter((offer) => care[LIKES[offer]] === true);
  const named = phrases(care.customHelpfulActions).filter((phrase) =>
    mentions(offerText(tip, builtIn), phrase),
  );
  return liked.length * 3 + named.length * 4;
}

/**
 * Only sorts out built-in tips. A wish the tracker wrote always counts, even
 * "no massage today" from someone who has listed massages as unhelpful.
 */
function unwanted(tip: SelectableTip, care: CarePreferences | null): boolean {
  const builtIn = builtInTip(tip);
  if (!care || !builtIn) return false;
  return phrases(care.customUnhelpfulActions).some((phrase) =>
    mentions(offerText(tip, builtIn), phrase),
  );
}

function offerText(tip: SelectableTip, builtIn: BuiltInTip): string {
  const words = (builtIn.offers ?? []).flatMap((offer) => OFFER_WORDS[offer]);
  return [tip.callToActionDe, tip.callToActionEn, ...words].join(' ');
}

function phrases(value: unknown): string[] {
  if (!Array.isArray(value)) return [];
  return value.filter((item): item is string => typeof item === 'string');
}

function mentions(text: string, phrase: string): boolean {
  const wanted = normalize(phrase);
  return wanted.length >= 3 && normalize(text).includes(wanted);
}

function normalize(value: string): string {
  return value
    .normalize('NFKC')
    .toLocaleLowerCase('de-DE')
    .replace(/[^\p{L}\p{N}]+/gu, ' ')
    .trim();
}

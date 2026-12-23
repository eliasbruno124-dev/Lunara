import { CyclePhase, PartnerTip, PreferredLanguage, TipCategory } from '@prisma/client';
import { PREDEFINED_SYMPTOMS } from '../symptoms/symptom-catalog.js';
import {
  BUILT_IN_TIPS,
  BuiltInTip,
  RETIRED_TIP_NUMBERS,
  TIP_SOURCES,
  TipSource,
} from './catalog/index.js';

/** A built-in tip as it is stored next to the wishes people write themselves. */
export interface CatalogTip {
  id: string;
  category: TipCategory;
  titleDe: string;
  bodyDe: string;
  callToActionDe: string;
  titleEn: string;
  bodyEn: string;
  callToActionEn: string;
  requiredSharedFields: string[];
  applicablePhase: CyclePhase | null;
  applicableSymptoms: string[];
  priority: number;
}

type StoredTip = Pick<PartnerTip, 'id' | 'category' | 'householdId' | 'createdByUserId'>;

const ID_PREFIX = '10000000-0000-4000-8000-';
/** The column predates the daily rotation and no longer influences it. */
const PRIORITY = 50;

const tipId = (number: number) => `${ID_PREFIX}${String(number).padStart(12, '0')}`;

/**
 * Period days and the days before may be used with either of two switches, so
 * `tip-filter.ts` checks those phases itself instead of one field listed here.
 */
function requiredSharedFields(tip: BuiltInTip): string[] {
  if (tip.symptoms) return ['shareSymptoms'];
  if (tip.phase === CyclePhase.OVULATION_ESTIMATE) return ['shareFertileWindow'];
  if (tip.phase === CyclePhase.FOLLICULAR_ESTIMATE || tip.phase === CyclePhase.LUTEAL_ESTIMATE) {
    return ['sharePhase'];
  }
  return [];
}

/** Daily logs hold the key or the label in the tracker's language. */
function symptomSpellings(tip: BuiltInTip): string[] {
  const spellings = PREDEFINED_SYMPTOMS.filter(({ key }) => tip.symptoms?.includes(key)).flatMap(
    ({ key, labelDe, labelEn }) => [key, labelDe, labelEn],
  );
  return [...new Set(spellings)];
}

export const TIP_CATALOG: readonly CatalogTip[] = BUILT_IN_TIPS.map((tip) => ({
  id: tipId(tip.number),
  category: tip.category,
  titleDe: tip.de.title,
  bodyDe: tip.de.body,
  callToActionDe: tip.de.action,
  titleEn: tip.en.title,
  bodyEn: tip.en.body,
  callToActionEn: tip.en.action,
  requiredSharedFields: requiredSharedFields(tip),
  applicablePhase: tip.phase ?? null,
  applicableSymptoms: symptomSpellings(tip),
  priority: PRIORITY,
}));

export const RETIRED_TIP_IDS: readonly string[] = RETIRED_TIP_NUMBERS.map(tipId);

const builtInById = new Map(BUILT_IN_TIPS.map((tip) => [tipId(tip.number), tip]));

/**
 * The record behind a stored tip, or null for anything a person wrote. A wish
 * keeps its own meaning even if its client chose the UUID of a built-in tip.
 */
export function builtInTip(stored: StoredTip): BuiltInTip | null {
  const written =
    stored.category === TipCategory.USER_DEFINED ||
    stored.householdId !== null ||
    stored.createdByUserId !== null;
  return written ? null : (builtInById.get(stored.id) ?? null);
}

export function tipSource(stored: StoredTip, language: PreferredLanguage): TipSource | null {
  const key = builtInTip(stored)?.source;
  if (!key) return null;
  return TIP_SOURCES[key][language === PreferredLanguage.DE ? 'de' : 'en'];
}

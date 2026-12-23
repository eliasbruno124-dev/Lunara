import type { Language } from '../types';

/** The symptoms every Lunara app offers to choose from. */
export const SYMPTOMS = [
  { key: 'CRAMPS', de: 'Krämpfe', en: 'Cramps' },
  { key: 'HEADACHE', de: 'Kopfschmerzen', en: 'Headache' },
  { key: 'BACK_PAIN', de: 'Rückenschmerzen', en: 'Back pain' },
  { key: 'FATIGUE', de: 'Müdigkeit', en: 'Fatigue' },
  { key: 'CRAVINGS', de: 'Heißhunger', en: 'Cravings' },
  { key: 'NAUSEA', de: 'Übelkeit', en: 'Nausea' },
  { key: 'BREAST_TENDERNESS', de: 'Empfindliche Brust', en: 'Breast tenderness' },
  { key: 'SKIN_CHANGES', de: 'Unreine Haut', en: 'Skin changes' },
  { key: 'IRRITABILITY', de: 'Reizbarkeit', en: 'Irritability' },
  { key: 'STRESS', de: 'Stress', en: 'Stress' },
  { key: 'GOOD_MOOD', de: 'Gute Stimmung', en: 'Good mood' },
  { key: 'HIGH_ENERGY', de: 'Hohe Energie', en: 'High energy' },
] as const satisfies ReadonlyArray<Record<'key' | Language, string>>;

/**
 * A shared symptom arrives in the language it was entered in. The common ones
 * are shown in the reader's language, everything else stays as it was written.
 */
export function symptomLabel(entry: string, language: Language): string {
  const normal = (text: string) => text.trim().toLocaleLowerCase('de');
  const known = SYMPTOMS.find(({ key, de, en }) => [key, de, en].some((name) => normal(name) === normal(entry)));
  return known ? known[language] : entry;
}

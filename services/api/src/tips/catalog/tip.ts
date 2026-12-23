import { CyclePhase, TipCategory } from '@prisma/client';
import type { SymptomKey } from '../../symptoms/symptom-catalog.js';
import type { TipSourceKey } from './sources.js';

/**
 * What a tip offers to do. A preference the tracker has switched on ranks a
 * matching offer higher. It is never consent to carry the offer out.
 */
export type CareAction =
  | 'warmth'
  | 'cuddling'
  | 'space'
  | 'snacks'
  | 'conversation'
  | 'household'
  | 'reminders';

export interface TipCopy {
  title: string;
  body: string;
  action: string;
}

/** One built-in tip with everything that belongs to it. */
export interface BuiltInTip {
  /**
   * Last part of the stored UUID. Feedback and dismissals refer to it, so a
   * number is never changed and a retired one is never used again.
   */
  number: number;
  category: TipCategory;
  /** Shown only while this phase applies and its sharing switch is on. */
  phase?: CyclePhase;
  /** Shown only while one of these symptoms is shared for today. */
  symptoms?: readonly SymptomKey[];
  offers?: readonly CareAction[];
  /** Where the facts in the text come from. Purely practical ideas have none. */
  source?: TipSourceKey;
  de: TipCopy;
  /** The same facts as in German, written for English readers and not translated. */
  en: TipCopy;
}

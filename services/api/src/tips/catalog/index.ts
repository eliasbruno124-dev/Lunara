import { CYCLE_TIPS } from './cycle.js';
import { EVERYDAY_TIPS } from './everyday.js';
import { PERIOD_TIPS } from './period.js';
import { PREMENSTRUAL_TIPS } from './premenstrual.js';
import { SYMPTOM_TIPS } from './symptoms.js';
import type { BuiltInTip } from './tip.js';

export const BUILT_IN_TIPS: readonly BuiltInTip[] = [
  ...PERIOD_TIPS,
  ...PREMENSTRUAL_TIPS,
  ...CYCLE_TIPS,
  ...SYMPTOM_TIPS,
  ...EVERYDAY_TIPS,
];

/**
 * Tips that were dropped with 1.7.0. They stay in the database because
 * feedback refers to them, but nobody is shown them any more.
 */
export const RETIRED_TIP_NUMBERS: readonly number[] = [
  1, 3, 7, 8, 10, 12, 13, 15, 19, 21, 23, 24, 32, 40, 42, 43, 44, 47, 49, 52, 54, 56, 59,
];

export { TIP_SOURCES } from './sources.js';
export type { TipSource } from './sources.js';
export type { BuiltInTip, CareAction, TipCopy } from './tip.js';

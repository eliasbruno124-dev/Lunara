import { CyclePhase, TipCategory } from '@prisma/client';
import { PREDEFINED_SYMPTOMS } from '../symptoms/symptom-catalog.js';
import { BUILT_IN_TIPS, CareAction } from './catalog/index.js';
import { TIP_CATALOG } from './tip-catalog.js';
import {
  carePreferenceScore,
  eligibleTips,
  SelectableTip,
  TipSelectionContext,
} from './tip-filter.js';

const builtIns: SelectableTip[] = TIP_CATALOG.map((tip) => ({
  ...tip,
  enabled: true,
  feedback: [],
  createdByUserId: null,
  householdId: null,
  createdAt: new Date(0),
  updatedAt: new Date(0),
}));
const builtIn = (number: number) => builtIns[BUILT_IN_TIPS.findIndex((tip) => tip.number === number)]!;
const numbers = (tips: SelectableTip[]) => tips.map(({ id }) => Number(id.slice(-12)));

/** What a tracker writes, with everything a test does not care about filled in. */
const wish = (overrides: Partial<SelectableTip> = {}): SelectableTip => ({
  ...builtIn(5),
  id: 'wish',
  category: TipCategory.USER_DEFINED,
  createdByUserId: 'tracker',
  householdId: 'relationship',
  ...overrides,
});

const settings = {
  tipsEnabled: true,
  sharingPaused: false,
  disabledTipCategories: [],
  sharePrediction: false,
  sharePeriodDates: false,
  sharePhase: false,
  shareFertileWindow: false,
  shareSymptoms: false,
  allowSymptomBasedTips: false,
};
const sharing = (overrides: object = {}) => ({ ...settings, ...overrides }) as never;
const everythingShared = sharing({
  sharePrediction: true,
  sharePeriodDates: true,
  sharePhase: true,
  shareFertileWindow: true,
  shareSymptoms: true,
  allowSymptomBasedTips: true,
});

const nothing: TipSelectionContext = {
  applicablePhases: [],
  sharedSymptoms: [],
  carePreferences: null,
};
const everything: TipSelectionContext = {
  ...nothing,
  applicablePhases: Object.values(CyclePhase),
  sharedSymptoms: PREDEFINED_SYMPTOMS.map(({ key }) => key),
};
const care = (overrides: object) =>
  ({ customHelpfulActions: [], customUnhelpfulActions: [], ...overrides }) as never;

describe('eligibleTips', () => {
  it('offers every built-in tip once everything is shared and applies', () => {
    expect(eligibleTips(builtIns, everythingShared, everything)).toEqual(builtIns);
  });

  it('offers only tips without health data when nothing is shared', () => {
    const allowed = eligibleTips(builtIns, sharing(), everything);
    expect(allowed.length).toBeGreaterThan(30);
    expect(allowed.every((tip) => !tip.applicablePhase && !tip.applicableSymptoms.length)).toBe(true);
  });

  it('offers nothing while tips are off or sharing is paused', () => {
    expect(eligibleTips(builtIns, sharing({ tipsEnabled: false }), everything)).toEqual([]);
    expect(eligibleTips(builtIns, sharing({ sharingPaused: true }), everything)).toEqual([]);
  });

  it('leaves out retired and dismissed tips and categories that are switched off', () => {
    const tips = [
      { ...builtIn(5), enabled: false },
      { ...builtIn(6), feedback: [{ dismissed: true }] } as unknown as SelectableTip,
      builtIn(9),
      builtIn(50),
    ];
    const allowed = eligibleTips(
      tips,
      sharing({ disabledTipCategories: [TipCategory.FOOD_AND_DRINK] }),
      nothing,
    );
    expect(numbers(allowed)).toEqual([9]);
  });

  it('requires every switch a tip names', () => {
    const tips = [
      wish({ id: 'prediction', requiredSharedFields: ['sharePrediction'] }),
      wish({ id: 'notes', requiredSharedFields: ['shareNotes'] }),
      wish({ id: 'both', requiredSharedFields: ['sharePrediction', 'shareNotes'] }),
    ];
    const allowed = eligibleTips(tips, sharing({ sharePrediction: true }), nothing);
    expect(allowed.map(({ id }) => id)).toEqual(['prediction']);
  });

  it.each([
    [CyclePhase.MENSTRUATION, ['sharePhase', 'sharePeriodDates']],
    [CyclePhase.PREMENSTRUAL_ESTIMATE, ['sharePhase', 'sharePrediction']],
    [CyclePhase.FOLLICULAR_ESTIMATE, ['sharePhase']],
    [CyclePhase.LUTEAL_ESTIMATE, ['sharePhase']],
    [CyclePhase.OVULATION_ESTIMATE, ['shareFertileWindow']],
  ])('uses %s only with one of the switches %s', (phase, allowedSwitches) => {
    const context = { ...nothing, applicablePhases: [phase] };
    const switches = ['sharePhase', 'sharePeriodDates', 'sharePrediction', 'shareFertileWindow'];
    for (const name of switches) {
      const shown = eligibleTips(builtIns, sharing({ [name]: true }), context).some(
        (tip) => tip.applicablePhase === phase,
      );
      expect(`${name} ${shown}`).toBe(`${name} ${allowedSwitches.includes(name)}`);
    }
  });

  it('does not let a wish use a phase without the switch it forgot to name', () => {
    const phaseWish = wish({ applicablePhase: CyclePhase.FOLLICULAR_ESTIMATE });
    const context = { ...nothing, applicablePhases: [CyclePhase.FOLLICULAR_ESTIMATE] };
    expect(eligibleTips([phaseWish], sharing({ sharePhase: true }), context)).toEqual([phaseWish]);
    expect(eligibleTips([phaseWish], sharing(), context)).toEqual([]);
    expect(eligibleTips([phaseWish], sharing({ sharePhase: true }), nothing)).toEqual([]);
  });

  it('needs both symptom switches and the symptom itself', () => {
    const context = { ...nothing, sharedSymptoms: [' krämpfe '] };
    const both = sharing({ shareSymptoms: true, allowSymptomBasedTips: true });
    const forCramps = eligibleTips(builtIns, both, context).filter(
      (tip) => tip.applicableSymptoms.length,
    );
    expect(numbers(forCramps)).toEqual([60, 93, 94, 95, 96]);
    for (const partly of [{ shareSymptoms: true }, { allowSymptomBasedTips: true }]) {
      const allowed = eligibleTips(builtIns, sharing(partly), context);
      expect(allowed.some((tip) => tip.applicableSymptoms.length)).toBe(false);
    }
    const headache = { ...nothing, sharedSymptoms: ['Headache'] };
    const forHeadache = eligibleTips(builtIns, both, headache).filter(
      (tip) => tip.applicableSymptoms.length,
    );
    expect(numbers(forHeadache)).toEqual([61, 97]);
  });

  it('uses no health data at all on a private day', () => {
    const painWish = wish({ requiredSharedFields: ['sharePain'] });
    const generalWish = wish({ id: 'general' });
    const shared = { ...(everythingShared as object), sharePain: true } as never;
    const tips = [...builtIns, painWish, generalWish];
    expect(eligibleTips(tips, shared, everything)).toContain(painWish);
    const allowed = eligibleTips(tips, shared, { ...everything, privateDay: true });
    expect(allowed).toContain(generalWish);
    expect(allowed).not.toContain(painWish);
    expect(
      allowed.every(
        (tip) =>
          !tip.requiredSharedFields.length && !tip.applicablePhase && !tip.applicableSymptoms.length,
      ),
    ).toBe(true);
  });
});

describe('care preferences', () => {
  const likes: Record<CareAction, string> = {
    warmth: 'likesWarmth',
    cuddling: 'likesCuddling',
    space: 'likesSpace',
    snacks: 'likesSnacks',
    conversation: 'likesConversation',
    household: 'likesHouseholdHelp',
    reminders: 'likesReminders',
  };
  const wordFor: Record<CareAction, string> = {
    warmth: 'Wärmflasche',
    cuddling: 'touch',
    space: 'Ruhe',
    snacks: 'snack',
    conversation: 'Zuhören',
    household: 'household help',
    reminders: 'Erinnerung',
  };

  it.each(Object.keys(likes) as CareAction[])('ranks and removes exactly the offers of %s', (action) => {
    const offering = BUILT_IN_TIPS.filter((tip) => tip.offers?.includes(action)).map(({ number }) => number);
    expect(offering.length).toBeGreaterThan(0);

    const liked = builtIns.filter((tip) => carePreferenceScore(tip, care({ [likes[action]]: true })) > 0);
    expect(numbers(liked)).toEqual(offering);

    const allowed = numbers(
      eligibleTips(builtIns, everythingShared, {
        ...everything,
        carePreferences: care({ customUnhelpfulActions: [wordFor[action]] }),
      }),
    );
    for (const number of offering) expect(allowed).not.toContain(number);
  });

  it('knows warmth from touch and company from conversation', () => {
    const score = (number: number, name: string) =>
      carePreferenceScore(builtIn(number), care({ [name]: true }));
    expect(score(11, 'likesWarmth')).toBeGreaterThan(0);
    expect(score(48, 'likesWarmth')).toBe(0);
    expect(score(48, 'likesCuddling')).toBeGreaterThan(0);
    expect(score(5, 'likesConversation')).toBe(0); // accepting a no is not an invitation to talk
    expect(score(100, 'likesSnacks')).toBe(0); // crackers against nausea are not a treat
    expect(score(28, 'likesReminders')).toBe(0); // a reminder for the partner's own promise
  });

  it('treats a switch that is off as unknown', () => {
    const off = Object.fromEntries(Object.values(likes).map((name) => [name, false]));
    expect(eligibleTips(builtIns, everythingShared, { ...everything, carePreferences: care(off) })).toEqual(
      builtIns,
    );
    expect(builtIns.every((tip) => carePreferenceScore(tip, care(off)) === 0)).toBe(true);
  });

  it('compares own words with the text of the action', () => {
    const carePreferences = care({ customHelpfulActions: ['pesto'], customUnhelpfulActions: ['Müll', 'ab'] });
    expect(carePreferenceScore(builtIn(22), carePreferences)).toBeGreaterThan(0);
    const allowed = numbers(eligibleTips(builtIns, everythingShared, { ...everything, carePreferences }));
    expect(allowed).not.toContain(73);
    expect(allowed).toContain(120); // "ab" is too short to mean anything
  });

  it('never drops or reinterprets a wish because of a preference', () => {
    const noMassage = wish({ callToActionDe: 'Bitte heute keine Massage und kein Ratschlag.' });
    const carePreferences = care({
      dislikesUnsolicitedAdvice: true,
      customUnhelpfulActions: ['Massage', 'Ratschlag'],
      likesWarmth: true,
    });
    expect(eligibleTips([noMassage], sharing(), { ...nothing, carePreferences })).toEqual([noMassage]);
    const sameId = wish({ id: builtIn(11).id });
    expect(carePreferenceScore(sameId, carePreferences)).toBe(0);
  });
});

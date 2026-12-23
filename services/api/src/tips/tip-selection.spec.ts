import { CyclePhase, TipCategory } from '@prisma/client';
import { BUILT_IN_TIPS } from './catalog/index.js';
import { TIP_CATALOG } from './tip-catalog.js';
import {
  carePreferenceScore,
  eligibleTips,
  SelectableTip,
  TipSelectionContext,
} from './tip-filter.js';
import { selectPartnerTip } from './tip-selection.js';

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
const wish = (id: string, text: string): SelectableTip => ({
  ...builtIn(5),
  id,
  category: TipCategory.USER_DEFINED,
  createdByUserId: 'tracker',
  householdId: 'relationship',
  callToActionDe: text,
  callToActionEn: text,
});

const nothing: TipSelectionContext = { applicablePhases: [], sharedSymptoms: [], carePreferences: null };
const settings = { tipsEnabled: true, sharingPaused: false, disabledTipCategories: [] };
const sharing = (overrides: object = {}) => ({ ...settings, ...overrides }) as never;
const general = eligibleTips(builtIns, sharing(), nothing);

const START = 20_718 * 86_400_000; // 2026-09-22, the first of three days in the rhythm of the deck
const date = (offset: number) => new Date(START + offset * 86_400_000).toISOString().slice(0, 10);
const pick = (tips: SelectableTip[], day = 0, context = nothing, variant = 0) =>
  selectPartnerTip(tips, 'partner', date(day), context, variant)!;
const days = (count: number, tips: SelectableTip[], context = nothing) =>
  Array.from({ length: count }, (_, day) => pick(tips, day, context));

describe('daily partner tip', () => {
  it('stays the same all day and offers everything else on request', () => {
    const deck = general.map((_, variant) => pick(general, 0, nothing, variant));
    expect(new Set(deck)).toEqual(new Set(general));
    expect(pick(general)).toBe(deck[0]);
    expect(pick(general, 0, nothing, general.length)).toBe(deck[0]);
  });

  it('repeats nothing until every general tip has been shown', () => {
    expect(new Set(days(general.length, general)).size).toBe(general.length);
  });

  it('gives people different tips on the same day', () => {
    const chosen = ['a', 'b', 'c', 'd', 'e'].map(
      (userId) => selectPartnerTip(general, userId, date(0), nothing)!.id,
    );
    expect(new Set(chosen).size).toBeGreaterThan(1);
  });

  it('shows nothing when nothing is allowed and rejects an invalid date', () => {
    expect(selectPartnerTip([], 'partner', date(0), nothing)).toBeUndefined();
    expect(() => selectPartnerTip(general, 'partner', 'today', nothing)).toThrow('Invalid tip date');
  });

  it('puts wishes first and takes turns between them', () => {
    const wishes = [wish('wish-1', 'Bitte um 18 Uhr.'), wish('wish-2', 'Bitte erst morgen.')];
    const chosen = days(4, [...general, ...wishes]);
    expect(chosen.every((tip) => wishes.includes(tip))).toBe(true);
    expect(chosen[0]).not.toBe(chosen[1]);
    expect(pick([...general, ...wishes], 0, nothing, 2).category).not.toBe(TipCategory.USER_DEFINED);
  });

  it('answers a symptom shared today before anything else', () => {
    const context = {
      ...nothing,
      applicablePhases: [CyclePhase.MENSTRUATION],
      sharedSymptoms: ['CRAMPS'],
      carePreferences: { likesHouseholdHelp: true } as never,
    };
    const allowed = eligibleTips(
      builtIns,
      sharing({ sharePhase: true, shareSymptoms: true, allowSymptomBasedTips: true }),
      context,
    );
    const chosen = days(5, allowed, context);
    expect(chosen.every((tip) => tip.applicableSymptoms.includes('CRAMPS'))).toBe(true);
    expect(new Set(chosen).size).toBe(5);
  });

  it('does not show the only tip for a lasting symptom every single day', () => {
    const context = { ...nothing, sharedSymptoms: ['Stress'] };
    const allowed = eligibleTips(
      builtIns,
      sharing({ shareSymptoms: true, allowSymptomBasedTips: true }),
      context,
    );
    const chosen = days(6, allowed, context).map((tip) => tip.applicableSymptoms.length > 0);
    expect(chosen).toEqual([true, true, false, true, true, false]);
    const thirdDay = allowed.map((_, variant) => pick(allowed, 2, context, variant));
    expect(thirdDay[1]!.applicableSymptoms).toContain('STRESS');
    expect(new Set(thirdDay)).toEqual(new Set(allowed));
  });

  it('gives the phase two days out of three, whatever is liked', () => {
    const context = {
      ...nothing,
      applicablePhases: [CyclePhase.MENSTRUATION],
      carePreferences: { likesHouseholdHelp: true, likesConversation: true } as never,
    };
    const allowed = eligibleTips(builtIns, sharing({ sharePhase: true }), context);
    const chosen = days(24, allowed, context).map((tip) => tip.applicablePhase !== null);
    expect(chosen).toEqual(Array.from({ length: 24 }, (_, day) => day % 3 !== 2));
    const deck = allowed.map((_, variant) => pick(allowed, 0, context, variant));
    expect(new Set(deck)).toEqual(new Set(allowed));
  });

  it('gives liked help two days out of three while no phase is shared', () => {
    const carePreferences = { likesHouseholdHelp: true } as never;
    const context = { ...nothing, carePreferences };
    const chosen = days(12, general, context).map((tip) => carePreferenceScore(tip, carePreferences) > 0);
    expect(chosen).toEqual(Array.from({ length: 12 }, (_, day) => day % 3 !== 2));
  });

  it('treats helpful feedback like a preference', () => {
    const helpful = { ...builtIn(5), feedback: [{ helpful: true, dismissed: false }] } as unknown as SelectableTip;
    const chosen = days(3, [helpful, builtIn(6)]);
    expect(chosen).toEqual([helpful, helpful, builtIn(6)]);
  });

  it('alternates categories as long as there is a choice', () => {
    const balanced = [TipCategory.COMFORT, TipCategory.SPACE, TipCategory.PRACTICAL_HELP].flatMap(
      (category) =>
        Array.from({ length: 4 }, (_, index) => ({ ...builtIn(5), id: `${category}-${index}`, category })),
    );
    const deck = balanced.map((_, variant) => pick(balanced, 0, nothing, variant).category);
    for (let index = 1; index < deck.length; index++) expect(deck[index]).not.toBe(deck[index - 1]);
  });

  it('reveals nothing about tips that were ruled out', () => {
    const withHidden = builtIns.map((tip) =>
      general.includes(tip) ? tip : ({ ...tip, feedback: [{ helpful: true }] } as unknown as SelectableTip),
    );
    const allowed = eligibleTips(withHidden, sharing(), nothing);
    for (let variant = 0; variant <= 100; variant++) {
      expect(pick(allowed, 0, nothing, variant).id).toBe(pick(general, 0, nothing, variant).id);
    }
  });
});

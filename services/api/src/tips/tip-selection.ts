import { createHash } from 'node:crypto';
import { TipCategory } from '@prisma/client';
import { carePreferenceScore, SelectableTip, TipSelectionContext } from './tip-filter.js';

/**
 * Picks one tip per person and day. `variant` walks through everything else
 * that is allowed today without changing any feedback.
 *
 * The caller has to apply `eligibleTips` first. Ordering never grants access.
 */
export function selectPartnerTip(
  candidates: SelectableTip[],
  userId: string,
  date: string,
  context: TipSelectionContext,
  variant = 0,
): SelectableTip | undefined {
  if (!candidates.length) return undefined;
  const day = Math.floor(Date.parse(`${date}T00:00:00Z`) / 86_400_000);
  if (!Number.isFinite(day)) throw new Error('Invalid tip date');

  const deck = [...new Set(tipDeck(shuffledFor(userId, candidates), day, context))];
  return deck[variant % deck.length];
}

/**
 * Wishes the tracker wrote come first, then help with a symptom shared for
 * today. After that a phase or a liked kind of help gets two days out of three
 * and a general idea the third, so that not every tip is about the cycle.
 */
function tipDeck(
  tips: SelectableTip[],
  day: number,
  context: TipSelectionContext,
): SelectableTip[] {
  const wishes = tips.filter((tip) => tip.category === TipCategory.USER_DEFINED);
  const builtIn = tips.filter((tip) => tip.category !== TipCategory.USER_DEFINED);
  const forSymptom = builtIn.filter((tip) => tip.applicableSymptoms.length > 0);
  const others = builtIn.filter((tip) => tip.applicableSymptoms.length === 0);
  const forPhase = spreadCategories(others.filter((tip) => tip.applicablePhase));
  const anytime = others.filter((tip) => !tip.applicablePhase);
  const liked = spreadCategories(anytime.filter((tip) => isLiked(tip, context)));
  const general = spreadCategories(anytime.filter((tip) => !isLiked(tip, context)));

  // A broad preference such as household help must not displace the phase.
  const relevant = forPhase.length ? forPhase : liked;
  const thirdDay = positiveModulo(day, 3) === 2;
  const round = Math.floor(day / 3);
  const daily =
    relevant.length && general.length
      ? thirdDay
        ? rotate(general, round)
        : rotate(relevant, round * 2 + positiveModulo(day, 3))
      : rotate(relevant.length ? relevant : general, day);

  // A symptom that lasts for weeks and has a single tip should not show it
  // every morning.
  const symptomWaits = forSymptom.length === 1 && thirdDay;

  return [
    ...rotate(wishes, day),
    ...(symptomWaits ? daily.slice(0, 1) : []),
    ...rotate(spreadCategories(forSymptom), day),
    ...daily,
    ...rotate(forPhase, day),
    ...rotate(liked, day),
    ...rotate(general, day),
  ];
}

function isLiked(tip: SelectableTip, context: TipSelectionContext): boolean {
  return (
    carePreferenceScore(tip, context.carePreferences) > 0 ||
    tip.feedback.some((feedback) => feedback.helpful === true)
  );
}

/** A stable order per person. It only provides variety and protects nothing. */
function shuffledFor(userId: string, tips: SelectableTip[]): SelectableTip[] {
  const key = (tip: SelectableTip) =>
    createHash('sha256').update(`${userId}:${tip.id}:tip-deck-v3`).digest('hex');
  return tips
    .map((tip) => ({ tip, key: key(tip) }))
    .sort((a, b) => a.key.localeCompare(b.key) || a.tip.id.localeCompare(b.tip.id))
    .map(({ tip }) => tip);
}

/**
 * Alternates categories inside a pool. It repeats one only when nothing else
 * is left, and it never looks at tips that were ruled out before.
 */
function spreadCategories(tips: SelectableTip[]): SelectableTip[] {
  const waiting = new Map<TipCategory, SelectableTip[]>();
  for (const tip of tips) {
    waiting.set(tip.category, [...(waiting.get(tip.category) ?? []), tip]);
  }
  const result: SelectableTip[] = [];
  let previous: TipCategory | undefined;
  while (result.length < tips.length) {
    const left = [...waiting.entries()].filter(([, group]) => group.length > 0);
    const different = left.filter(([category]) => category !== previous);
    const [category, group] = (different.length ? different : left).sort(
      (a, b) => b[1].length - a[1].length,
    )[0]!;
    result.push(group.shift()!);
    previous = category;
  }
  return result;
}

function rotate<T>(pool: T[], offset: number): T[] {
  if (!pool.length) return pool;
  const start = positiveModulo(offset, pool.length);
  return [...pool.slice(start), ...pool.slice(0, start)];
}

function positiveModulo(value: number, divisor: number): number {
  return ((value % divisor) + divisor) % divisor;
}

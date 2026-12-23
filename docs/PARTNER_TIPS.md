# Partner tips: selection and privacy rules

The partner sees one tip per day and can ask for others. The server chooses it
from fixed texts and from the wishes the tracking person wrote. It never
generates text, and what it may take into account depends on the sharing
switches. The standards for the texts and their sources are in
[TIP_QUALITY.md](TIP_QUALITY.md).

## Where things are

| File in `services/api/src/tips/` | Content |
|---|---|
| `catalog/period.ts`, `premenstrual.ts`, `cycle.ts`, `symptoms.ts`, `everyday.ts` | The tips as records with German and English text |
| `catalog/sources.ts` | Pages and studies behind the facts, one link per language |
| `catalog/index.ts` | All tips in order, and the numbers that were retired |
| `tip-catalog.ts` | Turns the records into database rows and finds the source of a stored tip |
| `tip-filter.ts` | Decides what may be shown at all |
| `tip-selection.ts` | Decides the order of what is left |

`docs/partner-tips.seed.json` is a generated snapshot for reading, not a
database seed. After building the API, `npm run tips:write` refreshes it and
`npm run tips:check` compares it.

A record holds a permanent `number`, a `category`, the two texts and, where they
apply, a `phase`, one or more `symptoms`, the kinds of help it `offers` and a
`source`. The number becomes the UUID of the row, so ratings and dismissals
survive a new wording. A number is never used twice. A tip that is dropped moves
to `RETIRED_TIP_NUMBERS`, and the server switches its row off.

The server writes the catalog into the database when it is asked for a tip for the
first time after a start. It adds what is missing and updates texts. It does not touch
wishes, and it does not switch on a tip an administrator has disabled.

## What may be shown

`eligibleTips` applies these rules in this order. Whatever fails one of them is
treated as if it did not exist: it is not mentioned, not counted and does not
influence the order of the rest.

1. The membership comes from the session. A relationship or owner ID sent by a
   client grants nothing.
2. Nothing is shown while tips are switched off or sharing is paused.
3. Disabled tips, disabled categories and tips this person has dismissed are out.
4. On a private day everything that uses health data is out, including wishes
   that depend on a phase, a symptom or a sharing switch.
5. Every switch in `requiredSharedFields` has to be on. An unknown name counts
   as off.
6. A phase needs its switch: the period `sharePeriodDates` or `sharePhase`, the
   days before `sharePrediction` or `sharePhase`, the fertile window
   `shareFertileWindow`, the two halves of the cycle `sharePhase`. Naming a phase
   in a wish does not grant access to it.
7. A symptom needs `shareSymptoms` and `allowSymptomBasedTips`. It is compared
   only with the symptoms shared for today.
8. A built-in tip is out if what it offers appears in the tracking person’s list
   of unhelpful things. The comparison looks for the words in the call to action
   and in the names of the offer. It does not understand other synonyms or
   negations. A wish is never filtered this way: “No massage today” counts even
   if massages are on that list.

## Which one comes first

1. Wishes of the tracking person, taking turns by day.
2. Help with a symptom shared for today. If only one tip fits, it pauses every
   third day, so a symptom that lasts for weeks does not bring the same card
   every morning.
3. On two of three days a tip for the current phase. If no phase is shared, help
   the tracking person likes or this partner has rated as helpful.
4. On the third day a general idea, so that not everything is about the cycle.
5. Everything else that is allowed.

Within a group the categories alternate as long as there is a choice. The order
of the tips differs per person (SHA-256 over the account and the tip) and moves
on with the date. It provides variety and protects nothing: permission is
decided before. `variant=0..100` walks through the rest of the deck without
changing any feedback. Changed switches, wishes or ratings can change the order.

A care preference that is off means unknown, not unwanted. `dislikesUnsolicitedAdvice`
is still accepted by the API for older apps and has no effect.

## Privacy

- Notes, pain, mood, flow, energy and sleep never select a tip, even while they
  are shared. A wish may require one of those switches. That is a permission, not
  an evaluation of the value.
- The answer contains the text in the account’s language, the source and a rough
  reason: a wish, a preference, a shared symptom, shared context or a general
  idea. It does not name the symptom, and the phase only for a tip that builds on a
  shared one. It says nothing about what was left out.
- Texts contain no placeholders. No name, value, symptom or note is ever inserted.
- A source belongs to a built-in tip only. A wish never gets one, even if its ID
  collides with a built-in tip. Both apps open a source only if it is an https
  link to a host on their own list, and show it as plain text otherwise.
- Every request checks the switches again, so a change applies from the next
  request. A phone that is offline keeps what it has already received, and nobody
  can take back a screenshot.
- Logs may record that a tip was delivered, dismissed or rated, never why it was
  eligible.

## Wishes

`USER_DEFINED` is reserved for text the tracking person writes. It is plain text,
limited in length, visible only inside the relationship and never becomes part of
the catalog. Android can create wishes and switch them off, the API can also
change them. The app stores the same words in both language slots. It does not
translate.

## Tests

`tip-catalog.spec.ts` covers identities, sharing gates, wording and sources,
`tip-filter.spec.ts` permissions and preferences, `tip-selection.spec.ts` the
order, and `tips.service.spec.ts` seeding, languages and answers.
`core-flow.e2e-spec.ts` runs tips, wishes and feedback against PostgreSQL. When a
rule above changes, its test changes with it.

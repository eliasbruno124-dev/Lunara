import { CyclePhase, PreferredLanguage, TipCategory } from '@prisma/client';
import { PREDEFINED_SYMPTOMS } from '../symptoms/symptom-catalog.js';
import { BUILT_IN_TIPS, BuiltInTip, RETIRED_TIP_NUMBERS, TIP_SOURCES } from './catalog/index.js';
import { builtInTip, RETIRED_TIP_IDS, TIP_CATALOG, tipSource } from './tip-catalog.js';

const LOCALES = ['de', 'en'] as const;
const byNumber = new Map(BUILT_IN_TIPS.map((tip) => [tip.number, tip]));
const tip = (number: number) => byNumber.get(number)!;
const stored = (number: number) => ({
  id: `10000000-0000-4000-8000-${String(number).padStart(12, '0')}`,
  category: tip(number).category,
  householdId: null,
  createdByUserId: null,
});
const describeTip = (entry: BuiltInTip) => `${entry.number} ${entry.de.title}`;

/** Every sentence a partner can read, with the tip it belongs to. */
const texts = BUILT_IN_TIPS.flatMap((entry) =>
  LOCALES.flatMap((locale) =>
    (['title', 'body', 'action'] as const).map((part) => ({
      name: `${entry.number} ${locale} ${part}`,
      locale,
      part,
      text: entry[locale][part],
    })),
  ),
);
const offending = (pattern: RegExp, only?: 'de' | 'en') =>
  texts
    .filter(({ locale, text }) => (!only || locale === only) && pattern.test(text))
    .map(({ name, text }) => `${name}: ${text}`);

describe('identity of the built-in tips', () => {
  it('never loses, renumbers or reuses a tip that people may have rated', () => {
    const active = BUILT_IN_TIPS.map(({ number }) => number);
    expect(new Set(active).size).toBe(active.length);
    expect(active.filter((number) => RETIRED_TIP_NUMBERS.includes(number))).toEqual([]);
    const upTo = Math.max(...active);
    const known = [...active, ...RETIRED_TIP_NUMBERS].sort((a, b) => a - b);
    expect(known).toEqual(Array.from({ length: upTo }, (_, index) => index + 1));
  });

  it('stores stable UUIDs', () => {
    expect(TIP_CATALOG).toHaveLength(99);
    expect(RETIRED_TIP_IDS).toHaveLength(23);
    for (const { id } of TIP_CATALOG) {
      expect(id).toMatch(/^10000000-0000-4000-8000-0{9}\d{3}$/);
      expect(RETIRED_TIP_IDS).not.toContain(id);
    }
    expect(RETIRED_TIP_IDS[0]).toBe('10000000-0000-4000-8000-000000000001');
  });

  it('finds the record behind a stored tip, but never behind something a person wrote', () => {
    expect(builtInTip(stored(122))).toBe(tip(122));
    expect(builtInTip({ ...stored(11), id: RETIRED_TIP_IDS[0]! })).toBeNull();
    expect(builtInTip({ ...stored(11), id: 'unknown' })).toBeNull();
    for (const { number } of BUILT_IN_TIPS) {
      expect(builtInTip({ ...stored(number), category: TipCategory.USER_DEFINED })).toBeNull();
      expect(builtInTip({ ...stored(number), createdByUserId: 'tracker' })).toBeNull();
      expect(builtInTip({ ...stored(number), householdId: 'relationship' })).toBeNull();
    }
  });
});

describe('sharing gates of the built-in tips', () => {
  it('covers every phase and every symptom that can be shared', () => {
    for (const phase of Object.values(CyclePhase).filter((value) => value !== CyclePhase.UNKNOWN)) {
      expect(BUILT_IN_TIPS.filter((entry) => entry.phase === phase).length).toBeGreaterThanOrEqual(4);
    }
    for (const { key } of PREDEFINED_SYMPTOMS) {
      expect(BUILT_IN_TIPS.some((entry) => entry.symptoms?.includes(key))).toBe(true);
    }
    expect(BUILT_IN_TIPS.filter((entry) => !entry.phase && !entry.symptoms).length).toBeGreaterThan(30);
  });

  it('requires the switch that belongs to the data a tip relies on', () => {
    for (const entry of TIP_CATALOG) {
      if (entry.applicableSymptoms.length) {
        expect(entry.requiredSharedFields).toEqual(['shareSymptoms']);
        expect(entry.applicablePhase).toBeNull();
      } else if (entry.applicablePhase === CyclePhase.OVULATION_ESTIMATE) {
        expect(entry.requiredSharedFields).toEqual(['shareFertileWindow']);
      } else if (
        entry.applicablePhase === CyclePhase.FOLLICULAR_ESTIMATE ||
        entry.applicablePhase === CyclePhase.LUTEAL_ESTIMATE
      ) {
        expect(entry.requiredSharedFields).toEqual(['sharePhase']);
      } else {
        // Either of two switches allows these phases. tip-filter.ts checks them.
        expect(entry.requiredSharedFields).toEqual([]);
      }
    }
  });

  it('files period and premenstrual tips where the tracker can switch them off', () => {
    for (const entry of BUILT_IN_TIPS) {
      expect(entry.category === TipCategory.PERIOD_DAYS).toBe(entry.phase === CyclePhase.MENSTRUATION);
      expect(entry.category === TipCategory.PREMENSTRUAL_ESTIMATE).toBe(
        entry.phase === CyclePhase.PREMENSTRUAL_ESTIMATE,
      );
      expect(entry.category).not.toBe(TipCategory.USER_DEFINED);
    }
  });

  it('recognises a symptom by its key and by its label in both languages', () => {
    const cramps = TIP_CATALOG.find(({ id }) => id === stored(60).id)!;
    expect(cramps.applicableSymptoms).toEqual(['CRAMPS', 'Krämpfe', 'Cramps']);
    const stress = TIP_CATALOG.find(({ id }) => id === stored(64).id)!;
    expect(stress.applicableSymptoms).toEqual(['STRESS', 'Stress']);
  });
});

const FILLER = {
  de: /\b(entscheidend|maßgeblich|vielfältig|ganzheitlich|nahtlos|wertvoll|liebevoll|achtsam|behutsam|einfühlsam|wohltuend|Wohlbefinden|darüber hinaus|zudem|nicht nur|gemeinsam stark|Studien zeigen|Experten)/iu,
  en: /\b(crucial|essential|vital|seamless|holistic|foster|enhance|delve|cherish|nurture|mindful|meaningful|journey|not only|moreover|furthermore|studies show|experts say)/iu,
};
const EMPTY_APPEAL = {
  de: /^(sei (einfach )?da|frag (doch )?(mal )?(nach)?,? ?was (hilft|guttut|los ist)|zeig (deine )?liebe)\b/iu,
  en: /^(be there|be kind|ask what (helps|would help|they need)|show (your )?love)\b/iu,
};

// These rules catch slips. Whether a tip is useful still takes a reader, see
// docs/TIP_QUALITY.md.
describe('wording of the built-in tips', () => {
  it('fits the card and the database columns', () => {
    const limits = { title: 80, body: 360, action: 240 };
    expect(texts.filter(({ part, text }) => text.length > limits[part]).map(({ name }) => name)).toEqual([]);
    expect(texts.filter(({ text }) => text.length < 4 || text !== text.trim())).toEqual([]);
  });

  it('says nothing twice', () => {
    for (const locale of LOCALES) {
      for (const part of ['title', 'body', 'action'] as const) {
        const all = BUILT_IN_TIPS.map((entry) => entry[locale][part]);
        expect(new Set(all).size).toBe(all.length);
      }
    }
  });

  it('uses proper quotation marks and no dashes, ellipses or exclamation marks', () => {
    expect(offending(/["'`´]|\.\.\.|…|[–—]|!| {2}/u)).toEqual([]);
    for (const { name, locale, text } of texts) {
      const [open, close] = locale === 'de' ? ['„', '“'] : ['“', '”'];
      const count = (mark: string) => text.split(mark).length - 1;
      expect(`${name} ${count(open)}`).toBe(`${name} ${count(close)}`);
    }
  });

  it('avoids filler, advertising and appeals nobody can act on', () => {
    expect(offending(FILLER.de, 'de')).toEqual([]);
    expect(offending(FILLER.en, 'en')).toEqual([]);
    expect(offending(EMPTY_APPEAL.de, 'de')).toEqual([]);
    expect(offending(EMPTY_APPEAL.en, 'en')).toEqual([]);
  });

  it('would notice the phrases it looks for', () => {
    for (const text of ['Achtsam miteinander umgehen.', 'Das ist nicht nur hilfreich.']) {
      expect(text).toMatch(FILLER.de);
    }
    for (const text of ['A meaningful moment.', 'Studies show that it helps.']) {
      expect(text).toMatch(FILLER.en);
    }
    for (const text of ['Sei einfach da.', 'Frag nach, was guttut.', 'Zeig Liebe.']) {
      expect(text).toMatch(EMPTY_APPEAL.de);
    }
    for (const text of ['Be there for them.', 'Ask what would help.', 'Show your love.']) {
      expect(text).toMatch(EMPTY_APPEAL.en);
    }
  });

  it('makes no assumption about who tracks and who reads', () => {
    expect(offending(/\bdeine?[rmn]? (Partner|Partnerin|Freund|Freundin|Frau|Mann)\b/u, 'de')).toEqual([]);
    expect(offending(/\byour (girlfriend|boyfriend|wife|husband)\b/iu, 'en')).toEqual([]);
  });

  it('recommends no medication and never explains behaviour with the cycle', () => {
    expect(offending(/ibuprofen|paracetamol|acetaminophen|aspirin|naproxen/iu)).toEqual([]);
    expect(offending(/(wegen|liegt an) (der |den |ihren )?(Hormone|Phase)/iu, 'de')).toEqual([]);
    expect(offending(/because of (the |their )?(hormones|phase)/iu, 'en')).toEqual([]);
    expect(offending(/garantiert|klinisch|guaranteed|clinically/iu)).toEqual([]);
  });

  it('backs every figure with a source', () => {
    const figure = /\d|Prozent|percent/u;
    const unsourced = BUILT_IN_TIPS.filter(
      (entry) =>
        !entry.source &&
        LOCALES.some((locale) => figure.test(`${entry[locale].title} ${entry[locale].body}`)),
    );
    expect(unsourced.map(describeTip)).toEqual([]);
  });

  it('keeps heat safe and leaves the decision to the person who uses it', () => {
    for (const number of [11, 60, 98]) {
      expect(`${tip(number).de.body} ${tip(number).de.action}`).toMatch(/Tuch/u);
      expect(`${tip(number).en.body} ${tip(number).en.action}`).toMatch(/cloth/u);
    }
    expect(tip(60).de.action).toMatch(/Wenn ja: .*Temperatur selbst prüfen/u);
    expect(tip(60).en.action).toMatch(/If yes: .*check the temperature themselves/u);
    expect(tip(98).de.action).toContain('Ob es zu heiß ist, spürt nur, wer es am Rücken hat.');
  });

  it('states the limits of the fertile window', () => {
    expect(tip(57).de.body).toContain('bestätigt keinen Eisprung');
    expect(tip(57).en.body).toContain('does not confirm ovulation');
    expect(tip(58).de.body).toContain('Lunara ist keine Verhütungsmethode');
    expect(tip(58).en.body).toContain('Lunara is not a contraceptive method');
  });
});

describe('sources of the built-in tips', () => {
  const hosts = new Set([
    'blogs.extension.iastate.edu',
    'cbtrust.org.uk',
    'dash.harvard.edu',
    'doi.org',
    'pmc.ncbi.nlm.nih.gov',
    'pubmed.ncbi.nlm.nih.gov',
    'www.aponet.de',
    'www.ccw.org.uk',
    'www.familienplanung.de',
    'www.gesundheit.gv.at',
    'www.gesundheitsinformation.de',
    'www.informedhealth.org',
    'www.nhs.uk',
    'www.verbraucherzentrale.de',
    'www.vzhh.de',
  ]);

  it('links only to fixed pages both apps are willing to open', () => {
    for (const source of Object.values(TIP_SOURCES)) {
      for (const locale of LOCALES) {
        const url = new URL(source[locale].url);
        expect(url.protocol).toBe('https:');
        expect(hosts).toContain(url.host);
        expect(url.username + url.password + url.hash).toBe('');
        expect(source[locale].title.length).toBeGreaterThan(5);
      }
      // German readers learn from the title that a page is in English.
      expect(source.de.title.endsWith('(englisch)')).toBe(source.de.url === source.en.url);
    }
  });

  it('has no source without a tip', () => {
    const used = new Set(BUILT_IN_TIPS.map(({ source }) => source));
    expect(Object.keys(TIP_SOURCES).filter((key) => !used.has(key as never))).toEqual([]);
  });

  it('follows the language of the account and stays away from wishes', () => {
    expect(tipSource(stored(33), PreferredLanguage.DE)?.url).toBe(
      'https://www.gesundheitsinformation.de/regelschmerzen.html',
    );
    expect(tipSource(stored(33), PreferredLanguage.EN)?.url).toBe(
      'https://www.informedhealth.org/period-pain.html',
    );
    expect(tipSource(stored(5), PreferredLanguage.DE)).toBeNull();
    expect(tipSource({ ...stored(33), createdByUserId: 'tracker' }, PreferredLanguage.DE)).toBeNull();
  });
});

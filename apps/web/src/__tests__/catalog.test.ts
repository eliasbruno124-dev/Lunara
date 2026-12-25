import { globSync, readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { translate } from '../i18n';
import { de } from '../i18n/de';
import { en } from '../i18n/en';

const keys = Object.keys(en) as Array<keyof typeof en>;
const catalogs = { de, en } as const;
const placeholders = (text: string) => [...new Set(text.match(/\{\w+\}/gu) ?? [])].sort();

describe('the text catalogs', () => {
  it('match each other text by text', () => {
    expect(Object.keys(de)).toEqual(keys);
    for (const key of keys) expect({ key, uses: placeholders(de[key]) }).toEqual({ key, uses: placeholders(en[key]) });
  });

  it('have a singular for every plural', () => {
    for (const key of keys.filter((name) => name.endsWith('_other'))) expect(keys).toContain(key.replace(/_other$/u, '_one'));
    expect(translate('de', 'inDays', { count: 1 })).toBe('Morgen.');
    expect(translate('de', 'inDays', { count: 3 })).toBe('In 3 Tagen.');
  });

  it('contain nothing that no screen shows', () => {
    const source = globSync('src/**/*.{ts,tsx}', { exclude: ['src/__tests__/**', 'src/i18n/{de,en}.ts'] })
      .map((file) => readFileSync(file, 'utf8')).join('\n');
    const shown = (name: string) => source.includes(`'${name}'`) || source.includes(`\`${name.split('_')[0]}_\${`);
    expect(keys.map((key) => key.replace(/_(?:one|other)$/u, '')).filter((name) => !shown(name))).toEqual([]);
  });
});

describe.each(['de', 'en'] as const)('the writing in %s', (language) => {
  const texts = keys.map((key) => [key, catalogs[language][key]] as const);

  it('is typeset properly', () => {
    const quotes = language === 'de' ? /["“](?![^„]*$)|'/u : /["„']/u;
    for (const [key, text] of texts) {
      expect({ key, wrong: /\.{3}|\s{2}|^\s|\s$/u.test(text) || quotes.test(text.replaceAll(/„[^“]*“/gu, '')) }).toEqual({ key, wrong: false });
    }
  });

  it('stays calm: no exclamation marks and no dashes between half sentences', () => {
    for (const [key, text] of texts) expect({ key, wrong: /!|\s[-–—]\s/u.test(text) }).toEqual({ key, wrong: false });
  });

  it('marks every estimate as one', () => {
    const word = language === 'de' ? /[Ss]chätz/u : /[Ee]stimate/u;
    for (const key of ['dayExpected', 'estimateLabel', 'dayFertile', 'legendExpected', 'legendFertile', 'phaseFollicular', 'phaseOvulation', 'phaseLuteal', 'phasePremenstrual', 'fertilityLimits'] as const) {
      expect(catalogs[language][key]).toMatch(word);
    }
    expect(catalogs[language].fertilityLimits).toMatch(language === 'de' ? /Verhütung/u : /contraception/u);
  });
});

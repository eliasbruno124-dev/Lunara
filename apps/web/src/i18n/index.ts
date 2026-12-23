import type { Language } from '../types';
import { de } from './de';
import { en } from './en';

type CatalogKey = keyof typeof en;

/** Texts with a singular and a plural are addressed without their suffix. */
export type MessageKey = CatalogKey extends infer Key
  ? Key extends `${infer Base}_one` | `${infer Base}_other` ? Base : Key
  : never;

export type MessageValues = Record<string, string | number>;

const catalogs: Record<Language, Record<CatalogKey, string>> = { de, en };
const plurals: Record<Language, Intl.PluralRules> = {
  de: new Intl.PluralRules('de'),
  en: new Intl.PluralRules('en'),
};

function template(language: Language, key: MessageKey, values: MessageValues): string {
  const catalog = catalogs[language] as Record<string, string | undefined>;
  const plural = typeof values.count === 'number' && plurals[language].select(values.count) === 'one' ? 'one' : 'other';
  const text = catalog[key] ?? catalog[`${key}_${plural}`];
  if (text === undefined) throw new Error(`Missing text: ${key}`);
  return text;
}

export function translate(language: Language, key: MessageKey, values: MessageValues = {}): string {
  return template(language, key, values).replaceAll(/\{(\w+)\}/gu, (placeholder, name: string) =>
    values[name] === undefined ? placeholder : String(values[name]));
}

import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { de } from '../i18n/de';
import { en } from '../i18n/en';
import { SYMPTOMS } from '../i18n/symptoms';

const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');
const app = '../../../android/app/src/main';
const kotlin = (path: string) => read(`${app}/java/de/lunara/app/${path}`);

/** `cycle_day` there is `cycleDay` here. */
const camelCase = (name: string) => name.replaceAll(/_([a-z\d])/gu, (_, letter: string) => letter.toUpperCase());
const withoutPlaceholders = (text: string) => text.replaceAll(/\{\w+\}|%\d\$[sd]/gu, '…');

function androidTexts(folder: string): Map<string, string> {
  const xml = read(`${app}/res/${folder}/strings.xml`);
  const plain = (text: string) => text.replaceAll('&amp;', '&').replaceAll('&lt;', '<').replaceAll('&gt;', '>')
    .replaceAll(/\\u([\da-f]{4})/giu, (_, code: string) => String.fromCharCode(parseInt(code, 16)))
    .replaceAll(/\\(['"])/gu, '$1');
  const texts = [...xml.matchAll(/<string name="(\w+)"[^>]*>([^<]*)<\/string>/gu)].map(([, name, text]) => [camelCase(name!), plain(text!)] as const);
  const plurals = [...xml.matchAll(/<plurals name="(\w+)">(.*?)<\/plurals>/gsu)].flatMap(([, name, items]) =>
    [...items!.matchAll(/<item quantity="(\w+)">([^<]*)<\/item>/gu)].map(([, count, text]) => [`${camelCase(name!)}_${count}`, plain(text!)] as const));
  return new Map([...texts, ...plurals]);
}

describe('the Android app and the web app', () => {
  it.each([['de', de, 'values'], ['en', en, 'values-en']] as const)('use the same words for the same thing (%s)', (_, catalog, folder) => {
    const android = androidTexts(folder);
    const shared = Object.entries(catalog).filter(([key]) => android.has(key));
    expect(shared.length).toBeGreaterThan(300);
    for (const [key, text] of shared) {
      expect({ key, text: withoutPlaceholders(text) }).toEqual({ key, text: withoutPlaceholders(android.get(key)!) });
    }
  });

  it('have the same colours', () => {
    const palettes = kotlin('ui/theme/LunaraColors.kt').split(/internal val \w+Colors = /u).slice(1)
      .map((palette) => [...palette.matchAll(/(\w+) = Color\(0xFF([\dA-F]{6})\)/gu)].map(([, name, value]) => [name!, value!.toLowerCase()] as const));
    const [light, dark] = palettes as [typeof palettes[number], typeof palettes[number]];
    const tokens = read('../styles/tokens.css');
    expect(light.length).toBeGreaterThan(10);
    for (const [index, [name, value]] of light.entries()) {
      const token = name.replaceAll(/[A-Z]/gu, (letter) => `-${letter.toLowerCase()}`);
      expect(tokens).toContain(`--${token}: light-dark(#${value}, #${dark[index]![1]});`);
    }
  });

  it('offer the same symptoms', () => {
    const android = [...kotlin('ui/today/DayLog.kt').matchAll(/([A-Z_]+)\("([^"]+)", "([^"]+)"\)/gu)].map(([, key, german, english]) => ({ key, de: german, en: english }));
    expect(android).toEqual(SYMPTOMS);
  });

  it('open the same sources of tips', () => {
    const hosts = (source: string) => source.match(/TRUSTED_HOSTS = [^)]+\)/u)![0].match(/[\w.-]+\.[a-z]+(?=['"])/gu);
    expect(hosts(kotlin('ui/today/TipSource.kt'))).toEqual(hosts(read('../tip-source.ts')));
  });
});

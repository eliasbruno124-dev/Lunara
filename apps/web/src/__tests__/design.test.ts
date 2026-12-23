import { globSync, readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';

const read = (path: string) => readFileSync(new URL(path, import.meta.url), 'utf8');
const tokens = read('../styles/tokens.css');
const styles = globSync('src/styles/*.css').map((file) => readFileSync(file, 'utf8')).join('\n');

type Scheme = 'light' | 'dark';
type Color = [red: number, green: number, blue: number];

const values = new Map([...tokens.matchAll(/--([\w-]+): light-dark\(#([\da-f]{6}), #([\da-f]{6})\);/gu)]
  .map(([, name, light, dark]) => [name!, { light: light!, dark: dark! }]));

function color(name: string, scheme: Scheme): Color {
  const value = values.get(name)![scheme];
  return [0, 2, 4].map((offset) => parseInt(value.slice(offset, offset + 2), 16)) as Color;
}

/** What remains of a colour that is drawn with less than full strength. */
function mixed(front: Color, share: number, back: Color): Color {
  return front.map((channel, index) => channel * share + back[index]! * (1 - share)) as Color;
}

function luminance(channels: Color): number {
  const [red, green, blue] = channels.map((channel) => {
    const value = channel / 255;
    return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4;
  }) as Color;
  return red * 0.2126 + green * 0.7152 + blue * 0.0722;
}

function contrast(first: Color, second: Color): number {
  const [light, dark] = [luminance(first), luminance(second)].sort((left, right) => right - left) as [number, number];
  return (light + 0.05) / (dark + 0.05);
}

describe.each(['light', 'dark'] as const)('colours in the %s scheme', (scheme) => {
  it.each([
    ['ink', 'paper'], ['ink', 'raised'], ['ink', 'well'], ['ink-soft', 'paper'], ['ink-soft', 'raised'], ['ink-soft', 'well'], ['ink-faint', 'paper'],
    ['on-ink', 'ink'], ['on-ink', 'ink-hover'], ['on-period', 'period'], ['ink', 'period-soft'], ['alert', 'paper'], ['alert', 'raised'], ['alert', 'alert-well'],
  ])('keep %s on %s readable', (text, surface) => {
    expect(contrast(color(text, scheme), color(surface, scheme))).toBeGreaterThanOrEqual(4.5);
  });

  it('keep marks and the borders of controls visible', () => {
    const paper = color('paper', scheme);
    for (const name of ['period', 'fertile', 'edge']) expect(contrast(color(name, scheme), paper)).toBeGreaterThanOrEqual(3);
    // The rim of a fertile day is drawn at 70 per cent.
    expect(contrast(mixed(color('fertile', scheme), 0.7, paper), paper)).toBeGreaterThanOrEqual(3);
  });
});

describe('the style sheets', () => {
  it('load nothing from other servers', () => {
    expect(styles).not.toMatch(/https?:|url\(/u);
    expect(styles.match(/@import '[^']+'/gu)!.filter((line) => !/'(?:\.\/|@fontsource-variable\/)/u.test(line))).toEqual([]);
  });

  it('take every colour from the tokens', () => {
    const outside = styles.replace(tokens, '').replaceAll(/::backdrop \{[^}]*\}/gu, '');
    expect(outside).not.toMatch(/#[\da-f]{3,8}\b|\brgba?\(|\bhsla?\(/iu);
    const used = new Set([...outside.matchAll(/var\(--([\w-]+)/gu)].map(([, name]) => name!));
    const defined = new Set([...styles.matchAll(/--([\w-]+):/gu)].map(([, name]) => name!));
    const fromScripts = ['column'];
    expect([...used].filter((name) => !defined.has(name) && !fromScripts.includes(name))).toEqual([]);
  });

  it('only move things for people who have not asked for less motion', () => {
    for (const [index] of [...styles.matchAll(/animation:/gu)].map((match) => [match.index] as const)) {
      expect(styles.slice(0, index).lastIndexOf('(prefers-reduced-motion: no-preference)')).toBeGreaterThan(-1);
    }
    expect(tokens).toMatch(/prefers-reduced-motion: reduce\) \{\s*:root \{\s*--quick: 0ms;/u);
    for (const [transition] of styles.matchAll(/transition: [^;]+;/gu)) expect(transition).toContain('var(--quick)');
  });
});

it('leaves no field to the spell check of the browser, which may send away what somebody types', () => {
  expect(read('../../index.html')).toMatch(/<html [^>]*spellcheck="false"/u);
  for (const file of globSync('src/**/*.tsx')) expect(readFileSync(file, 'utf8')).not.toMatch(/spellcheck/iu);
});

describe('the mark', () => {
  it('has the same shape in the app, on the home screen and in the browser tab', () => {
    const shape = (source: string) => source.match(/M354 367[^"]+/u)?.[0];
    const component = shape(read('../ui/icon.tsx'));
    expect(component).toBeDefined();
    for (const file of ['lunara.svg', 'lunara-maskable.svg']) {
      const icon = read(`../../public/icons/${file}`);
      expect(shape(icon)).toBe(component);
      expect(icon).toContain(`fill="#${values.get('period')!.dark.toUpperCase()}"`);
    }
  });

  it('fits the colours the browser uses around the page', () => {
    const page = read('../../index.html');
    const manifest = JSON.parse(read('../../public/manifest.webmanifest')) as { theme_color: string; background_color: string };
    const { light, dark } = values.get('paper')!;
    expect(page).toContain(`content="#${light.toUpperCase()}" media="(prefers-color-scheme: light)"`);
    expect(page).toContain(`content="#${dark.toUpperCase()}" media="(prefers-color-scheme: dark)"`);
    expect([manifest.theme_color, manifest.background_color]).toEqual([`#${light.toUpperCase()}`, `#${light.toUpperCase()}`]);
  });
});

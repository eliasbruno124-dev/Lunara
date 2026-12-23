import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { SYMPTOMS, symptomLabel } from '../i18n/symptoms';

describe('the common symptoms', () => {
  it('are the ones the server knows', () => {
    const catalog = readFileSync('../../services/api/src/symptoms/symptom-catalog.ts', 'utf8');
    const known = [...catalog.matchAll(/key: '(\w+)', labelDe: '([^']+)', labelEn: '([^']+)'/gu)].map(([, key, de, en]) => ({ key, de, en }));
    expect(SYMPTOMS).toEqual(known);
  });

  it('appear in the language of the person reading', () => {
    expect(symptomLabel('Headache', 'de')).toBe('Kopfschmerzen');
    expect(symptomLabel('rückenschmerzen ', 'en')).toBe('Back pain');
    expect(symptomLabel('BREAST_TENDERNESS', 'de')).toBe('Empfindliche Brust');
  });

  it('leave everything alone that people put into their own words', () => {
    expect(symptomLabel('Zahnweh links oben', 'en')).toBe('Zahnweh links oben');
  });
});

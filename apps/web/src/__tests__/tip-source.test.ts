import { readFileSync } from 'node:fs';
import { describe, expect, it } from 'vitest';
import { tipSourceLink } from '../tip-source';

const NHS = 'https://www.nhs.uk/symptoms/period-pain/';
const link = (url: string) => tipSourceLink({ title: 'Synthetic source', url });

describe('the source of a tip', () => {
  it('opens for everything the server refers to', () => {
    const catalog = readFileSync('../../services/api/src/tips/catalog/sources.ts', 'utf8');
    const urls = [...new Set(catalog.match(/https:[^'\s]+/gu))];
    expect(urls.length).toBeGreaterThan(40);
    expect(urls.filter((url) => link(url) !== url)).toEqual([]);
  });

  it('opens for the pages older servers refer to', () => {
    expect(link('https://womenshealth.gov/menstrual-cycle/your-menstrual-cycle')).not.toBeNull();
  });

  it.each([
    ['an unknown site', 'https://example.com/symptoms/period-pain/'],
    ['a site that only looks known', 'https://www.nhs.uk.example.com/symptoms/period-pain/'],
    ['an unencrypted page', NHS.replace('https:', 'http:')],
    ['a script', 'javascript:alert(1)'],
    ['hidden sign-in details', NHS.replace('www.', 'someone@www.')],
    ['another port', NHS.replace('.uk/', '.uk:8443/')],
    ['a fragment', `${NHS}#note`],
    ['no address at all', ''],
  ])('stays plain text for %s', (_, url) => {
    expect(link(url)).toBeNull();
  });

  it('is missing where a tip has none', () => {
    expect(tipSourceLink(null)).toBeNull();
    expect(tipSourceLink(undefined)).toBeNull();
  });
});

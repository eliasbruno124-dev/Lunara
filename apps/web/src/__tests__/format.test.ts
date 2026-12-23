import { describe, expect, it } from 'vitest';
import { formatDay, formatMoment, formatNumber, formatRange, formatWeekday, weekdayNames } from '../i18n/format';

const today = '2026-12-22';

describe('dates as people say them', () => {
  it('leaves the year out while it is obvious', () => {
    expect(formatDay('2026-12-07', 'de', { today })).toBe('7. Dezember');
    expect(formatDay('2027-01-04', 'en', { today })).toBe('4 January');
    expect(formatDay('2026-03-07', 'de', { today })).toBe('7. März 2026');
    expect(formatDay('2026-11-07', 'de', { today, short: true })).toBe('7. Nov.');
  });

  it('names the month once unless it changes', () => {
    expect(formatRange('2027-01-04', '2027-01-09', 'de', { today })).toBe('4. bis 9. Januar');
    expect(formatRange('2027-01-04', '2027-01-09', 'en', { today })).toBe('4 to 9 January');
    expect(formatRange('2026-12-29', '2027-01-02', 'de', { today })).toBe('29. Dezember bis 2. Januar');
    expect(formatRange('2027-01-04', '2027-01-04', 'de', { today })).toBe('4. Januar');
    expect(formatRange('2025-12-29', '2026-01-02', 'de', { today })).toBe('29. Dezember 2025 bis 2. Januar 2026');
    expect(formatRange('2026-02-27', '2026-03-03', 'en', { today })).toBe('27 February to 3 March 2026');
  });

  it('starts the week on Monday', () => {
    expect(weekdayNames('de').map(({ short }) => short)).toEqual(['Mo', 'Di', 'Mi', 'Do', 'Fr', 'Sa', 'So']);
    expect(weekdayNames('en')[6]).toEqual({ short: 'Su', long: 'Sunday' });
    expect(formatWeekday(today, 'de')).toBe('Dienstag, 22. Dezember');
  });

  it('only names the day of a moment when it was not today', () => {
    const now = new Date(2026, 11, 22, 20, 0);
    expect(formatMoment(new Date(2026, 11, 22, 19, 42).toISOString(), 'de', now)).toBe('19:42');
    expect(formatMoment(new Date(2026, 11, 21, 7, 5).toISOString(), 'de', now)).toBe('21. Dezember, 07:05');
  });

  it('uses the decimal sign of the language', () => {
    expect(formatNumber(28.5, 'de')).toBe('28,5');
    expect(formatNumber(28.5, 'en')).toBe('28.5');
    expect(formatNumber(29, 'de')).toBe('29');
  });
});

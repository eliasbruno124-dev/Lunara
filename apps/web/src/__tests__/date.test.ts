import { describe, expect, it } from 'vitest';
import { addDays, addMonths, calendarCells, daysBetween, isWithin, monthDistance, parseIsoDate } from '../date';

describe('calendar dates', () => {
  it('count days without being shifted by summer time', () => {
    expect(addDays('2026-03-28', 2)).toBe('2026-03-30');
    expect(daysBetween('2026-10-24', '2026-10-26')).toBe(2);
    expect(addDays('2028-02-28', 1)).toBe('2028-02-29');
  });

  it('move from month to month across the turn of the year', () => {
    expect(addMonths('2026-12', 1)).toBe('2027-01');
    expect(addMonths('2026-01', -1)).toBe('2025-12');
    expect(monthDistance('2026-08', '2031-08')).toBe(60);
  });

  it('fill complete weeks that start on Monday', () => {
    const cells = calendarCells('2026-12');
    expect(cells.length % 7).toBe(0);
    expect(cells.findIndex(({ day }) => day === 1)).toBe(1);
    expect(calendarCells('2027-02').filter(({ isoDate }) => isoDate)).toHaveLength(28);
  });

  it('belong to a range including both ends', () => {
    expect(isWithin('2026-09-18', '2026-09-18', '2026-09-21')).toBe(true);
    expect(isWithin('2026-09-21', '2026-09-18', '2026-09-21')).toBe(true);
    expect(isWithin('2026-09-22', '2026-09-18', '2026-09-21')).toBe(false);
    expect(isWithin('2026-09-20', '2026-09-18', null)).toBe(false);
  });

  it('are refused if the day does not exist', () => {
    expect(() => parseIsoDate('2026-02-30')).toThrow();
    expect(() => parseIsoDate('30.02.2026')).toThrow();
  });
});

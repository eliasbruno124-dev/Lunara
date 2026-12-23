import { describe, expect, it } from 'vitest';
import {
  bleedingLengths,
  currentCycleStrip,
  cycleDayOf,
  cycleLengths,
  dayStatusReader,
  recordedCycles,
} from '../cycle/cycle-model';
import type { PeriodEvent, Prediction } from '../types';

const period = (startDate: string, endDate: string | null): PeriodEvent => ({ id: startDate, startDate, endDate });
const history = [
  period('2026-12-07', '2026-12-11'),
  period('2026-11-07', '2026-11-11'),
  period('2026-10-09', '2026-10-14'),
];
const prediction: Prediction = {
  available: true,
  predictedStartFrom: '2027-01-04',
  predictedStartTo: '2027-01-09',
  predictedEndFrom: '2027-01-08',
  predictedEndTo: '2027-01-13',
  fertileWindowFrom: '2026-12-15',
  fertileWindowTo: '2026-12-24',
  fertilityEstimate: true,
};

describe('status of a day', () => {
  it('never invents days after today for a period without an end', () => {
    const open = [Object.freeze(period('2026-09-01', null))];
    const marks = (today: string) => Array.from({ length: 7 }, (_, index) =>
      dayStatusReader(open, null, today)(`2026-09-0${index + 1}`).mark);
    expect(marks('2026-09-03')).toEqual(['recorded', 'recorded', 'recorded', null, null, null, null]);
    expect(marks('2026-09-05')).toEqual(['recorded', 'recorded', 'recorded', 'recorded', 'recorded', null, null]);
    // From day six on the end is an assumption, so only the entered start counts as recorded.
    expect(marks('2026-09-06')).toEqual(['recorded', 'assumed', 'assumed', 'assumed', 'assumed', null, null]);
    expect(open[0]!.endDate).toBeNull();
  });

  it('draws the recorded entry and still reports overlapping estimates', () => {
    const read = dayStatusReader([period('2026-09-10', '2026-09-12')], {
      available: true,
      predictedStartFrom: '2026-09-11', predictedStartTo: '2026-09-14',
      predictedEndFrom: '2026-09-14', predictedEndTo: '2026-09-15',
      fertileWindowFrom: '2026-09-12', fertileWindowTo: '2026-09-16', fertilityEstimate: true,
    }, '2026-09-20');
    expect(read('2026-09-12')).toEqual({ mark: 'recorded', bleeding: 'recorded', expected: true, fertile: true });
    expect(read('2026-09-15')).toMatchObject({ mark: 'expected', fertile: true });
    expect(read('2026-09-16').mark).toBe('fertile');
    expect(read('2026-09-17').mark).toBeNull();
  });

  it('covers the whole possible period across the turn of the year', () => {
    const read = dayStatusReader([], prediction, '2026-12-22');
    expect(['2027-01-03', '2027-01-04', '2027-01-13', '2027-01-14'].map((date) => read(date).expected))
      .toEqual([false, true, true, false]);
  });
});

describe('cycle day', () => {
  it('counts from the first day of bleeding', () => {
    expect(cycleDayOf(history, '2026-12-07')).toBe(1);
    expect(cycleDayOf(history, '2026-12-22')).toBe(16);
    expect(cycleDayOf(history, '2026-12-06')).toBe(30);
  });

  it('stays silent before the first entry and after a gap that is no cycle', () => {
    expect(cycleDayOf(history, '2026-10-08')).toBeNull();
    expect(cycleDayOf(history, '2027-03-06')).toBe(90);
    expect(cycleDayOf(history, '2027-03-07')).toBeNull();
    expect(cycleDayOf([], '2026-12-22')).toBeNull();
  });
});

describe('strip of the current cycle', () => {
  const expectedStart = { from: '2027-01-04', to: '2027-01-09' };

  it('runs from the first day to the end of the expected start', () => {
    const strip = currentCycleStrip(history, prediction, '2026-12-22', expectedStart)!;
    expect(strip).toHaveLength(34);
    expect(strip[0]).toEqual({ date: '2026-12-07', cycleDay: 1, mark: 'recorded', position: 'past' });
    expect(strip.filter((day) => day.mark === 'recorded')).toHaveLength(5);
    expect(strip.filter((day) => day.mark === 'fertile')).toHaveLength(10);
    expect(strip.filter((day) => day.mark === 'expected').map((day) => day.date).at(0)).toBe('2027-01-04');
    expect(strip.filter((day) => day.mark === 'expected')).toHaveLength(6);
    expect(strip.find((day) => day.position === 'today')).toMatchObject({ date: '2026-12-22', cycleDay: 16 });
  });

  it('ends today without an estimate and once the expected start has passed', () => {
    expect(currentCycleStrip(history, null, '2026-12-22', null)).toHaveLength(16);
    expect(currentCycleStrip(history, prediction, '2027-01-12', expectedStart)).toHaveLength(37);
  });

  it('is left out without a period or when the cycle got too long to draw', () => {
    expect(currentCycleStrip([], prediction, '2026-12-22', expectedStart)).toBeNull();
    expect(currentCycleStrip(history, null, '2027-02-04', null)).toHaveLength(60);
    expect(currentCycleStrip(history, null, '2027-02-05', null)).toBeNull();
  });
});

describe('history', () => {
  it('lists every period with the distance to the next one', () => {
    expect(recordedCycles(history, '2026-12-22').map(({ period: { startDate }, bleedingDays, length }) => ({ startDate, bleedingDays, length }))).toEqual([
      { startDate: '2026-12-07', bleedingDays: 5, length: null },
      { startDate: '2026-11-07', bleedingDays: 5, length: 30 },
      { startDate: '2026-10-09', bleedingDays: 6, length: 29 },
    ]);
  });

  it('flags assumed ends and keeps them out of the statistics', () => {
    const open = [period('2026-12-07', null), ...history.slice(1)];
    expect(recordedCycles(open, '2026-12-22')[0]).toMatchObject({ bleedingDays: 5, assumed: true, ongoing: false });
    expect(recordedCycles(open, '2026-12-09')[0]).toMatchObject({ bleedingDays: 3, assumed: false, ongoing: true });
    expect(bleedingLengths(open, '2026-12-22')).toEqual({ count: 2, median: 5.5, shortest: 5, longest: 6 });
  });

  it('summarizes the last twelve usable intervals', () => {
    expect(cycleLengths(history, '2026-12-22')).toEqual({ count: 2, median: 29.5, shortest: 29, longest: 30 });
    const gap = [...history, period('2026-02-01', '2026-02-05')];
    expect(cycleLengths(gap, '2026-12-22')?.count).toBe(2);
    expect(cycleLengths([history[0]!], '2026-12-22')).toBeNull();
    const long = Array.from({ length: 20 }, (_, index) =>
      period(new Date(Date.UTC(2025, 0, 1 + index * 28)).toISOString().slice(0, 10), null));
    expect(cycleLengths(long, '2026-12-22')?.count).toBe(12);
  });
});

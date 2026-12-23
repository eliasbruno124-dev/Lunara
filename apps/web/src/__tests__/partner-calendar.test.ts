import { describe, expect, it } from 'vitest';
import { partnerCalendarNotices, visiblePartnerCalendar } from '../partner-calendar';
import type { PartnerDashboard } from '../types';

const shared: PartnerDashboard = {
  calendarAccess: { periodDates: true, fertileWindow: true },
  periodDates: [{ startDate: '2026-09-10', endDate: '2026-09-12' }],
  prediction: {
    available: true, confidence: 'LOW',
    fertilityEstimate: { enabled: true, available: true, estimated: true, notContraception: true, doesNotConfirmOvulation: true, reason: 'AVAILABLE' },
    fertileWindowFrom: '2026-09-18', fertileWindowTo: '2026-09-24',
  },
};

describe('partner calendar explanations', () => {
  it('distinguishes both unshared fields from missing records', () => {
    expect(partnerCalendarNotices({ calendarAccess: { periodDates: false, fertileWindow: false } })).toEqual([
      'calendarPeriodsNotShared', 'calendarFertilityNotShared',
    ]);
  });

  it('explains period and fertility permissions independently', () => {
    expect(partnerCalendarNotices({ ...shared, calendarAccess: { periodDates: false, fertileWindow: true } })).toEqual(['calendarPeriodsNotShared']);
    expect(partnerCalendarNotices({ ...shared, calendarAccess: { periodDates: true, fertileWindow: false } })).toEqual(['calendarFertilityNotShared']);
  });

  it('does not call allowed but empty data unshared or lost', () => {
    expect(partnerCalendarNotices({ calendarAccess: { periodDates: true, fertileWindow: true } })).toEqual([
      'calendarPeriodsUnavailable', 'calendarFertilityUnavailable',
    ]);
    expect(partnerCalendarNotices(shared)).toEqual([]);
  });

  it.each([null, {}, { prediction: { available: false, confidence: 'NONE' as const } }])(
    'keeps missing permission metadata unknown (%j)', (dashboard) => {
      expect(partnerCalendarNotices(dashboard)).toEqual(['calendarDataUnavailable']);
    },
  );

  it('keeps old-server shared entries visible without inventing a permission denial', () => {
    expect(partnerCalendarNotices({ periodDates: shared.periodDates! })).toEqual([]);
  });

  it('reports a pause only when explicitly revealed by the server', () => {
    expect(partnerCalendarNotices({ ...shared, sharingPaused: true })).toEqual(['calendarSharingPaused']);
    expect(partnerCalendarNotices({ sharingPaused: false, calendarAccess: { periodDates: false, fertileWindow: false } }))
      .not.toContain('calendarSharingPaused');
  });

  it('requires both fertile range endpoints and a displayable prediction', () => {
    for (const prediction of [
      { available: false, confidence: 'NONE' as const, fertileWindowFrom: '2026-09-18', fertileWindowTo: '2026-09-24' },
      { available: true, confidence: 'LOW' as const, fertileWindowFrom: '2026-09-18' },
    ]) {
      expect(partnerCalendarNotices({ ...shared, prediction })).toEqual(['calendarFertilityUnavailable']);
    }
  });
});

describe('what of the answer may be drawn', () => {
  it('is nothing at all while sharing is paused', () => {
    expect(visiblePartnerCalendar({ ...shared, sharingPaused: true })).toEqual({ prediction: null, periodDates: [] });
  });

  it('never exceeds the permission, even if the answer does', () => {
    const view = visiblePartnerCalendar({ ...shared, calendarAccess: { periodDates: false, fertileWindow: false } });
    expect(view.periodDates).toEqual([]);
    expect(view.prediction).toMatchObject({ available: true, fertileWindowFrom: null, fertileWindowTo: null, fertilityEstimate: false });
  });

  it('is the whole answer of a server that does not report permissions yet', () => {
    const { calendarAccess: _unknown, ...older } = shared;
    expect(visiblePartnerCalendar(older)).toEqual({ prediction: shared.prediction, periodDates: shared.periodDates });
  });
});

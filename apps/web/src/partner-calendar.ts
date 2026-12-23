import { hasFertileEstimate as isFertilityVisible } from './fertility-presentation';
import type { MessageKey } from './i18n';
import type { PartnerDashboard } from './types';

export function visiblePartnerCalendar(dashboard: PartnerDashboard | null) {
  if (!dashboard || dashboard.sharingPaused) return { prediction: null, periodDates: [] };
  const prediction = dashboard.calendarAccess?.fertileWindow === false && dashboard.prediction
    ? { ...dashboard.prediction, fertileWindowFrom: null, fertileWindowTo: null, fertilityEstimate: false }
    : dashboard.prediction ?? null;
  return { prediction, periodDates: dashboard.calendarAccess?.periodDates === false ? [] : dashboard.periodDates ?? [] };
}

export function partnerCalendarNotices(dashboard: PartnerDashboard | null): MessageKey[] {
  if (dashboard?.sharingPaused === true) return ['calendarSharingPaused'];
  const access = dashboard?.calendarAccess;
  const hasPeriods = Boolean(dashboard?.periodDates?.length);
  const prediction = dashboard?.prediction;
  const hasPeriodEstimate = Boolean(
    prediction?.available && prediction.predictedStartFrom && prediction.predictedStartTo,
  );
  const hasFertileEstimate = isFertilityVisible(prediction);
  // Older servers do not report permissions. Missing records cannot prove denial.
  if (!access) {
    return hasPeriods || hasPeriodEstimate || hasFertileEstimate ? [] : ['calendarDataUnavailable'];
  }
  const notices: MessageKey[] = [];
  if (access.periodDates === false) notices.push('calendarPeriodsNotShared');
  else if (access.periodDates === true && !hasPeriods) notices.push('calendarPeriodsUnavailable');
  if (access.fertileWindow === false) notices.push('calendarFertilityNotShared');
  else if (access.fertileWindow === true && !hasFertileEstimate) notices.push('calendarFertilityUnavailable');
  return notices;
}

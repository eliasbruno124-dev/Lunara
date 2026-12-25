import { fertileRange, type Forecast } from '../cycle/forecast';
import { formatDay, formatNumber, formatRange } from '../i18n/format';
import { Button } from '../ui/controls';
import { useLunara } from '../ui/context';

/** Names the basis, so that everybody can judge the estimate for themselves. */
function Basis({ cycles, lengths, wide }: Extract<Forecast, { kind: 'range' }>) {
  const { language, t } = useLunara();
  const sentences: string[] = [];
  if (cycles === 0) sentences.push(t('basisTypicalLength'));
  else if (!lengths) sentences.push(t('basisCycles', { count: cycles }));
  else if (lengths.shortest === lengths.longest) {
    sentences.push(t('basisEqualCycles', { count: cycles, days: lengths.longest }));
  } else {
    sentences.push(t('basisCycleRange', {
      count: cycles, shortest: formatNumber(lengths.shortest, language), longest: formatNumber(lengths.longest, language),
    }));
  }
  if (cycles > 0 && cycles < 3) sentences.push(t('basisFewCycles'));
  if (wide) sentences.push(t('basisWide'));
  return <>{sentences.join(' ')}</>;
}

function When({ range, inDays }: Extract<Forecast, { kind: 'range' }>) {
  const { language, state: { today }, t } = useLunara();
  if (inDays.from <= 0) {
    return <>{range.to === today ? t('canStartLastDay') : t('canStartNow', { date: formatDay(range.to, language, { today }) })}</>;
  }
  return <>{inDays.from === inDays.to ? t('inDays', { count: inDays.from }) : t('inDaysRange', inDays)}</>;
}

/** The next expected start. The person who tracks also learns why there is none. */
export function ForecastSection({ forecast }: { forecast: Forecast }) {
  const { language, lunara, state: { today, user }, t } = useLunara();
  const openCycleSettings = () => lunara.navigation.go('settings', { section: 'cycle' });
  let body;
  switch (forecast.kind) {
    case 'range':
      body = (
        <>
          <p class="estimate-label small muted">{t('estimateLabel')}</p>
          <p class="value">{formatRange(forecast.range.from, forecast.range.to, language, { today })}</p>
          <p class="muted"><When {...forecast} /> <Basis {...forecast} /></p>
        </>
      );
      break;
    case 'recalculating':
      body = <p class="muted">{t('forecastRecalculating')}</p>;
      break;
    case 'overdue':
      body = <p class="muted">{t(user?.role === 'PARTNER' ? 'forecastOverduePartner' : 'forecastOverdue')}</p>;
      break;
    case 'too-few-entries':
      body = (
        <>
          <p class="muted">{t('forecastTooFew')}</p>
          <Button kind="quiet" onClick={openCycleSettings}>{t('enterTypicalLength')}</Button>
        </>
      );
      break;
    case 'too-irregular':
      body = (
        <p class="muted">
          {forecast.lengths
            ? t('forecastIrregular', { shortest: forecast.lengths.shortest, longest: forecast.lengths.longest })
            : t('forecastIrregularShort')}
        </p>
      );
      break;
    case 'switched-off':
      body = (
        <>
          <p class="muted">
            {forecast.mode && forecast.mode !== 'NONE'
              ? t('forecastOffMode', { mode: t(`mode_${forecast.mode}`) })
              : t('forecastOff')}
          </p>
          <Button kind="quiet" onClick={openCycleSettings}>{t('changeSetting')}</Button>
        </>
      );
      break;
    case 'none':
      return null;
  }
  return (
    <section class="fact">
      <h2 class="label">{t('nextPeriod')}</h2>
      {body}
    </section>
  );
}

export function FertilitySection({ pendingChanges }: { pendingChanges: boolean }) {
  const { language, state: { prediction, today }, t } = useLunara();
  const range = fertileRange(prediction, today, pendingChanges);
  if (!range) return null;
  return (
    <section class="fact">
      <h2 class="label">{t('fertileWindow')}</h2>
      <p class="value-small">{formatRange(range.from, range.to, language, { today })}</p>
      <p class="muted">{t('fertilityLimits')}</p>
    </section>
  );
}

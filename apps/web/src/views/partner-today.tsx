import { useEffect, useState } from 'preact/hooks';
import { forecastOf } from '../cycle/forecast';
import { todayIso } from '../date';
import { formatMoment, formatWeekday } from '../i18n/format';
import type { MessageKey } from '../i18n';
import { symptomLabel } from '../i18n/symptoms';
import { tipSourceLink } from '../tip-source';
import type { CyclePhase, SharedDailyLog } from '../types';
import { useLunara } from '../ui/context';
import { Button, LinkButton, useBusy } from '../ui/controls';
import { Icon } from '../ui/icon';
import { CycleReadout } from './cycle-readout';
import { FertilitySection, ForecastSection } from './forecast-section';

/** The server accepts a new question six hours after an unanswered one. */
const ASK_AGAIN_MS = 6 * 60 * 60_000;
const LONGEST_QUESTION = 240;

const PHASES: Record<Exclude<CyclePhase, 'UNKNOWN'>, MessageKey> = {
  MENSTRUATION: 'phaseMenstruation',
  FOLLICULAR_ESTIMATE: 'phaseFollicular',
  OVULATION_ESTIMATE: 'phaseOvulation',
  LUTEAL_ESTIMATE: 'phaseLuteal',
  PREMENSTRUAL_ESTIMATE: 'phasePremenstrual',
};

/** Null until the server has told it once. */
function useTrackerName(): string | null {
  const { lunara, state: { household } } = useLunara();
  useEffect(() => {
    if (household.status === 'idle') void lunara.partner.loadHousehold();
  }, [lunara, household.status]);
  return household.value?.other?.displayName ?? null;
}

/** Shows what is shared and nothing about what is not. */
export function PartnerToday() {
  const { language, lunara, state: { dashboard, online, periods, prediction, serverReachable, sync, today }, t } = useLunara();
  const knownName = useTrackerName();
  const name = knownName ?? t('theOtherPerson');
  const forecast = forecastOf(prediction, periods, today);
  // Without a connection the last answer stays, but what it says about "today" is over the next day.
  const ofToday = sync.lastSuccessfulAt !== null && todayIso(new Date(sync.lastSuccessfulAt)) === today ? dashboard : null;
  const phase = ofToday?.phase && ofToday.phase !== 'UNKNOWN' ? t(PHASES[ofToday.phase]) : null;
  const paused = dashboard?.sharingPaused === true;
  const empty = !periods.length && forecast.kind === 'none' && !phase && !ofToday?.todayLog;
  return (
    <div class="today">
      {periods.some((period) => period.startDate <= today) ? (
        <CycleReadout>
          {phase ? <p class="muted">{phase}</p> : null}
        </CycleReadout>
      ) : (
        <section class="readout">
          <p class="label">{formatWeekday(today, language)}</p>
          <h1 class="title" tabIndex={-1}>
            {paused ? t('sharingIsPaused') : empty && dashboard ? t('nothingShared') : t('today')}
          </h1>
          {paused || empty ? (
            <p class="muted measure">
              {t(paused ? 'sharingIsPausedHelp' : dashboard ? 'nothingSharedHelp' : online && serverReachable ? 'loading' : 'notLoadedYet', { name })}
            </p>
          ) : null}
          {phase ? <p class="muted">{phase}</p> : null}
          {!paused && forecast.kind === 'range' ? <p class="today-readout-link"><LinkButton onClick={() => lunara.navigation.go('calendar', { date: today })}>{t('openCalendar')}</LinkButton></p> : null}
        </section>
      )}
      {ofToday?.todayLog ? <TodayLog log={ofToday.todayLog} name={name} /> : null}
      <div class="facts">
        <ForecastSection forecast={forecast} />
        <FertilitySection pendingChanges={false} />
      </div>
      <div class="pair">
        <Tip name={name} />
        {dashboard?.checkInsEnabled ? <Ask name={knownName} /> : null}
      </div>
      {forecast.kind === 'range' ? <p class="limits small muted">{t('forecastLimits')}</p> : null}
    </div>
  );
}

function TodayLog({ log, name }: { log: SharedDailyLog; name: string }) {
  const { language, t } = useLunara();
  const outOfTen = (value: number | null | undefined) => (value == null ? null : t('outOfTen', { value }));
  const rows: Array<[MessageKey, string | null | undefined]> = [
    ['logFlow', log.flowLevel ? t(`flow_${log.flowLevel as 'SPOTTING' | 'LIGHT' | 'MEDIUM' | 'HEAVY'}`) : null],
    ['logPain', outOfTen(log.painLevel)],
    ['logMood', log.mood],
    ['logEnergy', outOfTen(log.energy)],
    ['logSleep', outOfTen(log.sleepQuality)],
    ['logSymptoms', log.customSymptoms?.map((entry) => symptomLabel(entry, language)).join(', ')],
    ['logNote', log.note],
  ];
  const filled = rows.filter(([, value]) => value);
  if (!filled.length) return null;
  return (
    <section class="block">
      <h2 class="label">{t('sharedToday', { name })}</h2>
      <dl class="log">
        {filled.map(([label, value]) => (
          <div key={label}>
            <dt class="muted">{t(label)}</dt>
            <dd>{value}</dd>
          </div>
        ))}
      </dl>
    </section>
  );
}

function Tip({ name }: { name: string }) {
  const { lunara, state: { online, tip, tipRated }, t } = useLunara();
  const [busy, run] = useBusy();
  if (!tip) return null;
  const link = tipSourceLink(tip.source);
  return (
    <section class="block tip">
      <div class="block-head">
        <h2 class="label">{tip.selectionReason === 'PERSONAL_REQUEST' ? t('tipPersonal', { name }) : t('tipToday')}</h2>
        <LinkButton busy={busy} disabled={!online} onClick={() => run(() => lunara.companion.nextTip())}>{t('tipNext')}</LinkButton>
      </div>
      <p class="value-small">{tip.title}</p>
      <p class="measure">{tip.body}</p>
      <p class="measure tip-action">{tip.callToAction}</p>
      {tip.source ? (
        <p class="small muted">
          {t('tipSource')}{' '}
          {link ? (
            <a href={link} target="_blank" rel="noopener noreferrer">
              {tip.source.title}<span class="visually-hidden"> ({t('opensNewTab')})</span>
            </a>
          ) : tip.source.title}
        </p>
      ) : null}
      <div class="actions">
        {tipRated ? (
          <p class="thanks muted"><Icon name="check" size={20} />{t('tipRated')}</p>
        ) : (
          <Button busy={busy} disabled={!online} onClick={() => run(() => lunara.companion.markTipHelpful())}>{t('tipHelpful')}</Button>
        )}
        <Button kind="quiet" busy={busy} disabled={!online} onClick={() => run(() => lunara.companion.rejectTip())}>{t('tipReject')}</Button>
      </div>
    </section>
  );
}

/** One short question at a time. The answer is only visible for a day. */
function Ask({ name }: { name: string | null }) {
  const { language, lunara, state: { checkIns, online }, t } = useLunara();
  const [question, setQuestion] = useState('');
  const [busy, run] = useBusy();
  const latest = checkIns.find((checkIn) => checkIn.direction === 'SENT');
  const askAgainAt = latest?.status === 'PENDING' ? Date.parse(latest.createdAt) + ASK_AGAIN_MS : 0;
  const waiting = askAgainAt > Date.now();
  return (
    <section class="block">
      <h2 class="label" id="ask-title">{name ? t('askTitle', { name }) : t('askTitleUnnamed')}</h2>
      {latest?.status === 'ANSWERED' ? (
        <blockquote class="answer">
          <p class="value-small">{latest.response}</p>
          <footer class="small muted">
            {t('answeredAt', { time: formatMoment(latest.answeredAt ?? latest.createdAt, language), question: latest.prompt })}
          </footer>
        </blockquote>
      ) : null}
      {waiting ? (
        <p class="muted measure">
          {t('askWaiting', { question: latest!.prompt, time: formatMoment(new Date(askAgainAt).toISOString(), language) })}
        </p>
      ) : (
        <form
          class="form" onSubmit={(event) => {
            event.preventDefault();
            void run(async () => {
              if (await lunara.companion.askCheckIn(question.trim() || null)) setQuestion('');
            });
          }}
        >
          <div class="field">
            <input
              class="input" aria-labelledby="ask-title" aria-describedby="ask-help" maxLength={LONGEST_QUESTION} value={question}
              placeholder={t('askDefault')} onInput={(event) => setQuestion(event.currentTarget.value)}
            />
            <p class="field-help" id="ask-help">{t('askHelp', { name: name ?? t('theOtherPerson') })}</p>
          </div>
          <Button type="submit" class="fit" busy={busy} disabled={!online}>{t('sendQuestion')}</Button>
        </form>
      )}
    </section>
  );
}

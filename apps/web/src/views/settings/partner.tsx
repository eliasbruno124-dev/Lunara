import { useEffect, useState } from 'preact/hooks';
import type { Household } from '../../app/state';
import type { MessageKey } from '../../i18n';
import { formatDay, formatMoment } from '../../i18n/format';
import type { SharingSettings } from '../../types';
import { useLunara } from '../../ui/context';
import { Button, ErrorText, Switch, TextField, useBusy } from '../../ui/controls';
import { NotLoaded } from './loading';

/** The tracking person's side: who is connected and what they get to see. */
export function Sharing() {
  const { lunara, state: { household, online } } = useLunara();
  useEffect(() => void lunara.partner.loadHousehold(), [lunara, online]);
  if (!household.value) return <NotLoaded failed={household.status === 'failed'} onRetry={() => lunara.partner.loadHousehold()} />;
  return household.value.other
    ? <SharingSwitches name={household.value.other.displayName} />
    : <Invitation household={household.value} />;
}

type SharingSwitch = [setting: keyof SharingSettings, label: MessageKey, help?: MessageKey];

const CYCLE_SWITCHES: readonly SharingSwitch[] = [
  ['sharePeriodDates', 'sharePeriods'],
  ['sharePrediction', 'shareForecast'],
  ['sharePhase', 'sharePhase', 'sharePhaseHelp'],
];
const LOG_SWITCHES: readonly SharingSwitch[] = [
  ['shareFlow', 'logFlow'],
  ['sharePain', 'logPain'],
  ['shareMood', 'logMood'],
  ['shareEnergy', 'logEnergy'],
  ['shareSleep', 'logSleep'],
  ['shareSymptoms', 'logSymptoms'],
  ['shareNotes', 'logNote'],
];

function SharingSwitches({ name }: { name: string }) {
  const { lunara, state: { online, profile, sharing }, t } = useLunara();
  useEffect(() => {
    void lunara.partner.loadSharing();
    void lunara.cycle.load();
  }, [lunara, online]);
  if (!sharing.value) return <NotLoaded failed={sharing.status === 'failed'} onRetry={() => lunara.partner.loadSharing()} />;
  const settings = sharing.value;
  const locked = !online || sharing.status === 'saving';
  const fertilityEstimated = profile.value?.fertilityPredictionEnabled === true;
  const change = (setting: keyof SharingSettings) => (shared: boolean) => lunara.partner.changeSharing({ [setting]: shared });
  const show = ([setting, label, help]: SharingSwitch) => (
    <Switch
      key={setting} label={t(label)} help={help ? t(help) : undefined} checked={settings[setting] === true} disabled={locked}
      onChange={change(setting)}
    />
  );
  /** Something that depends on another setting can always be switched off, but not always on. */
  const dependent = (setting: keyof SharingSettings, label: MessageKey, possible: boolean, help?: MessageKey) => (
    <Switch
      label={t(label)} help={help ? t(help) : undefined} checked={settings[setting] === true} disabled={locked || (!possible && !settings[setting])}
      onChange={change(setting)}
    />
  );
  return (
    <div class="form">
      <p class="muted measure">{t('sharingHelp', { name })}</p>
      <div class="switches">
        <Switch
          label={t('sharePause')} help={t('sharePauseHelp', { name })} checked={settings.sharingPaused} disabled={locked}
          onChange={change('sharingPaused')}
        />
      </div>
      <fieldset class="switches">
        <legend class="value-small">{t('shareCycle')}</legend>
        {CYCLE_SWITCHES.map(show)}
        {dependent('shareFertileWindow', 'shareFertility', fertilityEstimated, fertilityEstimated ? undefined : 'shareFertilityHelp')}
      </fieldset>
      <fieldset class="switches">
        <legend class="value-small">{t('shareLogs')}</legend>
        <p class="muted measure">{t('shareLogsHelp')}</p>
        {LOG_SWITCHES.map(show)}
      </fieldset>
      <fieldset class="switches">
        <legend class="value-small">{t('shareCompanion')}</legend>
        <Switch
          label={t('shareTips')} help={t('shareTipsHelp', { name })} checked={settings.tipsEnabled} disabled={locked}
          onChange={change('tipsEnabled')}
        />
        {dependent('allowSymptomBasedTips', 'shareSymptomTips', settings.shareSymptoms, 'shareSymptomTipsHelp')}
        {settings.checkInsEnabled === undefined ? null : (
          <Switch
            label={t('shareCheckIns')} help={t('shareCheckInsHelp', { name })} checked={settings.checkInsEnabled} disabled={locked}
            onChange={change('checkInsEnabled')}
          />
        )}
      </fieldset>
      {online ? null : <p class="muted">{t('settingsNeedConnection')}</p>}
    </div>
  );
}

/** Nobody is connected yet. Invite somebody, or follow an invitation. */
function Invitation({ household }: { household: Household }) {
  const { lunara, state: { createdInvitation, online }, t } = useLunara();
  const [busy, run] = useBusy();
  const [failed, setFailed] = useState(false);
  const open = household.openInvitations.find(({ id }) => id !== createdInvitation?.invitation.id);
  const create = async () => {
    setFailed(!(await lunara.partner.createInvitation()));
  };
  return (
    <div class="form">
      <p class="muted measure">{t('inviteHelp')}</p>
      {createdInvitation ? <NewInvitation /> : null}
      {open ? <OpenInvitationNotice id={open.id} createdAt={open.createdAt} /> : null}
      {failed ? <ErrorText>{t('inviteFailed')}</ErrorText> : null}
      {createdInvitation ? null : (
        <Button kind="primary" class="fit" busy={busy} disabled={!online} onClick={() => run(create)}>{t('createInvitation')}</Button>
      )}
      <EnterCode />
    </div>
  );
}

function NewInvitation() {
  const { language, lunara, state: { createdInvitation }, t } = useLunara();
  const { invitation, link } = createdInvitation!;
  const copy = async (text: string) => {
    try {
      await navigator.clipboard.writeText(text);
      lunara.announce('copied');
    } catch {
      lunara.announce('notCopied');
    }
  };
  const share = async (url: string) => {
    try {
      await navigator.share({ title: 'Lunara', text: t('inviteShareText'), url });
    } catch {
      // Closing the share sheet is not an error.
    }
  };
  return (
    <section class="notice">
      <h3 class="label">{t('inviteReady')}</h3>
      {link ? <p class="small">{link}</p> : <p>{t('inviteLinkUnsafe')}</p>}
      <div class="actions">
        {link ? <Button onClick={() => copy(link)}>{t('copyLink')}</Button> : null}
        {link && 'share' in navigator ? <Button onClick={() => share(link)}>{t('shareLink')}</Button> : null}
        <Button kind="quiet" onClick={() => copy(invitation.code)}>{t('copyCode')}</Button>
      </div>
      <p>{t('inviteCode')} <strong class="code-text">{invitation.code}</strong></p>
      <p class="small muted">
        {invitation.expiresAt
          ? t('inviteExpires', { time: formatMoment(invitation.expiresAt, language) })
          : t('inviteNeverExpires')}
      </p>
    </section>
  );
}

/** Codes are only stored as a hash, so an old one can be withdrawn but not shown again. */
function OpenInvitationNotice({ id, createdAt }: { id: string; createdAt: string }) {
  const { language, lunara, state: { online, today }, t } = useLunara();
  const [busy, run] = useBusy();
  const revoke = async () => {
    lunara.announce((await lunara.partner.revokeInvitation(id)) ? 'inviteRevoked' : 'changeNotSaved');
  };
  return (
    <section class="notice">
      <p>{t('inviteOpen', { date: formatDay(createdAt.slice(0, 10), language, { today }) })}</p>
      <Button class="fit" busy={busy} disabled={!online} onClick={() => run(revoke)}>{t('revokeInvitation')}</Button>
    </section>
  );
}

function EnterCode() {
  const { lunara, t } = useLunara();
  const [code, setCode] = useState('');
  const [invalid, setInvalid] = useState(false);
  return (
    <form
      class="form block" onSubmit={(event) => {
        event.preventDefault();
        setInvalid(!lunara.partner.enterInvitationCode(code));
      }}
    >
      <h3 class="value-small">{t('enterCodeTitle')}</h3>
      <p class="muted measure">{t('enterCodeHelp')}</p>
      <TextField
        label={t('invitationCode')} class="code" value={code} autocomplete="one-time-code" autocapitalize="characters"
        required maxLength={12} placeholder={t('invitationCodeLength')} error={invalid ? t('invitationInvalid') : null} onValue={setCode}
      />
      <Button type="submit" class="fit">{t('goOn')}</Button>
    </form>
  );
}

/** The partner's side: what the other person decided to share. */
export function SharedWithMe() {
  const { lunara, state: { dashboard, household, online }, t } = useLunara();
  useEffect(() => void lunara.partner.loadHousehold(), [lunara, online]);
  const name = household.value?.other?.displayName ?? t('theOtherPerson');
  const access = dashboard?.calendarAccess;
  const questions = dashboard?.checkInsEnabled;
  // Older servers do not say everything, then the row is left out.
  const rows: Array<[MessageKey, MessageKey | null]> = [
    ['sharePeriods', access ? (access.periodDates ? 'isShared' : 'isNotShared') : null],
    ['shareFertility', access ? (access.fertileWindow ? 'isShared' : 'isNotShared') : null],
    ['askingQuestions', questions === undefined ? null : questions ? 'isPossible' : 'isSwitchedOff'],
  ];
  return (
    <div class="form">
      <p class="muted measure">{t(dashboard?.sharingPaused ? 'sharingIsPausedHelp' : 'sharedWithMeHelp', { name })}</p>
      <dl class="log">
        {rows.map(([label, status]) => (status === null ? null : (
          <div key={label}>
            <dt class="muted">{t(label)}</dt>
            <dd>{t(status)}</dd>
          </div>
        )))}
      </dl>
    </div>
  );
}

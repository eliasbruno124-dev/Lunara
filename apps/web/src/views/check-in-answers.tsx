import { useEffect, useState } from 'preact/hooks';
import { formatMoment } from '../i18n/format';
import type { MessageKey } from '../i18n';
import type { CheckIn } from '../types';
import { useLunara } from '../ui/context';
import { Button, Field, useBusy } from '../ui/controls';

const QUICK_REPLIES: readonly MessageKey[] = ['replyFine', 'replyRest', 'replyCloseness', 'replyCall'];
const LONGEST_REPLY = 500;

/** Questions from the partner. They wait on the today screen and expire on their own. */
export function CheckInAnswers() {
  const { state: { checkIns, localMode } } = useLunara();
  if (localMode) return null;
  const received = checkIns.filter((checkIn) => checkIn.direction === 'RECEIVED');
  const open = received.find((checkIn) => checkIn.status === 'PENDING');
  if (open) return <OpenQuestion checkIn={open} key={open.id} />;
  const answered = received.find((checkIn) => checkIn.status === 'ANSWERED');
  return answered ? <SentAnswer checkIn={answered} /> : null;
}

/** Null until the server has told it once. */
function usePartnerName(): string | null {
  const { lunara, state: { household } } = useLunara();
  useEffect(() => {
    if (household.status === 'idle') void lunara.partner.loadHousehold();
  }, [lunara, household.status]);
  return household.value?.other?.displayName ?? null;
}

function OpenQuestion({ checkIn }: { checkIn: CheckIn }) {
  const { language, lunara, state: { online }, t } = useLunara();
  const name = usePartnerName() ?? t('yourPartner');
  const [reply, setReply] = useState('');
  const [busy, run] = useBusy();
  return (
    <section class="notice question">
      <h2 class="label">{t('checkInAsks', { name })}</h2>
      <p class="value-small">{checkIn.prompt}</p>
      <form
        class="form" onSubmit={(event) => {
          event.preventDefault();
          if (reply.trim()) void run(() => lunara.companion.answerCheckIn(checkIn.id, reply.trim()));
        }}
      >
        <Field label={t('yourAnswer')} help={t('answerHelp', { name, time: formatMoment(checkIn.expiresAt, language) })}>
          {(control) => (
            <textarea
              {...control} class="input" rows={2} maxLength={LONGEST_REPLY} value={reply}
              onInput={(event) => setReply(event.currentTarget.value)}
            />
          )}
        </Field>
        <div class="replies" role="group" aria-label={t('quickReplies')}>
          {QUICK_REPLIES.map((key) => (
            <button type="button" class="reply small" key={key} onClick={() => setReply(t(key))}>{t(key)}</button>
          ))}
        </div>
        <div class="actions">
          <Button type="submit" kind="primary" busy={busy} disabled={!online || !reply.trim()}>{t('sendAnswer')}</Button>
          <Button kind="quiet" busy={busy} disabled={!online} onClick={() => run(() => lunara.companion.dismissCheckIn(checkIn.id))}>
            {t('dismissQuestion')}
          </Button>
        </div>
      </form>
    </section>
  );
}

function SentAnswer({ checkIn }: { checkIn: CheckIn }) {
  const { language, t } = useLunara();
  const name = usePartnerName();
  return (
    <section class="notice">
      <h2 class="label">{name ? t('yourAnswerTo', { name }) : t('yourAnswer')}</h2>
      <p>{checkIn.response}</p>
      <p class="small muted">{t('answerVisibleUntil', { time: formatMoment(checkIn.expiresAt, language) })}</p>
    </section>
  );
}

import type { InvitationProblem } from '../../app/state';
import type { MessageKey } from '../../i18n';
import { useLunara } from '../../ui/context';
import { Button, ErrorText } from '../../ui/controls';

const PROBLEMS: Record<InvitationProblem, MessageKey> = {
  conflict: 'invitationConflict',
  failed: 'invitationFailed',
};

/** An existing account changes its role, so it has to be confirmed once more. */
export function AcceptInvitation() {
  const { lunara, state: { invitationBusy, invitationCode, invitationProblem, online, user }, t } = useLunara();
  return (
    <>
      <div class="entry-title">
        <h1 class="title" tabIndex={-1}>{t('acceptTitle')}</h1>
        <p class="muted">{t('acceptHelp', { name: user!.displayName })}</p>
      </div>
      <p>{t('inviteCode')} <strong class="code-text">{invitationCode}</strong></p>
      {invitationProblem ? <ErrorText>{t(PROBLEMS[invitationProblem])}</ErrorText> : null}
      <div class="actions">
        <Button kind="primary" disabled={invitationBusy || !online} onClick={() => lunara.partner.acceptInvitation()}>{t('acceptConfirm')}</Button>
        <Button kind="quiet" disabled={invitationBusy} onClick={() => lunara.partner.discardInvitation()}>{t('acceptDiscard')}</Button>
      </div>
    </>
  );
}

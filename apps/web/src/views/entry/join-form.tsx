import { useState } from 'preact/hooks';
import { accountLanguage } from '../../app/preferences';
import { ApiError } from '../../http';
import type { MessageKey } from '../../i18n';
import { canStartOidc, normalizeInvitationCode } from '../../oidc';
import { useLunara } from '../../ui/context';
import { Button, ErrorText, TextField, useBusy } from '../../ui/controls';
import { AccountFields, EMPTY_ACCOUNT } from './account-fields';
import { entryProblem } from './entry-error';
import { ProviderButton } from './provider-button';

/** A new partner account. The invitation connects it with the person who sent it. */
export function JoinForm({ onSignIn }: { onSignIn: () => void }) {
  const { language, lunara, state: { entryProblem: arrivedWith, invitationCode, meta, online }, t } = useLunara();
  const [code, setCode] = useState(invitationCode ?? '');
  const [draft, setDraft] = useState(EMPTY_ACCOUNT);
  const [problem, setProblem] = useState<MessageKey | null>(arrivedWith);
  const [busy, run] = useBusy();
  const validCode = normalizeInvitationCode(code);
  const join = async () => {
    setProblem(null);
    if (!validCode) {
      setProblem('invitationInvalid');
      return;
    }
    try {
      await lunara.account.join({
        ...draft, username: draft.username.trim(), displayName: draft.displayName.trim(), code: validCode,
      });
    } catch (error) {
      const nameTaken = error instanceof ApiError && error.status === 409 && /username/iu.test(error.message);
      setProblem(nameTaken ? 'usernameTaken' : entryProblem(error, { 400: 'checkInput' }, 'joinFailed'));
    }
  };
  return (
    <>
      <div class="entry-title">
        <h1 class="title" tabIndex={-1}>{t('joinTitle')}</h1>
        <p class="muted">{t('joinHelp')}</p>
      </div>
      <form
        class="form" onSubmit={(event) => {
          event.preventDefault();
          void run(join);
        }}
      >
        <TextField
          label={t('invitationCode')} class="code" name="code" autocomplete="one-time-code" autocapitalize="characters"
          required maxLength={12} placeholder={t('invitationCodeLength')} value={code} onValue={setCode}
        />
        {meta && canStartOidc(meta, 'partner') ? (
          <>
            {/* An account that already exists at the provider signs in first and then confirms the invitation. */}
            <ProviderButton
              intent={validCode ? { kind: 'partner', invitationCode: validCode, preferredLanguage: accountLanguage(language) } : null}
              label="providerJoin" prepare={() => lunara.partner.enterInvitationCode(code)}
            />
            <p class="divider small muted">{t('orNewAccount')}</p>
          </>
        ) : null}
        <AccountFields draft={draft} onChange={setDraft} />
        {problem ? <ErrorText>{t(problem)}</ErrorText> : null}
        <Button type="submit" kind="primary" busy={busy} disabled={!online}>{t('joinSubmit')}</Button>
      </form>
      <Button kind="quiet" onClick={onSignIn}>{t('haveAccount')}</Button>
    </>
  );
}

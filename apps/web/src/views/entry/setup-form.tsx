import { useState } from 'preact/hooks';
import { ApiError } from '../../http';
import type { MessageKey } from '../../i18n';
import { useLunara } from '../../ui/context';
import { Button, ErrorText, TextField, useBusy } from '../../ui/controls';
import { AccountFields, EMPTY_ACCOUNT } from './account-fields';
import { entryProblem } from './entry-error';

/** The first account on a new server, created with the code from the server's log. */
export function SetupForm() {
  const { lunara, state: { online }, t } = useLunara();
  const [draft, setDraft] = useState(EMPTY_ACCOUNT);
  const [code, setCode] = useState('');
  const [problem, setProblem] = useState<MessageKey | null>(null);
  const [busy, run] = useBusy();
  const setUp = async () => {
    setProblem(null);
    try {
      await lunara.account.setUp({
        ...draft, username: draft.username.trim(), displayName: draft.displayName.trim(), code: code.trim(),
      });
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        lunara.store.update({ entryProblem: 'setupAlreadyDone' });
        lunara.account.markAsSetUp();
        return;
      }
      setProblem(entryProblem(error, { 400: 'checkInput', 401: 'setupWrongCode' }, 'setupFailed'));
    }
  };
  return (
    <>
      <div class="entry-title">
        <h1 class="title" tabIndex={-1}>{t('setupTitle')}</h1>
        <p class="muted">{t('setupHelp')}</p>
      </div>
      <form
        class="form" onSubmit={(event) => {
          event.preventDefault();
          void run(setUp);
        }}
      >
        <TextField
          label={t('setupCode')} name="setup-code" autocomplete="one-time-code" autocapitalize="none"
          required minLength={20} maxLength={256} value={code} onValue={setCode}
          help={<>{t('setupCodeHelp')} <code>docker compose logs lunara</code></>}
        />
        <AccountFields draft={draft} onChange={setDraft} />
        {problem ? <ErrorText>{t(problem)}</ErrorText> : null}
        <Button type="submit" kind="primary" busy={busy} disabled={!online}>{t('setupSubmit')}</Button>
      </form>
    </>
  );
}

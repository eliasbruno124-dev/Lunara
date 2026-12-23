import { TextField } from '../../ui/controls';
import { useLunara } from '../../ui/context';

export interface AccountDraft {
  displayName: string;
  username: string;
  password: string;
}

export const EMPTY_ACCOUNT: AccountDraft = { displayName: '', username: '', password: '' };

/** The three fields every new account needs. Limits are the server's own. */
export function AccountFields({ draft, onChange }: { draft: AccountDraft; onChange: (draft: AccountDraft) => void }) {
  const { t } = useLunara();
  const change = (patch: Partial<AccountDraft>) => onChange({ ...draft, ...patch });
  return (
    <>
      <TextField
        label={t('yourName')} help={t('yourNameHelp')} name="name" autocomplete="name" required maxLength={120}
        value={draft.displayName} onValue={(displayName) => change({ displayName })}
      />
      <TextField
        label={t('username')} help={t('usernameHelp')} name="username" autocomplete="username" autocapitalize="none"
        required minLength={3} maxLength={64} pattern="[\p{L}\p{N}][\p{L}\p{N}._\-]*" value={draft.username}
        onValue={(username) => change({ username })}
      />
      <TextField
        label={t('password')} help={t('passwordHelp')} name="password" type="password" autocomplete="new-password"
        required minLength={8} maxLength={256} value={draft.password} onValue={(password) => change({ password })}
      />
    </>
  );
}

import type { MessageKey } from '../i18n';
import { isValidVaultPassphrase } from '../local-vault';
import { useLunara } from '../ui/context';
import { TextField } from '../ui/controls';

/** A passphrase has at most 128 characters. The browser counts some of them, like emoji, twice. */
export const PASSPHRASE_UNITS = 256;

export interface PassphraseDraft {
  passphrase: string;
  repeated: string;
}

export const NO_PASSPHRASE: PassphraseDraft = { passphrase: '', repeated: '' };

export function passphraseProblem({ passphrase, repeated }: PassphraseDraft): MessageKey | null {
  if (!isValidVaultPassphrase(passphrase)) return 'passphraseLength';
  return passphrase === repeated ? null : 'passphraseMismatch';
}

/** Asked for twice, because a slip here would lock everybody out. */
export function NewPassphrase({ label, draft, onChange }: {
  label: MessageKey;
  draft: PassphraseDraft;
  onChange: (draft: PassphraseDraft) => void;
}) {
  const { t } = useLunara();
  return (
    <>
      <TextField
        label={t(label)} help={t('passphraseLength')} type="password" name="passphrase" autocomplete="new-password" required
        maxLength={PASSPHRASE_UNITS} value={draft.passphrase} onValue={(passphrase) => onChange({ ...draft, passphrase })}
      />
      <TextField
        label={t('passphraseRepeat')} type="password" name="passphrase-repeat" autocomplete="new-password" required
        maxLength={PASSPHRASE_UNITS} value={draft.repeated} onValue={(repeated) => onChange({ ...draft, repeated })}
      />
    </>
  );
}

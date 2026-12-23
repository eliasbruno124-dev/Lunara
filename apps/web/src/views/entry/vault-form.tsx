import { useState } from 'preact/hooks';
import { VaultExistsError } from '../../app/local-vault';
import type { MessageKey } from '../../i18n';
import { useLunara } from '../../ui/context';
import { Button, ErrorText, TextField, useBusy } from '../../ui/controls';
import { NewPassphrase, NO_PASSPHRASE, PASSPHRASE_UNITS, passphraseProblem } from '../new-passphrase';

/** Creates or opens the encrypted storage of this browser. */
export function VaultForm() {
  const { lunara, state: { vaultExists }, t } = useLunara();
  const [draft, setDraft] = useState(NO_PASSPHRASE);
  const [problem, setProblem] = useState<MessageKey | null>(null);
  const [busy, run] = useBusy();
  const submit = async () => {
    const mistake = vaultExists ? null : passphraseProblem(draft);
    setProblem(mistake);
    if (mistake) return;
    try {
      if (vaultExists) await lunara.vault.unlock(draft.passphrase);
      else await lunara.vault.create(draft.passphrase);
    } catch (error) {
      setDraft(NO_PASSPHRASE);
      if (error instanceof VaultExistsError) setProblem('vaultCreatedElsewhere');
      else setProblem(vaultExists ? 'vaultNotOpened' : 'vaultNotCreated');
    }
  };
  return (
    <>
      <div class="entry-title">
        <h1 class="title" tabIndex={-1}>{t(vaultExists ? 'vaultOpenTitle' : 'vaultCreateTitle')}</h1>
        <p class="muted">{t(vaultExists ? 'vaultOpenHelp' : 'vaultCreateHelp')}</p>
      </div>
      <form
        class="form" onSubmit={(event) => {
          event.preventDefault();
          void run(submit);
        }}
      >
        {vaultExists ? (
          <TextField
            label={t('passphrase')} type="password" name="passphrase" autocomplete="current-password" required
            maxLength={PASSPHRASE_UNITS} value={draft.passphrase} onValue={(passphrase) => setDraft({ ...draft, passphrase })}
          />
        ) : <NewPassphrase label="passphrase" draft={draft} onChange={setDraft} />}
        {problem ? <ErrorText>{t(problem)}</ErrorText> : null}
        <Button type="submit" kind="primary" busy={busy}>{t(vaultExists ? 'vaultOpen' : 'vaultCreate')}</Button>
      </form>
      <p class="muted small">{t('vaultNoRecovery')}</p>
    </>
  );
}

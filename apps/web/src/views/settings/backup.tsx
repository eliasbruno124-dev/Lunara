import { useState } from 'preact/hooks';
import { WrongPassphraseError } from '../../backup';
import { downloadText } from '../../download';
import type { MessageKey } from '../../i18n';
import type { LocalVaultState } from '../../local-vault';
import { useLunara } from '../../ui/context';
import { Button, ErrorText, TextField, useBusy } from '../../ui/controls';
import { Dialog } from '../../ui/dialog';
import { FileButton } from '../../ui/file-button';
import { NewPassphrase, NO_PASSPHRASE, PASSPHRASE_UNITS, passphraseProblem } from '../new-passphrase';

/** Browsers may delete website data when space runs out, so a copy outside matters here. */
export function Backup() {
  const { state: { vaultExtras: { dailyLogs } }, t } = useLunara();
  const [saving, setSaving] = useState(false);
  const [chosen, setChosen] = useState<File | null>(null);
  return (
    <section class="form">
      <h3 class="value-small">{t('backupTitle')}</h3>
      <p class="muted measure">{t('backupHelp')}</p>
      {dailyLogs.length ? <p class="muted">{t('backupLogs', { count: dailyLogs.length })}</p> : null}
      <div class="actions">
        <Button kind="primary" onClick={() => setSaving(true)}>{t('backupSave')}</Button>
        <FileButton accept=".lunarabackup,.lunara,application/json" onFile={setChosen}>{t('backupRestore')}</FileButton>
      </div>
      {saving ? <SaveBackup onClose={() => setSaving(false)} /> : null}
      {chosen ? <RestoreBackup file={chosen} onClose={() => setChosen(null)} /> : null}
    </section>
  );
}

function SaveBackup({ onClose }: { onClose: () => void }) {
  const { lunara, state: { today }, t } = useLunara();
  const [draft, setDraft] = useState(NO_PASSPHRASE);
  const [problem, setProblem] = useState<MessageKey | null>(null);
  const [busy, run] = useBusy();
  const save = async () => {
    const mistake = passphraseProblem(draft);
    setProblem(mistake);
    if (mistake) return;
    try {
      downloadText(`lunara-${today}.lunarabackup`, await lunara.vault.exportBackup(draft.passphrase), 'application/json');
    } catch {
      setProblem('backupNotSaved');
      return;
    }
    onClose();
    lunara.announce('backupSaved');
  };
  return (
    <Dialog title={t('backupSave')} hasInput onClose={onClose}>
      <form
        class="form" onSubmit={(event) => {
          event.preventDefault();
          void run(save);
        }}
      >
        <p class="muted">{t('backupSaveHelp')}</p>
        <NewPassphrase label="backupPassphrase" draft={draft} onChange={setDraft} />
        {problem ? <ErrorText>{t(problem)}</ErrorText> : null}
        <div class="actions dialog-actions">
          <Button type="submit" kind="primary" busy={busy}>{t('save')}</Button>
          <Button kind="quiet" onClick={onClose}>{t('cancel')}</Button>
        </div>
      </form>
    </Dialog>
  );
}

function RestoreBackup({ file, onClose }: { file: File; onClose: () => void }) {
  const { lunara, t } = useLunara();
  const [passphrase, setPassphrase] = useState('');
  const [problem, setProblem] = useState<MessageKey | null>(null);
  const [busy, run] = useBusy();
  const restore = async () => {
    setProblem(null);
    let contents: LocalVaultState;
    try {
      contents = await lunara.vault.readBackup(file, passphrase);
    } catch (error) {
      setProblem(error instanceof WrongPassphraseError ? 'backupWrongPassphrase' : 'backupUnreadable');
      return;
    }
    try {
      await lunara.vault.save(() => contents);
    } catch {
      setProblem('backupNotRestored');
      return;
    }
    onClose();
    lunara.announce('backupRestored');
  };
  return (
    <Dialog title={t('backupRestore')} hasInput onClose={onClose}>
      <form
        class="form" onSubmit={(event) => {
          event.preventDefault();
          void run(restore);
        }}
      >
        <p class="muted">{t('backupRestoreHelp')}</p>
        <TextField
          label={t('backupPassphrase')} type="password" name="passphrase" autocomplete="off" required maxLength={PASSPHRASE_UNITS}
          value={passphrase} error={problem ? t(problem) : null} onValue={setPassphrase}
        />
        <div class="actions dialog-actions">
          <Button type="submit" kind="primary" busy={busy}>{t('backupRestore')}</Button>
          <Button kind="quiet" onClick={onClose}>{t('cancel')}</Button>
        </div>
      </form>
    </Dialog>
  );
}

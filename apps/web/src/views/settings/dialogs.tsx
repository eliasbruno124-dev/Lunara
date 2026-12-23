import { useState } from 'preact/hooks';
import { DONATION_URL } from '../../donation';
import { useLunara } from '../../ui/context';
import { Button } from '../../ui/controls';
import { ConfirmDialog, Dialog } from '../../ui/dialog';

/** Deleting the vault cannot be undone, so it says what will be gone. */
export function EraseVaultDialog() {
  const { lunara, state: { periods }, t } = useLunara();
  const [failed, setFailed] = useState(false);
  const erase = async () => {
    setFailed(false);
    try {
      await lunara.vault.erase();
    } catch {
      setFailed(true);
    }
  };
  return (
    <ConfirmDialog
      title={t('eraseTitle')} text={t('eraseHelp', { count: periods.length })} confirm={t('eraseConfirm')} dismiss={t('keep')}
      problem={failed ? t('eraseFailed') : null} onConfirm={erase} onClose={() => lunara.closeDialog()}
    />
  );
}

/** Says where the link leads before anything leaves Lunara. */
export function SupportDialog() {
  const { lunara, t } = useLunara();
  return (
    <Dialog title={t('supportTitle')} onClose={() => lunara.closeDialog()}>
      <div class="form">
        <p>{t('supportHelp')}</p>
        <p class="small muted">{DONATION_URL}</p>
        <div class="actions dialog-actions">
          <a class="button primary" href={DONATION_URL} target="_blank" rel="noopener noreferrer" onClick={() => lunara.closeDialog()}>
            {t('supportOpen')}
          </a>
          <Button kind="quiet" onClick={() => lunara.closeDialog()}>{t('cancel')}</Button>
        </div>
      </div>
    </Dialog>
  );
}

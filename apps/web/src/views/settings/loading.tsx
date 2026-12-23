import { useLunara } from '../../ui/context';
import { Button, ErrorText } from '../../ui/controls';

/** Stands in for settings that are not there yet, or could not be loaded. */
export function NotLoaded({ failed, onRetry }: { failed: boolean; onRetry: () => unknown }) {
  const { t } = useLunara();
  if (!failed) return <p class="muted">{t('loading')}</p>;
  return (
    <div class="form">
      <ErrorText>{t('settingsNotLoaded')}</ErrorText>
      <Button class="fit" onClick={onRetry}>{t('tryAgain')}</Button>
    </div>
  );
}

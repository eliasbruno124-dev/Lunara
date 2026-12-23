import { useEffect } from 'preact/hooks';
import { useLunara } from '../ui/context';
import { Button } from '../ui/controls';
import { useArrival, useKeptFocus } from '../ui/focus';
import { Toast } from '../ui/toast';
import { Shell } from './shell';
import { Splash, Welcome } from './welcome';

export function App() {
  const { lunara, language, state, t } = useLunara();
  const { invitationCode, localMode, starting, updateReady, user } = state;
  useEffect(() => {
    document.documentElement.lang = language;
  }, [language]);
  const inside = user !== null && (localMode || !invitationCode);
  useArrival(starting ? null : inside ? 'inside' : 'entry');
  useKeptFocus();
  return (
    <>
      <a class="skip-link" href="#main-content">{t('skipToContent')}</a>
      {starting ? <Splash /> : inside ? <Shell /> : <Welcome />}
      {updateReady ? (
        <div class="toast update" role="status">
          <p>{t('updateReady')}</p>
          <Button kind="quiet" onClick={() => lunara.reload()}>{t('reload')}</Button>
        </div>
      ) : null}
      <Toast />
    </>
  );
}

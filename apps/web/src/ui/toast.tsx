import { Button } from './controls';
import { useLunara } from './context';

/** One region for all messages, so that screen readers announce each of them once. */
export function Toast() {
  const { lunara, state: { toast }, t } = useLunara();
  return (
    <div role="status">
      {toast ? (
        <div class="toast" key={toast.id}>
          <p>{t(toast.message, toast.values)}</p>
          {toast.undo ? (
            <Button
              kind="quiet" onClick={() => {
                lunara.dismissToast();
                return toast.undo?.();
              }}
            >
              {t('undo')}
            </Button>
          ) : null}
        </div>
      ) : null}
    </div>
  );
}

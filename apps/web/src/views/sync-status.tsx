import { useState } from 'preact/hooks';
import type { AppState } from '../app/state';
import type { MessageKey } from '../i18n';
import { formatMoment, formatRange } from '../i18n/format';
import type { RefusedPeriod } from '../outbox';
import { useLunara, type Surface } from '../ui/context';
import { Button, useBusy } from '../ui/controls';
import { ConfirmDialog, Dialog } from '../ui/dialog';
import { Icon, type IconName } from '../ui/icon';

type SyncSituation = 'refused' | 'offline' | 'unreachable' | 'syncing' | 'waiting' | 'done';

/** The most important thing first: a refused change needs a decision, the rest solves itself. */
function syncSituation({ online, serverReachable, sync, syncing }: AppState): SyncSituation {
  if (sync.refused.length) return 'refused';
  if (!online) return 'offline';
  if (!serverReachable) return 'unreachable';
  if (!sync.waiting) return 'done';
  return syncing ? 'syncing' : 'waiting';
}

const LOOK: Record<SyncSituation, { icon: IconName; label: MessageKey }> = {
  refused: { icon: 'warning', label: 'syncRefused' },
  offline: { icon: 'offline', label: 'syncOffline' },
  unreachable: { icon: 'offline', label: 'syncUnreachable' },
  syncing: { icon: 'sync', label: 'syncRunning' },
  waiting: { icon: 'waiting', label: 'syncWaiting' },
  done: { icon: 'check', label: 'syncDone' },
};

export function SyncButton() {
  const { lunara, state, t } = useLunara();
  if (state.localMode) {
    return (
      <Button kind="quiet" class="status" onClick={() => lunara.vault.lock()}>
        <Icon name="lock" size={20} />{t('lock')}
      </Button>
    );
  }
  const situation = syncSituation(state);
  const { icon, label } = LOOK[situation];
  return (
    <Button
      kind="quiet" class={`status${situation === 'refused' ? ' danger-text' : ''}`} onClick={() => lunara.open({ kind: 'sync' })}
    >
      <Icon name={icon} size={20} />{t(label, { count: state.sync.waiting })}
    </Button>
  );
}

/** "Period 1 to 5 March" or "Delete: Period 1 to 5 March". */
function titleOf({ deletes, endDate, startDate }: RefusedPeriod, { language, state: { today }, t }: Surface): string {
  const entry = t('periodRange', { range: formatRange(startDate, endDate ?? startDate, language, { today }) });
  return deletes ? t('refusedDeletion', { entry }) : entry;
}

export function SyncDialog() {
  const surface = useLunara();
  const { language, lunara, state, t } = surface;
  const { online, sync: { lastSuccessfulAt, refused, waiting } } = state;
  const [discarding, setDiscarding] = useState<string | null>(null);
  const [busy, run] = useBusy();
  const situation = syncSituation(state);
  // Another tab may have decided about it while the question was open.
  const asked = refused.find(({ id }) => id === discarding);
  if (asked) {
    return (
      <ConfirmDialog
        title={t('discardTitle')} text={t('discardHelp', { entry: titleOf(asked, surface) })} confirm={t('discardChanges')}
        disabled={!online} onConfirm={() => lunara.data.discardChanges(asked.id)} onClose={() => setDiscarding(null)}
      />
    );
  }
  return (
    <Dialog title={t('syncTitle')} onClose={() => lunara.closeDialog()}>
      <div class="form">
        <p>{t(`syncHelp_${situation}`, { count: situation === 'refused' ? refused.length : waiting })}</p>
        <p class="muted">
          {lastSuccessfulAt ? t('lastSync', { time: formatMoment(lastSuccessfulAt, language) }) : t('lastSyncUnknown')}
        </p>
        {refused.map((entry) => <Refused key={entry.id} entry={entry} onDiscard={() => setDiscarding(entry.id)} />)}
        {refused.length ? null : (
          <div class="actions dialog-actions">
            <Button
              kind={situation === 'done' ? 'secondary' : 'primary'} busy={busy} disabled={!online}
              onClick={() => run(() => lunara.data.update({ force: true }))}
            >
              {t('syncNow')}
            </Button>
          </div>
        )}
      </div>
    </Dialog>
  );
}

/** One entry the server did not take, why, and what can be done about it. */
function Refused({ entry, onDiscard }: { entry: RefusedPeriod; onDiscard: () => void }) {
  const surface = useLunara();
  const { lunara, state: { online }, t } = surface;
  const [busy, run] = useBusy();
  return (
    <section class="form block">
      <h3 class="value-small">{titleOf(entry, surface)}</h3>
      <p class="muted">{t(`refused_${entry.reason}`)}</p>
      <div class="actions">
        {/* An entry that is gone has no version that this one could follow. */}
        {entry.reason === 'DELETED' ? null : (
          <Button busy={busy} disabled={!online} onClick={() => run(() => lunara.data.sendAgain(entry.id))}>
            {t(entry.reason === 'CHANGED' ? 'sendAnyway' : 'sendAgain')}
          </Button>
        )}
        <Button kind="danger" disabled={!online} onClick={onDiscard}>{t('discardChanges')}</Button>
      </div>
    </section>
  );
}

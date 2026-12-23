import { useState } from 'preact/hooks';
import { UnsyncedChangesError, type ImportPreview } from '../../app/period-book';
import { downloadText } from '../../download';
import type { MessageKey } from '../../i18n';
import { PeriodTransferError, serializePeriods, type PeriodTransferFormat } from '../../period-transfer';
import { useLunara } from '../../ui/context';
import { Button, Checkbox, ErrorText, useBusy } from '../../ui/controls';
import { FileButton } from '../../ui/file-button';
import { Backup } from './backup';

const IMPORT_PROBLEMS: Record<PeriodTransferError['code'], MessageKey> = {
  format: 'importProblemFormat',
  date: 'importProblemDate',
  ambiguous: 'importProblemAmbiguous',
  size: 'importProblemSize',
  empty: 'importProblemEmpty',
};

export function DataSettings() {
  const { state: { localMode }, t } = useLunara();
  return (
    <div class="form">
      {localMode ? <Backup /> : <p class="muted measure">{t('dataOnServer', { host: window.location.host })}</p>}
      <Import />
      <Export />
      {localMode ? <Erase /> : null}
    </div>
  );
}

function Import() {
  const { lunara, t } = useLunara();
  const [preview, setPreview] = useState<ImportPreview | null>(null);
  const [problem, setProblem] = useState<MessageKey | null>(null);
  const [busy, run] = useBusy();
  const attempt = (action: () => Promise<void>) => run(async () => {
    setProblem(null);
    try {
      await action();
    } catch (error) {
      setPreview(null);
      setProblem(error instanceof PeriodTransferError
        ? IMPORT_PROBLEMS[error.code]
        : error instanceof UnsyncedChangesError ? 'importProblemUnsynced' : 'importProblemOther');
    }
  });
  return (
    <section class="form block">
      <h3 class="value-small">{t('importTitle')}</h3>
      <p class="muted measure">{t('importHelp')}</p>
      <details class="details">
        <summary>{t('importFormats')}</summary>
        <p class="muted measure">{t('importFormatsHelp')}</p>
      </details>
      {problem ? <ErrorText>{t(problem)}</ErrorText> : null}
      {preview ? (
        <div class="notice" role="status">
          <p>{t('importPreview', { count: preview.created })} {preview.duplicates ? t('importDuplicates', { count: preview.duplicates }) : ''}</p>
          {preview.conflicts ? <ErrorText>{t('importConflicts', { count: preview.conflicts })}</ErrorText> : null}
          <div class="actions">
            {preview.created && !preview.conflicts ? (
              <Button
                kind="primary" busy={busy} onClick={() => attempt(async () => {
                  await lunara.periods.confirmImport(preview.records);
                  setPreview(null);
                  lunara.announce('importDone', { values: { count: preview.created } });
                })}
              >
                {t('importConfirm')}
              </Button>
            ) : null}
            <Button kind="quiet" onClick={() => setPreview(null)}>{t('cancel')}</Button>
          </div>
        </div>
      ) : (
        <FileButton
          accept=".csv,.tsv,.json,text/csv,text/tab-separated-values,application/json" busy={busy}
          onFile={(file) => attempt(async () => setPreview(await lunara.periods.previewImport(file)))}
        >
          {t('chooseFile')}
        </FileButton>
      )}
    </section>
  );
}

function Export() {
  const { lunara, state: { periods, today }, t } = useLunara();
  const [understood, setUnderstood] = useState(false);
  const save = (format: PeriodTransferFormat) => {
    try {
      downloadText(`lunara-${today}.${format}`, serializePeriods(periods, format), format === 'csv' ? 'text/csv' : 'application/json');
    } catch {
      lunara.announce('exportFailed');
    }
  };
  return (
    <section class="form block">
      <h3 class="value-small">{t('exportTitle')}</h3>
      <p class="muted measure">{t('exportHelp')}</p>
      <Checkbox label={t('exportUnderstood')} checked={understood} onChange={setUnderstood} />
      <div class="actions">
        <Button disabled={!understood || !periods.length} onClick={() => save('csv')}>{t('exportCsv')}</Button>
        <Button disabled={!understood || !periods.length} onClick={() => save('json')}>{t('exportJson')}</Button>
      </div>
    </section>
  );
}

function Erase() {
  const { lunara, t } = useLunara();
  return (
    <section class="form block">
      <h3 class="value-small">{t('eraseTitle')}</h3>
      <p class="muted measure">{t('eraseHint')}</p>
      <Button kind="danger" class="fit" onClick={() => lunara.open({ kind: 'erase-vault' })}>{t('eraseConfirm')}</Button>
    </section>
  );
}

import { useState } from 'preact/hooks';
import type { PeriodProblem } from '../cycle/period-rules';
import type { MessageKey } from '../i18n';
import type { PeriodEvent } from '../types';
import { useLunara } from '../ui/context';
import { Button, ErrorText, TextField, useBusy } from '../ui/controls';
import { ConfirmDialog, Dialog } from '../ui/dialog';

const PROBLEMS: Record<PeriodProblem, MessageKey> = {
  startMissing: 'problemStartMissing',
  startInFuture: 'problemStartInFuture',
  endBeforeStart: 'problemEndBeforeStart',
  endInFuture: 'problemEndInFuture',
  overlap: 'problemOverlap',
};

/** Records a period from any day, corrects it or removes it. */
export function PeriodDialog({ period, startDate: suggestedStart }: { period: PeriodEvent | null; startDate: string }) {
  const { lunara, state: { today }, t } = useLunara();
  const [startDate, setStartDate] = useState(period?.startDate ?? suggestedStart);
  const [endDate, setEndDate] = useState(period?.endDate ?? '');
  const [confirming, setConfirming] = useState(false);
  const [failed, setFailed] = useState(false);
  const [busy, run] = useBusy();
  const entry = { ...(period ? { id: period.id } : {}), startDate, endDate: endDate || null };
  const problem = lunara.periods.problem(entry);
  const startProblem = problem === 'startMissing' || problem === 'startInFuture' ? t(PROBLEMS[problem]) : null;
  const endProblem = problem === 'endBeforeStart' || problem === 'endInFuture' ? t(PROBLEMS[problem]) : null;

  const attempt = async (action: () => Promise<boolean>) => {
    setFailed(false);
    if (await action()) lunara.closeDialog();
    else setFailed(true);
  };
  const save = () => (period
    ? lunara.periods.change(period.id, { startDate, endDate: endDate || null })
    : lunara.periods.add(startDate, endDate || null));

  if (period && confirming) {
    return (
      <ConfirmDialog
        title={t('deletePeriodTitle')} text={t('deletePeriodHelp')} confirm={t('delete')} dismiss={t('keep')}
        problem={failed ? t('periodNotSaved') : null} onConfirm={() => attempt(() => lunara.periods.remove(period.id))}
        onClose={() => {
          setFailed(false);
          setConfirming(false);
        }}
      />
    );
  }
  return (
    <Dialog title={t(period ? 'editPeriod' : 'addPeriod')} hasInput onClose={() => lunara.closeDialog()}>
      <form
        class="form" onSubmit={(event) => {
          event.preventDefault();
          if (!problem) void run(() => attempt(save));
        }}
      >
        <TextField
          label={t('firstDay')} type="date" required max={today} value={startDate} error={startProblem} onValue={setStartDate}
        />
        <div>
          <TextField
            label={t('lastDay')} type="date" min={startDate} max={today} value={endDate} help={t('lastDayHelp')}
            error={endProblem} onValue={setEndDate}
          />
          {endDate ? <Button kind="quiet" onClick={() => setEndDate('')}>{t('clearLastDay')}</Button> : null}
        </div>
        {problem === 'overlap' ? <ErrorText>{t(PROBLEMS.overlap)}</ErrorText> : null}
        {failed && !problem ? <ErrorText>{t('periodNotSaved')}</ErrorText> : null}
        <div class="actions dialog-actions">
          <Button type="submit" kind="primary" busy={busy} disabled={problem !== null}>{t('save')}</Button>
          {period ? <Button kind="quiet" class="danger-text" onClick={() => setConfirming(true)}>{t('deletePeriod')}</Button> : null}
        </div>
      </form>
    </Dialog>
  );
}

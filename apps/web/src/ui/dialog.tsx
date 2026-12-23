import type { ComponentChildren } from 'preact';
import { useId, useLayoutEffect, useRef } from 'preact/hooks';
import { useLunara } from './context';
import { Button, ErrorText, IconButton, useBusy } from './controls';

/** The browser's own modal dialog: it keeps the focus inside, closes with Escape and gives it back. */
export function Dialog({ title, hasInput = false, onClose, children }: {
  title: string;
  /** What somebody has written in it must not be lost by a click beside it. */
  hasInput?: boolean;
  onClose: () => void;
  children: ComponentChildren;
}) {
  const { t } = useLunara();
  const dialog = useRef<HTMLDialogElement>(null);
  const pressedBeside = useRef(false);
  const titleId = useId();
  // One dialog can follow another one. In between, the page behind must not show.
  useLayoutEffect(() => {
    const element = dialog.current!;
    element.showModal();
    return () => element.close();
  }, []);
  return (
    <dialog
      ref={dialog} class="dialog" aria-labelledby={titleId}
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      // The content covers the whole dialog, so only the area around it is left for the element
      // itself. A press that began in the content was meant to select text.
      onPointerDown={({ currentTarget, target }) => {
        pressedBeside.current = target === currentTarget;
      }}
      onClick={({ currentTarget, target }) => {
        if (!hasInput && pressedBeside.current && target === currentTarget) onClose();
      }}
    >
      <div class="dialog-content" tabIndex={-1}>
        <div class="dialog-head">
          <h2 id={titleId}>{title}</h2>
          <IconButton icon="close" label={t('close')} onClick={onClose} />
        </div>
        {children}
      </div>
    </dialog>
  );
}

/** Asks before something is lost. */
export function ConfirmDialog({ title, text, confirm, dismiss, disabled = false, problem, onConfirm, onClose }: {
  title: string;
  text: string;
  confirm: string;
  dismiss?: string;
  disabled?: boolean;
  problem?: string | null;
  onConfirm: () => unknown;
  onClose: () => void;
}) {
  const { t } = useLunara();
  const [busy, run] = useBusy();
  return (
    <Dialog title={title} onClose={onClose}>
      <div class="form">
        <p>{text}</p>
        {problem ? <ErrorText>{problem}</ErrorText> : null}
        <div class="actions dialog-actions">
          <Button kind="danger" busy={busy} disabled={disabled} onClick={() => run(async () => onConfirm())}>{confirm}</Button>
          <Button kind="quiet" onClick={onClose}>{dismiss ?? t('cancel')}</Button>
        </div>
      </div>
    </Dialog>
  );
}

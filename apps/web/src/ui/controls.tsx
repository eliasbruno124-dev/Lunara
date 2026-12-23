import type { ComponentChildren } from 'preact';
import { useEffect, useId, useRef, useState } from 'preact/hooks';
import { Icon } from './icon';

type ButtonKind = 'primary' | 'secondary' | 'quiet' | 'danger';

interface ButtonProps {
  kind?: ButtonKind;
  type?: 'button' | 'submit';
  class?: string;
  disabled?: boolean;
  /** While the action runs. A disabled button would drop the keyboard focus, so it stays reachable. */
  busy?: boolean;
  /** Replaces the visible text for screen readers where that alone says too little. */
  label?: string;
  onClick?: () => unknown;
  children: ComponentChildren;
}

export function Button({ kind = 'secondary', type = 'button', class: extra, disabled = false, busy = false, label, onClick, children }: ButtonProps) {
  return (
    <button
      type={type} class={`button ${kind}${extra ? ` ${extra}` : ''}`} disabled={disabled}
      {...(busy ? { 'aria-disabled': 'true' as const } : {})}
      {...(label ? { 'aria-label': label } : {})}
      {...(onClick ? { onClick: () => void (busy || onClick()) } : {})}
    >
      {children}
    </button>
  );
}

/** An action in the middle of text or next to a heading, where a button would be too loud. */
export function LinkButton({ disabled = false, busy = false, onClick, children }: Pick<ButtonProps, 'disabled' | 'busy' | 'children'> & { onClick: () => unknown }) {
  return (
    <button type="button" class="link" disabled={disabled} {...(busy ? { 'aria-disabled': 'true' as const } : {})} onClick={() => void (busy || onClick())}>
      {children}
    </button>
  );
}

export function IconButton({ icon, label, disabled = false, onClick }: {
  icon: Parameters<typeof Icon>[0]['name'];
  label: string;
  disabled?: boolean;
  onClick: () => unknown;
}) {
  return (
    <button type="button" class="icon-button" aria-label={label} title={label} disabled={disabled} onClick={() => void onClick()}>
      <Icon name={icon} />
    </button>
  );
}

export function ErrorText({ id, children }: { id?: string; children: ComponentChildren }) {
  return (
    <p class="error" role="alert" {...(id ? { id } : {})}>
      <Icon name="warning" size={20} />
      <span>{children}</span>
    </p>
  );
}

interface FieldProps {
  label: string;
  help?: ComponentChildren;
  error?: string | null;
  children: (control: { id: string; 'aria-describedby'?: string; 'aria-invalid'?: 'true' }) => ComponentChildren;
}

/** Connects label, help and error with whatever control it wraps. */
export function Field({ label, help, error, children }: FieldProps) {
  const id = useId();
  const described = [help ? `${id}-help` : '', error ? `${id}-error` : ''].filter(Boolean).join(' ');
  return (
    <div class="field">
      <label for={id}>{label}</label>
      {children({
        id,
        ...(described ? { 'aria-describedby': described } : {}),
        ...(error ? { 'aria-invalid': 'true' as const } : {}),
      })}
      {help ? <p class="field-help" id={`${id}-help`}>{help}</p> : null}
      {error ? <ErrorText id={`${id}-error`}>{error}</ErrorText> : null}
    </div>
  );
}

interface TextFieldProps {
  label: string;
  help?: ComponentChildren;
  error?: string | null;
  value: string;
  class?: string;
  onValue: (value: string) => void;
  type?: 'text' | 'password' | 'date' | 'number';
  name?: string;
  autocomplete?: string;
  autocapitalize?: 'none' | 'characters';
  inputMode?: 'numeric';
  placeholder?: string;
  pattern?: string;
  required?: boolean;
  disabled?: boolean;
  min?: string | number;
  max?: string | number;
  minLength?: number;
  maxLength?: number;
}

export function TextField({ label, help, error = null, type = 'text', value, class: extra, onValue, ...input }: TextFieldProps) {
  return (
    <Field label={label} help={help} error={error}>
      {(control) => (
        <input
          // Preact describes every input type separately, which rules out a union of them.
          type={type as 'text'} class={`input${extra ? ` ${extra}` : ''}`} {...input} {...control} value={value}
          onInput={(event) => onValue(event.currentTarget.value)}
        />
      )}
    </Field>
  );
}

export function Switch({ label, help, checked, disabled = false, onChange }: {
  label: string;
  help?: string | undefined;
  checked: boolean;
  disabled?: boolean;
  onChange: (checked: boolean) => unknown;
}) {
  const id = useId();
  return (
    <label class="switch" for={id}>
      <span>{label}</span>
      {help ? <span class="field-help" id={`${id}-help`}>{help}</span> : null}
      <input
        id={id} type="checkbox" role="switch" checked={checked} disabled={disabled}
        {...(help ? { 'aria-describedby': `${id}-help` } : {})}
        onChange={(event) => void onChange(event.currentTarget.checked)}
      />
    </label>
  );
}

/** For something a person confirms, a switch would suggest that it takes effect right away. */
export function Checkbox({ label, checked, onChange }: { label: string; checked: boolean; onChange: (checked: boolean) => void }) {
  return (
    <label class="checkbox">
      <input type="checkbox" checked={checked} onChange={(event) => onChange(event.currentTarget.checked)} />
      <span>{label}</span>
    </label>
  );
}

export function SelectField<Value extends string>({ label, help, options, value, disabled = false, onValue }: {
  label: string;
  help?: string;
  options: ReadonlyArray<{ value: Value; label: string }>;
  value: Value;
  disabled?: boolean;
  onValue: (value: Value) => unknown;
}) {
  return (
    <Field label={label} help={help}>
      {(control) => (
        <div class="select">
          <select
            {...control} class="input" disabled={disabled} value={value}
            onChange={(event) => void onValue(event.currentTarget.value as Value)}
          >
            {options.map((option) => <option key={option.value} value={option.value}>{option.label}</option>)}
          </select>
          <Icon name="down" size={20} />
        </div>
      )}
    </Field>
  );
}

export function Choice<Value extends string>({ legend, options, value, onChange }: {
  legend: string;
  options: ReadonlyArray<{ value: Value; label: string }>;
  value: Value;
  onChange: (value: Value) => unknown;
}) {
  const name = useId();
  return (
    <fieldset class="choice">
      <legend>{legend}</legend>
      <div class="choice-options">
        {options.map((option) => (
          <label class="choice-option" key={option.value}>
            <input
              type="radio" name={name} value={option.value} checked={option.value === value}
              onChange={() => void onChange(option.value)}
            />
            <span>{option.label}</span>
          </label>
        ))}
      </div>
    </fieldset>
  );
}

/** Runs one action at a time and knows whether it is still busy. */
export function useBusy(): [boolean, (action: () => Promise<unknown>) => Promise<void>] {
  const [busy, setBusy] = useState(false);
  // The state arrives with the next render, which is too late for a double click.
  const running = useRef(false);
  const mounted = useRef(true);
  useEffect(() => () => {
    mounted.current = false;
  }, []);
  const run = async (action: () => Promise<unknown>) => {
    if (running.current) return;
    running.current = true;
    setBusy(true);
    try {
      await action();
    } finally {
      running.current = false;
      if (mounted.current) setBusy(false);
    }
  };
  return [busy, run];
}

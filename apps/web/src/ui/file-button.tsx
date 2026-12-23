import type { ComponentChildren } from 'preact';
import { useRef } from 'preact/hooks';
import { useLunara } from './context';
import { Button } from './controls';

/**
 * Opens the system's file picker. On phones that covers the page like another app does, so the vault
 * has to know about it. Otherwise it would be locked by the time the file arrives.
 */
export function FileButton({ accept, busy = false, onFile, children }: {
  accept: string;
  busy?: boolean;
  onFile: (file: File) => unknown;
  children: ComponentChildren;
}) {
  const { lunara: { vault } } = useLunara();
  const input = useRef<HTMLInputElement>(null);
  return (
    <>
      <input
        ref={input} type="file" hidden accept={accept} onCancel={() => vault.awaitFile(false)}
        onChange={({ currentTarget }) => {
          vault.awaitFile(false);
          const file = currentTarget.files?.[0];
          // Choosing the same file once more is a change again.
          currentTarget.value = '';
          if (file) void onFile(file);
        }}
      />
      <Button
        class="fit" busy={busy} onClick={() => {
          vault.awaitFile(true);
          input.current!.click();
        }}
      >
        {children}
      </Button>
    </>
  );
}

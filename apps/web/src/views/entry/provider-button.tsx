import { useState } from 'preact/hooks';
import { canStartOidc } from '../../oidc';
import type { OidcEnrollmentIntent } from '../../types';
import { useLunara } from '../../ui/context';
import { Button, ErrorText, useBusy } from '../../ui/controls';

/** Leaves for the sign-in page of the server's provider, for example Authentik. */
export function ProviderButton({ intent, label, kind = 'secondary', prepare }: {
  /** Null while something is missing, for example the invitation code. */
  intent: OidcEnrollmentIntent | null;
  label: 'providerSignIn' | 'providerNewAccount' | 'providerJoin';
  kind?: 'primary' | 'secondary';
  prepare?: () => boolean;
}) {
  const { lunara, state: { meta, online }, t } = useLunara();
  const [failed, setFailed] = useState(false);
  const [busy, run] = useBusy();
  const provider = meta?.oidc?.providerName ?? '';
  if (intent && meta && !canStartOidc(meta, intent.kind)) return null;
  const start = async () => {
    if (!intent || prepare?.() === false) return;
    setFailed(false);
    try {
      await lunara.account.startProvider(intent);
    } catch {
      setFailed(true);
    }
  };
  return (
    <>
      <Button kind={kind} busy={busy} disabled={!online || !intent} onClick={() => run(start)}>{t(label, { provider })}</Button>
      {failed ? <ErrorText>{t('providerUnavailable', { provider })}</ErrorText> : null}
    </>
  );
}

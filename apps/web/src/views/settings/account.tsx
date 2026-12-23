import { useEffect, useState } from 'preact/hooks';
import { unsentChanges } from '../../app/state';
import { canStartOidc } from '../../oidc';
import { useLunara } from '../../ui/context';
import { Button, ErrorText, TextField, useBusy } from '../../ui/controls';
import { ConfirmDialog } from '../../ui/dialog';

export function AccountSettings() {
  const { lunara, state, t } = useLunara();
  const { user } = state;
  const [leaving, setLeaving] = useState(false);
  const [busy, run] = useBusy();
  if (!user) return null;
  const unsent = unsentChanges(state);
  const signOut = () => lunara.account.signOut();
  return (
    <div class="form">
      <dl class="log">
        <div><dt class="muted">{t('name')}</dt><dd>{user.displayName}</dd></div>
        <div><dt class="muted">{t('username')}</dt><dd>{user.username}</dd></div>
        <div><dt class="muted">{t('role')}</dt><dd>{t(user.role === 'TRACKER' ? 'roleTracker' : 'rolePartner')}</dd></div>
        <div><dt class="muted">{t('server')}</dt><dd>{window.location.host}</dd></div>
      </dl>
      <ProviderLink />
      <section class="form block">
        <p class="muted measure">{unsent ? t('signOutUnsent', { count: unsent }) : t('signOutHelp')}</p>
        <Button
          class="fit" kind={unsent ? 'danger' : 'secondary'} busy={busy} onClick={() => (unsent ? setLeaving(true) : run(signOut))}
        >
          {t('signOut')}
        </Button>
      </section>
      {/* Everything may have been sent while the question was open. Then there is nothing left to ask. */}
      {leaving && unsent ? (
        <ConfirmDialog
          title={t('signOutTitle')} text={t('signOutUnsent', { count: unsent })} confirm={t('signOutAnyway')}
          onConfirm={signOut} onClose={() => setLeaving(false)}
        />
      ) : null}
    </div>
  );
}

/** Lets the account also sign in with the provider of the server, for example Authentik. */
function ProviderLink() {
  const { lunara, state: { meta, online, pendingProviderLink, providerLinked, user }, t } = useLunara();
  const [password, setPassword] = useState('');
  const [problem, setProblem] = useState<'failed' | 'unavailable' | null>(null);
  const [busy, run] = useBusy();
  const available = meta !== null && canStartOidc(meta, 'link');
  useEffect(() => void lunara.account.loadProviderStatus(), [lunara, online]);
  if (!available) return null;
  const provider = meta.oidc!.providerName;

  if (pendingProviderLink) {
    return (
      <form
        class="form block" onSubmit={(event) => {
          event.preventDefault();
          void run(async () => {
            setProblem(null);
            try {
              await lunara.account.confirmProviderLink(password);
            } catch {
              setProblem('failed');
            }
            setPassword('');
          });
        }}
      >
        <h3 class="value-small">{t('providerConfirmTitle', { provider })}</h3>
        <p class="muted measure">{t('providerConfirmHelp', { provider })}</p>
        <TextField
          label={t('lunaraPassword')} type="password" autocomplete="current-password" required maxLength={256} value={password}
          error={problem ? t('providerLinkFailed', { provider }) : null} onValue={setPassword}
        />
        <div class="actions">
          <Button type="submit" kind="primary" busy={busy}>{t('connect')}</Button>
          <Button kind="quiet" onClick={() => lunara.account.cancelProviderLink()}>{t('cancel')}</Button>
        </div>
      </form>
    );
  }
  if (providerLinked.value) return <p class="muted measure">{t('providerLinked', { provider })}</p>;
  if (providerLinked.value === null) return null;
  return (
    <section class="form block">
      <h3 class="value-small">{t('providerTitle', { provider })}</h3>
      <p class="muted measure">{t('providerHelp', { provider })}</p>
      {problem ? <ErrorText>{t(problem === 'failed' ? 'providerLinkExpired' : 'providerUnavailable', { provider })}</ErrorText> : null}
      <Button
        class="fit" busy={busy} disabled={!online} onClick={() => run(async () => {
          setProblem(null);
          try {
            await lunara.account.startProvider({ kind: 'link', userId: user!.id });
          } catch {
            setProblem('unavailable');
          }
        })}
      >
        {t('providerConnect', { provider })}
      </Button>
    </section>
  );
}

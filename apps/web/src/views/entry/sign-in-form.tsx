import { useState } from 'preact/hooks';
import { accountLanguage } from '../../app/preferences';
import type { MessageKey } from '../../i18n';
import { canStartOidc } from '../../oidc';
import { useLunara } from '../../ui/context';
import { Button, ErrorText, TextField, useBusy } from '../../ui/controls';
import { ConfirmDialog } from '../../ui/dialog';
import { entryProblem } from './entry-error';
import { ProviderButton } from './provider-button';

export function SignInForm({ onJoin }: { onJoin: () => void }) {
  const { lunara, state, t } = useLunara();
  const { entryProblem: arrivedWith, invitationCode, meta, online, serverReachable } = state;
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [problem, setProblem] = useState<MessageKey | null>(null);
  const [busy, run] = useBusy();
  const shownProblem = problem ?? arrivedWith ?? (online && !serverReachable ? 'serverNotReachable' : null);
  // Where the provider is the usual way in, it comes first and the password steps back.
  const providerFirst = meta?.primaryAuthenticationMethod === 'OIDC' && canStartOidc(meta);
  const signIn = async () => {
    setProblem(null);
    try {
      await lunara.account.signIn(username.trim(), password);
    } catch (error) {
      setPassword('');
      setProblem(entryProblem(error, {}, 'signInFailed'));
    }
  };
  return (
    <>
      <div class="entry-title">
        <h1 class="title" tabIndex={-1}>{t('signIn')}</h1>
        <p class="muted">{window.location.host}</p>
      </div>
      {invitationCode ? <p class="notice">{t('invitationWaiting', { code: invitationCode })}</p> : null}
      <UnsentNotice />
      {shownProblem ? <ErrorText>{t(shownProblem)}</ErrorText> : null}
      {online ? null : <p class="muted">{t('signInOffline')}</p>}
      {providerFirst ? <><ProviderSignIn first /><p class="divider small muted">{t('orPassword')}</p></> : null}
      <form
        class="form" onSubmit={(event) => {
          event.preventDefault();
          void run(signIn);
        }}
      >
        <TextField
          label={t('username')} name="username" autocomplete="username" autocapitalize="none"
          required maxLength={64} value={username} onValue={setUsername}
        />
        <TextField
          label={t('password')} name="password" type="password" autocomplete="current-password"
          required maxLength={256} value={password} onValue={setPassword}
        />
        <Button type="submit" kind={providerFirst ? 'secondary' : 'primary'} busy={busy} disabled={!online}>{t('signIn')}</Button>
      </form>
      {providerFirst ? null : <ProviderSignIn />}
      <Button kind="quiet" onClick={onJoin}>{t('haveInvitation')}</Button>
    </>
  );
}

function ProviderSignIn({ first = false }: { first?: boolean }) {
  const { language, state: { meta }, t } = useLunara();
  const preferredLanguage = accountLanguage(language);
  if (!meta || !canStartOidc(meta)) return null;
  return (
    <div class="form">
      <ProviderButton intent={{ kind: 'login', preferredLanguage }} label="providerSignIn" kind={first ? 'primary' : 'secondary'} />
      {canStartOidc(meta, 'new-tracker') ? (
        <div class="form">
          <ProviderButton intent={{ kind: 'new-tracker', preferredLanguage }} label="providerNewAccount" />
          <p class="field-help">{t('providerNewAccountHelp', { provider: meta.oidc!.providerName })}</p>
        </div>
      ) : null}
    </div>
  );
}

/** Changes that an ended session left behind. They exist nowhere else. */
function UnsentNotice() {
  const { lunara, state: { unsent }, t } = useLunara();
  const [discarding, setDiscarding] = useState(false);
  if (!unsent) return null;
  const { count, username } = unsent;
  return (
    <section class="notice">
      <p>{t('unsentWaiting', { count, name: username })}</p>
      <Button kind="quiet" class="fit" onClick={() => setDiscarding(true)}>{t('unsentDiscard')}</Button>
      {discarding ? (
        <ConfirmDialog
          title={t('unsentDiscardTitle', { count })} text={t('unsentDiscardHelp')} confirm={t('delete')} dismiss={t('keep')}
          onConfirm={() => lunara.account.discardUnsent()} onClose={() => setDiscarding(false)}
        />
      ) : null}
    </section>
  );
}

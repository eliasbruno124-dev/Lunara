import type { ComponentChildren } from 'preact';
import { useState } from 'preact/hooks';
import type { Language } from '../types';
import { useLunara } from '../ui/context';
import { Button } from '../ui/controls';
import { useArrival } from '../ui/focus';
import { BrandMark } from '../ui/icon';
import { AcceptInvitation } from './entry/accept-invitation';
import { JoinForm } from './entry/join-form';
import { SetupForm } from './entry/setup-form';
import { SignInForm } from './entry/sign-in-form';
import { VaultForm } from './entry/vault-form';

/** Everything before the first screen: sign in, set up, follow an invitation or open the vault. */
export function Welcome() {
  const { lunara, state, t } = useLunara();
  const { entry, invitationCode, localMode, meta, user, vaultExists } = state;
  const [joining, setJoining] = useState(invitationCode !== null);
  // A new server cannot have invitations yet, so setting it up comes first.
  const form = user ? 'accept' : entry === 'local' ? 'vault' : meta?.setupRequired ? 'setup' : joining ? 'join' : 'sign-in';
  useArrival(form);
  const choose = (next: 'server' | 'local') => lunara.store.update({ entry: next, entryProblem: null });

  if (form === 'accept') return <Frame><AcceptInvitation /></Frame>;
  if (form === 'setup') return <Frame><SetupForm /></Frame>;
  if (form === 'vault') {
    return (
      <Frame>
        <VaultForm />
        {localMode ? null : <Button kind="quiet" onClick={() => choose('server')}>{t('useServer')}</Button>}
      </Frame>
    );
  }
  return (
    <Frame>
      {form === 'join' ? <JoinForm onSignIn={() => setJoining(false)} /> : <SignInForm onJoin={() => setJoining(true)} />}
      <section class="entry-alternative">
        <h2 class="label">{t('withoutAccount')}</h2>
        <p class="muted">{t(vaultExists ? 'withoutAccountExisting' : 'withoutAccountHelp')}</p>
        <Button onClick={() => choose('local')}>{t(vaultExists ? 'openVault' : 'useBrowserOnly')}</Button>
      </section>
    </Frame>
  );
}

function Frame({ children }: { children: ComponentChildren }) {
  const { language, lunara, t } = useLunara();
  const other: { language: Language; label: string } = language === 'de'
    ? { language: 'en', label: 'English' }
    : { language: 'de', label: 'Deutsch' };
  return (
    <div class="entry">
      <header class="entry-head">
        <p class="brand"><BrandMark /><span>Lunara</span></p>
        <Button kind="quiet" onClick={() => lunara.setLanguage(other.language)}>
          <span lang={other.language}>{other.label}</span>
        </Button>
      </header>
      <SampleCycle />
      <main id="main-content" class="entry-main" tabIndex={-1}>{children}</main>
      <footer class="small muted"><p>{t('medicalLimits')}</p></footer>
    </div>
  );
}

/** Decoration: a cycle the way Lunara draws it, recorded days filled and estimated ones hatched. */
function SampleCycle() {
  return (
    <div class="strip-days entry-strip" aria-hidden="true">
      {Array.from({ length: 28 }, (_, day) => (
        <span key={day} class={`strip-day ${day < 5 ? 'recorded' : day >= 24 ? 'ahead expected' : day < 14 ? '' : 'ahead'}`} />
      ))}
    </div>
  );
}

export function Splash() {
  const { t } = useLunara();
  return (
    <main class="splash" aria-busy="true">
      <BrandMark size={56} />
      <p class="visually-hidden">{t('loading')}</p>
    </main>
  );
}

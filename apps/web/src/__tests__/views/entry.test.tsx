// @vitest-environment happy-dom
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import type { MetaResponse } from '../../types';
import { freshBrowser, openApp, setOnline, setToday, signedIn } from '../support/browser';
import { stored } from '../support/database';
import { PASSWORD, type FakeServer } from '../support/fake-server';
import { Screen } from '../support/screen';

const CODE = 'ABCD2345';
const PROVIDER: Partial<MetaResponse> = {
  registrationEnabled: true, authenticationMethods: ['PASSWORD', 'OIDC'], primaryAuthenticationMethod: 'OIDC',
  oidc: {
    providerName: 'Authentik', issuer: 'https://id.example.test/application/o/lunara/', audience: 'lunara', clientId: 'lunara-web',
    discoveryUrl: 'https://id.example.test/application/o/lunara/.well-known/openid-configuration', scopes: ['openid', 'offline_access'],
    enrollment: { registration: true, invitation: true, localPasswordRequired: false, createIfMissingRequired: true },
  },
};

let server: FakeServer;
let screen: Screen | null = null;

beforeEach(async () => {
  setToday('2026-12-22');
  server = await freshBrowser();
});

afterEach(() => {
  screen?.close();
  vi.restoreAllMocks();
  vi.useRealTimers();
});

async function show(lunara: Awaited<ReturnType<typeof openApp>>) {
  screen = await new Screen(lunara).open();
  return screen;
}

describe('signing in', () => {
  it('opens the account and forgets a wrong password', async () => {
    const screen = await show(await openApp());
    expect(screen.heading).toBe('Sign in');
    await screen.type('Username', 'alex');
    await screen.type('Password', 'wrong');
    await screen.press('Sign in');
    expect(screen.text).toContain('The username or password is wrong.');
    expect(screen.field('Password').value).toBe('');
    await screen.type('Password', PASSWORD);
    await screen.press('Sign in');
    expect(screen.heading).toBe('No period recorded yet');
  });

  it('puts the provider first where it is the usual way in', async () => {
    Object.assign(server.meta, PROVIDER);
    const screen = await show(await openApp());
    const buttons = screen.names('main button');
    expect(buttons.indexOf('Sign in with Authentik')).toBeLessThan(buttons.indexOf('Sign in'));
    expect(screen.button('Sign in with Authentik').className).toContain('primary');
    expect(screen.button('Sign in').className).not.toContain('primary');
  });

  it('accepts every username the server accepts', async () => {
    const screen = await show(await openApp());
    await screen.press('I have an invitation');
    // Browsers compile the attribute with the v flag and match it against the whole value.
    const pattern = new RegExp(`^(?:${screen.field('Username').pattern})$`, 'v');
    expect(['alex', 'Jürgen', 'k.2-x_y'].filter((name) => !pattern.test(name))).toEqual([]);
    expect(['.alex', 'jo hn', 'a@b'].filter((name) => pattern.test(name))).toEqual([]);
  });

  it('speaks both languages before anybody is signed in', async () => {
    const screen = await show(await openApp());
    await screen.press('Deutsch');
    expect(screen.heading).toBe('Anmelden');
    expect(document.documentElement.lang).toBe('de');
    await screen.press('English');
    expect(screen.heading).toBe('Sign in');
  });
});

describe('an account at the provider', () => {
  it('is only connected with the password of the Lunara account', async () => {
    Object.assign(server.meta, PROVIDER);
    const lunara = await signedIn();
    lunara.store.update({ pendingProviderLink: { token: 'synthetic-provider-token', userId: 'alex-id', receivedAt: Date.now() } });
    lunara.navigation.go('settings', { section: 'account' });
    const screen = await show(lunara);
    expect(screen.text).toContain('Enter your Lunara password to show that this Authentik account belongs to you.');
    await screen.type('Lunara password', 'wrong');
    await screen.press('Connect');
    expect(screen.text).toContain('That did not work. Check the password.');
    expect(lunara.store.state.providerLinked.value).toBe(false);
    await screen.type('Lunara password', PASSWORD);
    await screen.press('Connect');
    expect(screen.text).toContain('You can also sign in with Authentik.');
    expect(JSON.stringify(await stored('settings'))).not.toContain('synthetic-provider-token');
  });

  it('has to come back to the provider after five minutes', async () => {
    Object.assign(server.meta, PROVIDER);
    const lunara = await signedIn();
    const receivedAt = Date.now() - 5 * 60_000 - 1;
    lunara.store.update({ pendingProviderLink: { token: 'synthetic-provider-token', userId: 'alex-id', receivedAt } });
    lunara.navigation.go('settings', { section: 'account' });
    const screen = await show(lunara);
    await screen.type('Lunara password', PASSWORD);
    await screen.press('Connect');
    expect(server.count('POST /api/v1/auth/oidc/link')).toBe(0);
    expect(screen.text).toContain('That took too long. Start the connection again.');
    expect(screen.names('button')).toContain('Connect with Authentik');
  });
});

describe('changes of an ended session', () => {
  it('are announced and only deleted after a second question', async () => {
    const lunara = await signedIn();
    setOnline(false);
    await lunara.periods.add('2026-12-01');
    setOnline(true);
    server.revokeSessions();
    await lunara.data.update();
    const screen = await show(lunara);
    expect(screen.text).toContain('Your session has ended. Sign in again.');
    expect(screen.text).toContain('One change by alex is not on the server yet.');
    await screen.press('Delete now');
    expect(screen.names('dialog')).toEqual(['Delete this change?']);
    await screen.press('Keep');
    await expect(stored('mutations')).resolves.toHaveLength(1);
    await screen.press('Delete now');
    await screen.press('Delete');
    await expect(stored('mutations')).resolves.toEqual([]);
    expect(screen.text).not.toContain('One change by alex');
  });
});

describe('a new server', () => {
  it('starts with the first account and names the place of the setup code', async () => {
    server.meta.setupRequired = true;
    const screen = await show(await openApp());
    expect(screen.heading).toBe('Create the first account');
    expect(screen.text).toContain('Printed in the server log: docker compose logs lunara');
    expect(screen.names('button')).not.toContain('I have an invitation');
  });
});

describe('an invitation link', () => {
  it('leads to a new partner account and leaves the address at once', async () => {
    history.replaceState(null, '', `/#invite=${CODE}`);
    const screen = await show(await openApp());
    expect(window.location.hash).toBe('');
    expect(screen.heading).toBe('Create a partner account');
    expect(screen.field('Invitation code').value).toBe(CODE);
  });

  it('asks an existing account before it becomes the partner', async () => {
    await signedIn('kim');
    history.replaceState(null, '', `/#invite=${CODE}`);
    const lunara = await openApp();
    const screen = await show(lunara);
    expect(screen.heading).toBe('Accept the invitation');
    expect(screen.text).toContain('You are signed in as Kim.');
    expect(server.count('POST /api/v1/household/invitations/accept')).toBe(0);
    await screen.press('Accept');
    expect(lunara.store.state.user).toMatchObject({ username: 'kim', role: 'PARTNER' });
    expect(screen.heading).toBe('No cycle data');
  });

  it('can be put aside', async () => {
    await signedIn('kim');
    history.replaceState(null, '', `/#invite=${CODE}`);
    const screen = await show(await openApp());
    await screen.press('Discard invitation');
    expect(screen.heading).toBe('No period recorded yet');
    expect(sessionStorage.length).toBe(0);
  });
});

describe('the vault', () => {
  it('needs a passphrase that was typed twice', async () => {
    const screen = await show(await openApp());
    await screen.press('Use in this browser only');
    expect(screen.text).toContain('Without the passphrase nobody can read the entries, not even you.');
    await screen.type('Passphrase', 'synthetic passphrase');
    await screen.type('Repeat passphrase', 'synthetic passphrasE');
    await screen.press('Start');
    expect(screen.text).toContain('The two passphrases differ.');
    await screen.type('Repeat passphrase', 'synthetic passphrase');
    await screen.press('Start');
    await vi.waitFor(() => expect(screen.heading).toBe('No period recorded yet'), { timeout: 5_000 });
    expect(screen.text).toContain('or a backup from Lunara?');
    await screen.press('Lock');
    expect(screen.heading).toBe('Unlock');
  });
});

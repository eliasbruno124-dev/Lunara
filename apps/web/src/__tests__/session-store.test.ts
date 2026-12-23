import 'fake-indexeddb/auto';
import { beforeEach, describe, expect, it } from 'vitest';
import { secretStore } from '../db';
import { BrowserSessionStore, type SessionTokens } from '../session-store';

const RECORD = 'refresh-token-v1';

const tokens = (name = 'synthetic'): SessionTokens => ({
  accessToken: `${name}-access`, refreshToken: `${name}-refresh`, renewalId: `${name}-renewal`, userId: 'alex-id', validFrom: 1, validUntil: 2,
});

/** Rewrites the stored record the way an earlier version wrote it. */
async function storeAsBefore(contents: object, details: object = {}): Promise<void> {
  const key = await secretStore.get<CryptoKey>('refresh-key-v1');
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const ciphertext = await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, key!, new TextEncoder().encode(JSON.stringify(contents)));
  await secretStore.put(RECORD, { version: 1, iv: Array.from(iv), ciphertext: Array.from(new Uint8Array(ciphertext)), ...details });
}

describe('the stored session', () => {
  const store = new BrowserSessionStore();
  beforeEach(async () => {
    await secretStore.delete(RECORD);
    await store.save(tokens());
  });

  it('comes back as it was, without a readable token in the browser', async () => {
    await expect(store.load()).resolves.toEqual(tokens());
    const record = await secretStore.get<{ ciphertext: number[] }>(RECORD);
    expect(new TextDecoder().decode(new Uint8Array(record!.ciphertext))).not.toContain('synthetic');
    expect(JSON.stringify(record)).not.toContain('refreshToken');
  });

  it('is only replaced or removed by a tab that knows what is in there', async () => {
    await expect(store.replace(tokens('other'), tokens('next'))).resolves.toBe(false);
    await expect(store.remove(tokens('other'))).resolves.toBe(false);
    await expect(store.load()).resolves.toEqual(tokens());

    await expect(store.replace(tokens(), tokens('next'))).resolves.toBe(true);
    await expect(store.remove(tokens())).resolves.toBe(false);
    await expect(store.remove(tokens('next'))).resolves.toBe(true);
    await expect(store.load()).resolves.toBeNull();
    await expect(store.replace(tokens('next'), tokens())).resolves.toBe(false);
  });

  it('of an earlier version gets a renewal id that lasts, and is renewed before its first use', async () => {
    await storeAsBefore({ refreshToken: 'earlier-refresh', accessToken: 'earlier-access' });
    const upgraded = await store.load();
    expect(upgraded).toMatchObject({ refreshToken: 'earlier-refresh', accessToken: 'earlier-access', userId: null, validUntil: 0 });
    expect(upgraded!.renewalId).toMatch(/^[0-9a-f-]{36}$/u);
    await expect(store.load()).resolves.toEqual(upgraded);
  });

  it('is forgotten if nobody can read it any more', async () => {
    await secretStore.put(RECORD, { version: 1, iv: Array.from(new Uint8Array(12)), ciphertext: [1, 2, 3] });
    await expect(store.load()).resolves.toBeNull();
    await expect(secretStore.get(RECORD)).resolves.toBeUndefined();
  });
});

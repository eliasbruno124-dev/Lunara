import { requestResult, transact } from './db';

const KEY_NAME = 'refresh-key-v1';
const TOKEN_NAME = 'refresh-token-v1';

/** The session with an identity provider. Its access token opens the proxy in front of Lunara. */
export interface ProviderSession {
  accessToken: string;
  refreshToken: string;
  tokenEndpoint: string;
  clientId: string;
}

export interface SessionTokens {
  accessToken: string;
  refreshToken: string;
  /**
   * Names the one renewal this refresh token is good for. The server repeats its answer for a
   * known id, so a renewal whose answer was lost can be sent again instead of ending the session.
   */
  renewalId: string;
  /** Whose session it is. Versions before 1.7.0 did not store that. */
  userId: string | null;
  /** The time in which all access tokens are valid. If it is unknown, they are renewed first. */
  validFrom: number;
  validUntil: number;
  oidc?: ProviderSession;
}

/** The tokens are encrypted. The id is readable, it tells two records apart. */
interface StoredSession {
  version: 1;
  iv: number[];
  ciphertext: number[];
  /** Missing in records of versions before 1.7.0. */
  renewalId?: string;
}

/** All tabs share one record, so nobody changes it without knowing what it holds. */
export interface SessionStore {
  load(): Promise<SessionTokens | null>;
  /** Stores the tokens of a new sign-in, whatever was there before. */
  save(tokens: SessionTokens): Promise<void>;
  /** Stores renewed tokens. False if the record is no longer the one that was renewed. */
  replace(previous: SessionTokens, next: SessionTokens): Promise<boolean>;
  /** Removes the record. False if it is no longer the same one. */
  remove(tokens: SessionTokens): Promise<boolean>;
}

async function seal(tokens: SessionTokens): Promise<{ key: CryptoKey; record: StoredSession }> {
  const key = await crypto.subtle.generateKey({ name: 'AES-GCM', length: 256 }, false, ['encrypt', 'decrypt']);
  const iv = crypto.getRandomValues(new Uint8Array(12));
  const plaintext = new TextEncoder().encode(JSON.stringify(tokens));
  const ciphertext = await crypto.subtle.encrypt({ name: 'AES-GCM', iv }, key, plaintext);
  return {
    key,
    record: {
      version: 1,
      iv: Array.from(iv),
      ciphertext: Array.from(new Uint8Array(ciphertext)),
      renewalId: tokens.renewalId,
    },
  };
}

async function open(key: CryptoKey, { iv, ciphertext }: StoredSession): Promise<SessionTokens> {
  const plaintext = await crypto.subtle.decrypt({ name: 'AES-GCM', iv: new Uint8Array(iv) }, key, new Uint8Array(ciphertext));
  const stored = JSON.parse(new TextDecoder().decode(plaintext)) as Partial<SessionTokens>;
  if (!stored.accessToken || !stored.refreshToken) throw new Error('Incomplete session record');
  return {
    accessToken: stored.accessToken,
    refreshToken: stored.refreshToken,
    renewalId: stored.renewalId ?? crypto.randomUUID(),
    userId: stored.userId ?? null,
    validFrom: stored.validFrom ?? 0,
    validUntil: stored.validUntil ?? 0,
    ...(stored.oidc ? { oidc: stored.oidc } : {}),
  };
}

export class BrowserSessionStore implements SessionStore {
  async load(): Promise<SessionTokens | null> {
    const [key, record] = await transact(['secrets'], 'readonly', ({ secrets }) => Promise.all([
      requestResult<CryptoKey | undefined>(secrets.get(KEY_NAME)),
      requestResult<StoredSession | undefined>(secrets.get(TOKEN_NAME)),
    ]));
    if (!record) return null;
    let tokens: SessionTokens;
    try {
      if (!key || record.version !== 1) throw new Error('Unreadable session record');
      tokens = await open(key, record);
    } catch {
      await this.change(record.renewalId, null);
      return null;
    }
    // An id only helps if the next attempt finds the same one, also after a reload.
    if (!record.renewalId && !(await this.change(undefined, tokens))) return this.load();
    return tokens;
  }

  async save(tokens: SessionTokens): Promise<void> {
    await this.change('any', tokens);
  }

  replace(previous: SessionTokens, next: SessionTokens): Promise<boolean> {
    return this.change(previous.renewalId, next);
  }

  remove({ renewalId }: SessionTokens): Promise<boolean> {
    return this.change(renewalId, null);
  }

  /** Every record has a key of its own, and both change in the same step. */
  private async change(expectedId: string | undefined, tokens: SessionTokens | null): Promise<boolean> {
    const next = tokens && await seal(tokens);
    return transact(['secrets'], 'readwrite', async ({ secrets }) => {
      const current = await requestResult<StoredSession | undefined>(secrets.get(TOKEN_NAME));
      if (expectedId !== 'any' && (!current || current.renewalId !== expectedId)) return false;
      if (next) {
        secrets.put(next.key, KEY_NAME);
        secrets.put(next.record, TOKEN_NAME);
      } else {
        secrets.delete(KEY_NAME);
        secrets.delete(TOKEN_NAME);
      }
      return true;
    });
  }
}

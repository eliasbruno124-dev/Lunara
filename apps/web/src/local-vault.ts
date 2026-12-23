import {
  validatePortablePlaintext,
  type PortableBackupExtras,
  type PortablePlaintext,
} from './backup';
import { base64ToBytes, bytesToBase64, ownedBuffer } from './bytes';
import type { PeriodEvent } from './types';

const FORMAT = 'lunara-local-vault';
const VERSION = 1;
const ITERATIONS = 600_000;
const MAX_VAULT_BYTES = 16 * 1024 * 1024;
const AAD = new TextEncoder().encode(`${FORMAT}:v${VERSION}`);

export interface LocalVaultEnvelope {
  format: typeof FORMAT;
  version: typeof VERSION;
  kdf: {
    name: 'PBKDF2-HMAC-SHA256';
    iterations: typeof ITERATIONS;
    salt: string;
  };
  cipher: {
    name: 'AES-256-GCM';
    iv: string;
  };
  ciphertext: string;
}

export interface LocalVaultState {
  periods: PeriodEvent[];
  extras: PortableBackupExtras;
}

export function isValidVaultPassphrase(passphrase: string): boolean {
  const length = [...passphrase].length;
  return length >= 12 && length <= 128;
}

function assertPassphrase(passphrase: string): void {
  if (!isValidVaultPassphrase(passphrase)) {
    throw new Error('Vault passphrase must contain 12–128 Unicode code points');
  }
}

async function deriveKey(passphrase: string, salt: Uint8Array): Promise<CryptoKey> {
  const passphraseBytes = new TextEncoder().encode(passphrase);
  try {
    const material = await crypto.subtle.importKey(
      'raw',
      ownedBuffer(passphraseBytes),
      'PBKDF2',
      false,
      ['deriveKey'],
    );
    return await crypto.subtle.deriveKey(
      {
        name: 'PBKDF2',
        hash: 'SHA-256',
        salt: ownedBuffer(salt),
        iterations: ITERATIONS,
      },
      material,
      { name: 'AES-GCM', length: 256 },
      false,
      ['encrypt', 'decrypt'],
    );
  } finally {
    passphraseBytes.fill(0);
  }
}

function contentsOf({ periods, profile, settings, dailyLogs }: PortablePlaintext): LocalVaultState {
  return { periods, extras: { profile, settings, dailyLogs } };
}

/** Nothing that could not be opened again is ever encrypted. */
function normalized({ periods, extras: { profile, settings, dailyLogs } }: LocalVaultState): PortablePlaintext {
  return validatePortablePlaintext({
    schemaVersion: 1, product: 'Lunara', exportedAt: new Date().toISOString(), profile, settings, periods, dailyLogs,
  } satisfies PortablePlaintext);
}

interface EnvelopeBytes {
  salt: Uint8Array;
  iv: Uint8Array;
  ciphertext: Uint8Array;
}

function bytesOf(value: unknown): EnvelopeBytes {
  if (!value || typeof value !== 'object') throw new Error('Invalid local vault');
  const input = value as Partial<LocalVaultEnvelope>;
  if (
    input.format !== FORMAT ||
    input.version !== VERSION ||
    input.kdf?.name !== 'PBKDF2-HMAC-SHA256' ||
    input.kdf.iterations !== ITERATIONS ||
    input.cipher?.name !== 'AES-256-GCM' ||
    typeof input.kdf.salt !== 'string' ||
    typeof input.cipher.iv !== 'string' ||
    typeof input.ciphertext !== 'string'
  ) {
    throw new Error('Unsupported local vault');
  }
  if (new TextEncoder().encode(JSON.stringify(input)).byteLength > MAX_VAULT_BYTES) {
    throw new Error('Local vault is too large');
  }
  const salt = base64ToBytes(input.kdf.salt);
  const iv = base64ToBytes(input.cipher.iv);
  const ciphertext = base64ToBytes(input.ciphertext);
  if (salt.length !== 16 || iv.length !== 12 || ciphertext.length < 16) {
    throw new Error('Invalid local vault parameters');
  }
  return { salt, iv, ciphertext };
}

async function decrypt(key: CryptoKey, { iv, ciphertext }: EnvelopeBytes): Promise<LocalVaultState> {
  const plaintext = new Uint8Array(await crypto.subtle.decrypt(
    { name: 'AES-GCM', iv: ownedBuffer(iv), additionalData: ownedBuffer(AAD) },
    key,
    ownedBuffer(ciphertext),
  ));
  try {
    const text = new TextDecoder('utf-8', { fatal: true }).decode(plaintext);
    return contentsOf(validatePortablePlaintext(JSON.parse(text)));
  } finally {
    plaintext.fill(0);
  }
}

async function encrypt(key: CryptoKey, salt: Uint8Array, state: LocalVaultState): Promise<LocalVaultEnvelope> {
  const plaintext = new TextEncoder().encode(JSON.stringify(normalized(state)));
  try {
    if (plaintext.byteLength > MAX_VAULT_BYTES - 1024) throw new Error('Local vault plaintext is too large');
    const iv = crypto.getRandomValues(new Uint8Array(12));
    const ciphertext = await crypto.subtle.encrypt(
      { name: 'AES-GCM', iv, additionalData: ownedBuffer(AAD) },
      key,
      plaintext,
    );
    return {
      format: FORMAT,
      version: VERSION,
      kdf: { name: 'PBKDF2-HMAC-SHA256', iterations: ITERATIONS, salt: bytesToBase64(salt) },
      cipher: { name: 'AES-256-GCM', iv: bytesToBase64(iv) },
      ciphertext: bytesToBase64(new Uint8Array(ciphertext)),
    };
  } finally {
    plaintext.fill(0);
  }
}

/**
 * Holds the non-extractable vault key only while the page is unlocked. Neither
 * this key nor the passphrase is ever written to IndexedDB or localStorage.
 */
export class LocalVaultSession {
  private open: { key: CryptoKey; salt: Uint8Array } | null = null;

  get unlocked(): boolean {
    return this.open !== null;
  }

  async create(passphrase: string, state: LocalVaultState): Promise<LocalVaultEnvelope> {
    assertPassphrase(passphrase);
    const salt = crypto.getRandomValues(new Uint8Array(16));
    const key = await deriveKey(passphrase, salt);
    const envelope = await encrypt(key, salt, state);
    this.open = { key, salt };
    return envelope;
  }

  async unlock(passphrase: string, envelope: unknown): Promise<LocalVaultState> {
    assertPassphrase(passphrase);
    const bytes = bytesOf(envelope);
    const key = await deriveKey(passphrase, bytes.salt);
    const state = await decrypt(key, bytes);
    this.open = { key, salt: bytes.salt };
    return state;
  }

  /** Reads what another tab has stored. Fails if that is a new vault with another passphrase. */
  async read(envelope: unknown): Promise<LocalVaultState> {
    return decrypt(this.current().key, bytesOf(envelope));
  }

  async seal(state: LocalVaultState): Promise<LocalVaultEnvelope> {
    const { key, salt } = this.current();
    return encrypt(key, salt, state);
  }

  lock(): void {
    this.open = null;
  }

  private current(): { key: CryptoKey; salt: Uint8Array } {
    if (!this.open) throw new Error('Local vault is locked');
    return this.open;
  }
}

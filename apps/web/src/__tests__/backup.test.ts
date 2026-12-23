import { afterEach, describe, expect, it, vi } from 'vitest';
import {
  decryptPortableBackup,
  decryptPortablePayload,
  defaultPortableExtras,
  encryptPortableBackup,
  validatePortablePlaintext,
  WrongPassphraseError,
  type PortableDailyLog,
} from '../backup';
import type { PeriodEvent } from '../types';

const PASSPHRASE = 'correct horse battery';
const EXPORTED_AT = '2026-08-25T10:00:00.000Z';

const july: PeriodEvent = {
  id: '123e4567-e89b-42d3-a456-426614174000', startDate: '2026-07-18', endDate: '2026-07-22', source: 'MANUAL',
  createdAt: '2026-07-18T10:00:00.000Z', updatedAt: '2026-07-22T10:00:00.000Z', version: 1,
};

const log: PortableDailyLog = {
  id: '323e4567-e89b-42d3-a456-426614174000', localDate: '2026-07-18', flowLevel: null, painLevel: 3, mood: null, energy: null,
  sleepQuality: null, bodyTemperature: null, symptomsJson: '["cramps"]', encryptedNote: null,
  createdAt: '2026-07-18T10:00:00.000Z', updatedAt: '2026-07-18T10:00:00.000Z', version: 1,
};

const contents = (periods: PeriodEvent[], dailyLogs: PortableDailyLog[] = []) =>
  ({ ...defaultPortableExtras(), schemaVersion: 1, product: 'Lunara', exportedAt: EXPORTED_AT, periods, dailyLogs });

const seal = async (periods: PeriodEvent[], dailyLogs: PortableDailyLog[] = []) =>
  JSON.stringify(await encryptPortableBackup(periods, PASSPHRASE, { ...defaultPortableExtras(), dailyLogs }));

afterEach(() => vi.useRealTimers());

describe('an encrypted backup', () => {
  it('has the parameters that Android expects and comes back complete', async () => {
    const serialized = await seal([july], [log]);
    expect(JSON.parse(serialized)).toMatchObject({
      format: 'lunara-portable-backup', version: 1,
      kdf: { name: 'PBKDF2-HMAC-SHA256', iterations: 310_000 }, cipher: { name: 'AES-256-GCM' },
    });
    for (const secret of ['2026-07-18', 'cramps']) expect(serialized).not.toContain(secret);
    await expect(decryptPortableBackup(serialized, PASSPHRASE)).resolves.toMatchObject({
      schemaVersion: 1, product: 'Lunara', ...defaultPortableExtras(), periods: [july], dailyLogs: [log],
    });
  });

  it('of Android opens with the same passphrase', async () => {
    const vector = '{"format":"lunara-portable-backup","version":1,"kdf":{"name":"PBKDF2-HMAC-SHA256","iterations":310000,"salt":"AAECAwQFBgcICQoLDA0ODw=="},"cipher":{"name":"AES-256-GCM","iv":"EBESExQVFhcYGRob"},"ciphertext":"xPAznaEyiz2TBpZXbvL9pQKKfE2guAEPYukqQgzWbxfm9H3C7lMC4+L7LO/MYK91GQZ6DPBj"}';
    await expect(decryptPortablePayload(vector, 'Lunara 🔒 Backup sicher')).resolves.toBe('{"schemaVersion":1,"product":"Lunara"}');
  });

  it('needs a passphrase of twelve characters', async () => {
    await expect(encryptPortableBackup([july], 'too short')).rejects.toThrow(/12/u);
  });

  it('tells a wrong passphrase apart from a file that is no backup', async () => {
    const serialized = await seal([july]);
    for (const passphrase of ['totally wrong phrase', 'too short', '']) {
      await expect(decryptPortableBackup(serialized, passphrase)).rejects.toThrow(WrongPassphraseError);
    }
    for (const file of ['', '{}', 'not even JSON', JSON.stringify({ ...JSON.parse(serialized), version: 2 })]) {
      const failure = await decryptPortableBackup(file, PASSPHRASE).catch((error: unknown) => error);
      expect(failure).toBeInstanceOf(Error);
      expect(failure).not.toBeInstanceOf(WrongPassphraseError);
    }
  });

  it('that somebody has changed does not open', async () => {
    const envelope = JSON.parse(await seal([july]));
    const [first, ...rest] = envelope.ciphertext;
    envelope.ciphertext = [first === 'A' ? 'B' : 'A', ...rest].join('');
    await expect(decryptPortableBackup(JSON.stringify(envelope), PASSPHRASE)).rejects.toThrow(WrongPassphraseError);
  });

  it('may come from a place where it is tomorrow already, but not from further ahead', async () => {
    vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-07-22T12:00:00') });
    const later = (endDate: string) => seal([{ ...july, endDate }]);
    await expect(decryptPortableBackup(await later('2026-07-23'), PASSPHRASE)).resolves.toMatchObject({ periods: [{ endDate: '2026-07-23' }] });
    await expect(decryptPortableBackup(await later('2026-07-24'), PASSPHRASE)).rejects.toThrow('future');
    await expect(decryptPortableBackup(await seal([july], [{ ...log, localDate: '2026-07-24' }]), PASSPHRASE)).rejects.toThrow('future');
  });
});

describe('the contents of a backup', () => {
  it('may leave out empty fields, as Android does', () => {
    const { typicalCycleLength: _cycle, typicalPeriodLength: _period, lutealLength: _luteal, ...profile } = defaultPortableExtras().profile;
    const { endDate: _end, ...ongoing } = july;
    const { flowLevel: _flow, painLevel: _pain, mood: _mood, energy: _energy, sleepQuality: _sleep, bodyTemperature: _temperature, encryptedNote: _note, ...bare } = log;
    const complete = validatePortablePlaintext({ ...contents([]), profile, periods: [ongoing], dailyLogs: [bare] });
    expect(complete.profile).toEqual(defaultPortableExtras().profile);
    expect(complete.periods).toEqual([{ ...july, endDate: null }]);
    expect(complete.dailyLogs).toEqual([{ ...log, painLevel: null }]);
  });

  it('keep the newest version of an entry that is in there twice', () => {
    const newer = { ...july, endDate: '2026-07-23', version: 2 };
    expect(validatePortablePlaintext(contents([newer, july])).periods).toEqual([newer]);
  });

  it('never overlap, where an open period counts with its first five days', () => {
    const first = { ...july, startDate: '2026-07-01', endDate: null };
    const next = { ...first, id: '223e4567-e89b-42d3-a456-426614174000', startDate: '2026-07-06' };
    expect(validatePortablePlaintext(contents([next, first])).periods).toMatchObject([first, next]);
    expect(() => validatePortablePlaintext(contents([first, { ...next, startDate: '2026-07-05' }]))).toThrow(/overlap/iu);
  });

  it('have one daily log for each day', () => {
    const other = { ...log, id: '523e4567-e89b-42d3-a456-426614174000' };
    expect(() => validatePortablePlaintext(contents([], [log, other]))).toThrow('Duplicate');
  });

  it.each([
    ['a period that ends before it starts', { periods: [{ ...july, endDate: '2026-07-17' }] }], ['a date that does not exist', { periods: [{ ...july, startDate: '2026-02-30' }] }],
    ['another product', { product: 'Other' }], ['a later version', { schemaVersion: 2 }], ['pain beyond the scale', { dailyLogs: [{ ...log, painLevel: 11 }] }],
    ['an unknown mode', { profile: { ...defaultPortableExtras().profile, specialMode: 'OTHER' } }],
  ])('are refused with %s', (_, change) => {
    expect(() => validatePortablePlaintext({ ...contents([july]), ...change })).toThrow();
  });
});

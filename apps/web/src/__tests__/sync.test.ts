import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { AccountStorage, adoptAccount } from '../account-storage';
import { LunaraApi } from '../api';
import { StaleIdentityError } from '../identity-epoch';
import type { Outbox } from '../outbox';
import { sendChanges } from '../sync';
import type { PeriodEvent } from '../types';
import { emptyDatabase } from './support/database';
import { ALEX, FakeServer, KIM, PASSWORD } from './support/fake-server';

const SYNC = '/api/v1/sync';
const PATH = `POST ${SYNC}`;

let server: FakeServer;
let api: LunaraApi;
let storage: AccountStorage;

const send = (force = false) => sendChanges(api, storage, force);
const edit = <Result>(work: (outbox: Outbox) => Result) => storage.edit(work);
const outbox = async () => (await storage.read()).outbox;
const onServer = () => server.periods.get(ALEX.id)!;
const add = (id: string, startDate: string, endDate: string | null = null) => edit((queue) => queue.add({ id, startDate, endDate }));

/** A period that the server and the browser know. */
async function known(id: string, startDate: string, endDate: string | null = null): Promise<PeriodEvent> {
  const period = { id, startDate, endDate, version: 3 };
  onServer().push(period);
  await storage.keep({ periods: [...onServer()] });
  return period;
}

/** The answer to the next request gets lost, although the server has done its work. */
async function sendWithoutAnswer(): Promise<void> {
  server.loseAnswerOf = SYNC;
  await expect(send()).rejects.toMatchObject({ status: 0 });
}

/** Something that happens while the next request is under way. */
async function meanwhile(work: () => Promise<unknown>): Promise<void> {
  const release = server.hold(SYNC);
  const sending = send();
  await vi.waitFor(() => expect(server.count(PATH)).toBe(1));
  await work();
  release();
  await sending;
}

beforeEach(async () => {
  vi.useFakeTimers({ toFake: ['Date'], now: new Date('2026-12-01T12:00:00Z') });
  await emptyDatabase();
  server = new FakeServer();
  server.periods.set(ALEX.id, []);
  vi.stubGlobal('fetch', server.fetch);
  api = new LunaraApi('https://lunara.example.test', { onReplaced: vi.fn(), onEnded: vi.fn() });
  await api.login('alex', PASSWORD);
  await adoptAccount(ALEX);
  storage = new AccountStorage(ALEX, vi.fn());
});

afterEach(() => {
  vi.useRealTimers();
  vi.unstubAllGlobals();
});

describe('sending changes', () => {
  it('delivers all of them and remembers what the server made of them', async () => {
    await known('september', '2026-09-01');
    await add('october', '2026-10-01', '2026-10-05');
    await edit((queue) => queue.change('september', { endDate: '2026-09-04' }));
    await send();
    expect(onServer()).toMatchObject([{ id: 'september', endDate: '2026-09-04', version: 4 }, { id: 'october', version: 1 }]);
    const stored = await storage.read();
    expect(stored.outbox.changes).toEqual([]);
    expect(stored.outbox.periods).toMatchObject([{ id: 'october', version: 1 }, { id: 'september', version: 4 }]);
    expect(stored['last-sync']).toBe('2026-12-01T12:00:00.000Z');
  });

  it('asks nobody if there is nothing to send', async () => {
    await send();
    expect(server.count(PATH)).toBe(0);
    expect((await storage.read())['last-sync']).toBeUndefined();
  });

  it('sends a later correction after a lost answer without asking anybody', async () => {
    await add('october', '2026-10-01');
    await sendWithoutAnswer();
    await edit((queue) => queue.change('october', { endDate: '2026-10-05' }));
    await send(true);
    expect(onServer()).toMatchObject([{ id: 'october', endDate: '2026-10-05', version: 2 }]);
    expect((await outbox()).changes).toEqual([]);
  });

  it('deletes a period although the answers to its creation and its correction got lost', async () => {
    await add('october', '2026-10-01');
    await sendWithoutAnswer();
    await edit((queue) => queue.change('october', { endDate: '2026-10-05' }));
    await edit((queue) => queue.remove('october'));
    await send(true);
    expect(onServer()).toEqual([]);
    await expect(outbox()).resolves.toMatchObject({ changes: [], periods: [] });
  });

  it('gives a tab that is closed before the answer no second period', async () => {
    await add('october', '2026-10-01');
    // The next tab finds the change as the previous one has marked it.
    server.hold(SYNC);
    void send().catch(() => undefined);
    await vi.waitFor(() => expect(server.count(PATH)).toBe(1));
    await edit((queue) => queue.change('october', { endDate: '2026-10-05' }));
    expect((await outbox()).changes).toHaveLength(2);
  });
});

describe('changes during a request', () => {
  it('to the same period follow right after it', async () => {
    await add('october', '2026-10-01');
    await meanwhile(() => edit((queue) => queue.change('october', { endDate: '2026-10-05' })));
    expect(onServer()).toMatchObject([{ endDate: '2026-10-05', version: 2 }]);
  });

  it('to one that waits are sent together with it', async () => {
    await add('september', '2026-09-01');
    await add('october', '2026-10-01');
    await meanwhile(() => edit((queue) => queue.change('october', { endDate: '2026-10-05' })));
    expect(server.count(PATH)).toBe(2);
    expect(onServer()).toMatchObject([{ endDate: '2026-10-05', version: 1 }, { id: 'september' }]);
  });

  it('of another tab that delivers the same one end without a failure', async () => {
    await add('october', '2026-10-01');
    await meanwhile(() => edit((queue) => queue.discard('october')));
    await expect(outbox()).resolves.toMatchObject({ changes: [], periods: [{ id: 'october', version: 1 }] });
  });

  it('do not reach the account that has signed in meanwhile', async () => {
    await add('october', '2026-10-01');
    const release = server.hold(SYNC);
    const sending = expect(send()).rejects.toThrow(StaleIdentityError);
    await vi.waitFor(() => expect(server.count(PATH)).toBe(1));
    await adoptAccount(KIM);
    release();
    await sending;
    const { outbox: queue, ...copies } = await new AccountStorage(KIM, vi.fn()).read();
    expect(queue.periods).toEqual([]);
    expect(copies['sync-cursor']).toBeUndefined();
  });
});

describe('an outage', () => {
  it.each(['offline', 'proxy', 429, 500, 503] as const)('ends the run and leaves everything waiting (%s)', async (outage) => {
    await add('september', '2026-09-01');
    await add('october', '2026-10-01');
    server.outage = outage;
    await expect(send()).rejects.toThrow();
    const { changes, refused, waiting } = await outbox();
    expect(changes.map(({ attemptCount }) => attemptCount)).toEqual([1, 0]);
    expect({ refused, waiting }).toEqual({ refused: [], waiting: 2 });
    server.outage = null;
    await send(true);
    expect(onServer()).toHaveLength(2);
  });

  it('is also an answer that does not confirm the change', async () => {
    await add('october', '2026-10-01');
    const answer = { cursor: '1', hasMore: false, results: [], changes: [] };
    await expect(sendChanges({ sync: () => Promise.resolve(answer) }, storage)).rejects.toMatchObject({ status: 502 });
    await expect(outbox()).resolves.toMatchObject({ waiting: 1, changes: [{ attemptCount: 1 }] });
  });

  it('is waited for as long as it takes', async () => {
    await add('october', '2026-10-01');
    server.outage = 503;
    for (let attempt = 0; attempt < 20; attempt += 1) await expect(send(true)).rejects.toThrow();
    expect((await outbox()).refused).toEqual([]);
    await expect(send()).resolves.toBeUndefined();
    server.outage = null;
    vi.setSystemTime(Date.now() + 5 * 60_000);
    await send();
    expect(onServer()).toHaveLength(1);
  });

  it('that is the end of the session does not count as an attempt', async () => {
    await add('october', '2026-10-01');
    server.revokeSessions();
    await expect(send()).rejects.toMatchObject({ status: 401 });
    expect((await outbox()).changes).toMatchObject([{ sent: true, attemptCount: 0 }]);
  });
});

describe('a change that the server refuses', () => {
  it('waits for a decision, while the others go on', async () => {
    const { id } = await known('september', '2026-09-01');
    onServer()[0]!.version = 9;
    await edit((queue) => queue.change(id, { endDate: '2026-09-04' }));
    await add('october', '2026-10-01');
    await send();
    expect(onServer()).toMatchObject([{ id: 'october' }, { id: 'september', endDate: null }]);
    expect((await outbox()).refused).toMatchObject([{ id, reason: 'CHANGED', endDate: '2026-09-04' }]);

    await edit((queue) => queue.sendAgain(id));
    await send();
    expect(onServer()).toContainEqual(expect.objectContaining({ id, endDate: '2026-09-04', version: 10 }));
  });

  it.each([
    ['SAME_DATE', { id: 'new', startDate: '2026-09-01', endDate: '2026-09-03' }],
    ['OVERLAP', { id: 'new', startDate: '2026-09-02', endDate: '2026-09-03' }],
    ['FUTURE_DATE', { id: 'new', startDate: '2026-12-03', endDate: null }],
  ])('comes with the reason for it (%s)', async (reason, period) => {
    await known('september', '2026-09-01', '2026-09-05');
    await edit((queue) => queue.add(period));
    await send();
    expect((await outbox()).refused).toEqual([{ ...period, deletes: false, reason }]);
  });

  it('because the period is gone is told apart from one that another device has changed', async () => {
    await known('september', '2026-09-01');
    server.periods.set(ALEX.id, []);
    await edit((queue) => queue.change('september', { endDate: '2026-09-04' }));
    await send();
    expect((await outbox()).refused).toMatchObject([{ reason: 'DELETED' }]);
  });

  it('by a server of version 1.6.1 is understood without a reason', async () => {
    await known('september', '2026-09-01');
    await edit((queue) => queue.change('september', { endDate: '2026-09-04' }));
    const respond = server.fetch;
    const refuseWith = (body: object) => vi.stubGlobal('fetch', (url: URL, init: RequestInit) =>
      (url.pathname === SYNC ? Promise.resolve(new Response(JSON.stringify({ statusCode: 409, ...body }), { status: 409 })) : respond(url, init)));

    refuseWith({ message: 'This mutation is already being processed; retry shortly' });
    await send();
    await expect(outbox()).resolves.toMatchObject({ waiting: 1, refused: [] });

    refuseWith({ message: 'Period entry was changed on another device', currentVersion: 6 });
    await send(true);
    expect((await outbox()).refused).toMatchObject([{ reason: 'CHANGED' }]);

    await edit((queue) => queue.sendAgain('september'));
    refuseWith({ message: 'Period entries must not overlap' });
    await send(true);
    expect((await outbox()).refused).toMatchObject([{ reason: 'UNKNOWN' }]);
  });
});

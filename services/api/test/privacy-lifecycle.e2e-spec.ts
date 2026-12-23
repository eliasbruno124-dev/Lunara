import 'reflect-metadata';
import { randomUUID } from 'node:crypto';
import { INestApplication, ValidationPipe } from '@nestjs/common';
import { Test } from '@nestjs/testing';
import {
  AuditEventType,
  PreferredLanguage,
  SessionAuthMethod,
  SpecialMode,
  UserRole,
} from '@prisma/client';
import request from 'supertest';
import { AppModule } from '../src/app.module.js';
import { AuthResponse, AuthService } from '../src/auth/auth.service.js';
import { PrismaService } from '../src/prisma/prisma.service.js';
import { RetentionService } from '../src/retention/retention.service.js';

const DAY_MS = 86_400_000;
const PRIVATE_NOTE = 'Synthetic private words';

describe('Data minimisation and check-ins (isolated PostgreSQL)', () => {
  let app: INestApplication;
  let prisma: PrismaService;
  let auth: AuthService;
  const households: string[] = [];
  const users: string[] = [];

  beforeAll(async () => {
    const database = new URL(process.env.DATABASE_URL ?? 'http://invalid').pathname;
    if (process.env.NODE_ENV !== 'test' || !/^\/lunara_(?:sync115_)?test(?:_\d+_\d+)?$/u.test(database)) {
      throw new Error('This suite requires NODE_ENV=test and a dedicated disposable test database');
    }
    const module = await Test.createTestingModule({ imports: [AppModule] }).compile();
    app = module.createNestApplication();
    app.useGlobalPipes(new ValidationPipe({ whitelist: true, forbidNonWhitelisted: true, transform: true }));
    await app.init();
    prisma = app.get(PrismaService);
    auth = app.get(AuthService);
  });

  afterEach(async () => {
    if (!prisma) return;
    await prisma.user.deleteMany({ where: { id: { in: users.splice(0) } } });
    await prisma.household.deleteMany({ where: { id: { in: households.splice(0) } } });
  });

  afterAll(async () => { await app?.close(); });

  async function couple(): Promise<{ tracker: AuthResponse; partner: AuthResponse }> {
    const household = await prisma.household.create({ data: { name: 'Synthetic lifecycle test' } });
    households.push(household.id);
    const member = async (role: UserRole, preferredLanguage: PreferredLanguage) => {
      const user = await prisma.user.create({
        data: { username: `lifecycle-${randomUUID()}`, displayName: 'Synthetic test', preferredLanguage },
      });
      users.push(user.id);
      await prisma.membership.create({ data: { userId: user.id, householdId: household.id, role } });
      if (role === UserRole.TRACKER) {
        await prisma.cycleProfile.create({ data: { userId: user.id } });
        await prisma.sharingSettings.create({ data: { ownerUserId: user.id, householdId: household.id } });
      }
      return auth.createAuthenticatedSession(
        prisma,
        { ...user, role, householdId: household.id },
        'Synthetic lifecycle device',
      );
    };
    return {
      tracker: await member(UserRole.TRACKER, PreferredLanguage.DE),
      partner: await member(UserRole.PARTNER, PreferredLanguage.EN),
    };
  }

  const as = (session: AuthResponse) => {
    const authorize = (call: request.Test) => call.set('Authorization', `Bearer ${session.accessToken}`);
    return {
      get: (path: string) => authorize(request(app.getHttpServer()).get(path)),
      post: (path: string, body: object = {}) => authorize(request(app.getHttpServer()).post(path)).send(body),
      patch: (path: string, body: object) => authorize(request(app.getHttpServer()).patch(path)).send(body),
      delete: (path: string) => authorize(request(app.getHttpServer()).delete(path)),
    };
  };

  it('never copies a note into the sync receipt and keeps a retry from hiding a later change', async () => {
    const { tracker } = await couple();
    const id = randomUUID();
    const localDate = new Date().toISOString().slice(0, 10);
    const mutation = {
      cursor: '0',
      mutations: [{
        clientMutationId: randomUUID(),
        entityType: 'DAILY_LOG',
        operation: 'UPSERT',
        payload: { id, localDate, painLevel: 7, customSymptoms: ['CRAMPS'], note: PRIVATE_NOTE },
      }],
    };
    const first = await as(tracker).post('/api/v1/sync', mutation).expect(201);
    expect(first.body.results[0].entity).toMatchObject({ id, note: PRIVATE_NOTE, version: 1 });

    const receipts = await prisma.idempotencyKey.findMany({
      where: { userId: tracker.user.id, path: '/api/v1/sync' },
    });
    expect(receipts.map((receipt) => receipt.responseBody)).toEqual([{
      clientMutationId: mutation.mutations[0]?.clientMutationId,
      entityType: 'DAILY_LOG',
      id,
      deleted: false,
    }]);

    const again = await as(tracker).post('/api/v1/sync', mutation).expect(201);
    expect(again.body.results[0].entity).toMatchObject({ id, painLevel: 7, version: 1 });

    const elsewhere = await as(tracker).post('/api/v1/sync', {
      cursor: '0',
      mutations: [{
        clientMutationId: randomUUID(),
        entityType: 'DAILY_LOG',
        operation: 'UPSERT',
        payload: { id, localDate, version: 1, painLevel: 3 },
      }],
    }).expect(201);
    // The first device is repeating its change and has read past the later one.
    const { cursor } = elsewhere.body as { cursor: string };
    const retry = await as(tracker).post('/api/v1/sync', { ...mutation, cursor }).expect(201);
    expect(retry.body.results).toEqual([{
      clientMutationId: mutation.mutations[0]?.clientMutationId, entityType: 'DAILY_LOG', id,
    }]);
    expect(retry.body.changes).toEqual([
      expect.objectContaining({
        entityId: id,
        entity: expect.objectContaining({ painLevel: 3, version: 2 }) as unknown,
      }),
    ]);
    expect(retry.body.cursor).toBe(cursor);
    expect(await prisma.dailyLog.count({ where: { userId: tracker.user.id } })).toBe(1);
  });

  it('gives a device everything again whose cursor lies beyond a restored backup', async () => {
    const { tracker } = await couple();
    const id = randomUUID();
    await as(tracker).post('/api/v1/periods', { id, startDate: '2026-07-01', endDate: '2026-07-05' }).expect(201);
    const { body } = await as(tracker).get('/api/v1/sync?cursor=999999999').expect(200);
    expect(body.changes).toEqual([expect.objectContaining({ entityId: id })]);
    const next = await as(tracker).get(`/api/v1/sync?cursor=${body.cursor}`).expect(200);
    expect(next.body).toMatchObject({ cursor: body.cursor, changes: [] });
  });

  it('takes a deletion for done when the entry has been cleaned up already', async () => {
    const { tracker } = await couple();
    const mutations = ['PERIOD', 'DAILY_LOG'].map((entityType) => ({
      clientMutationId: randomUUID(), entityType, operation: 'DELETE', payload: { id: randomUUID(), version: 3 },
    }));
    const { body } = await as(tracker).post('/api/v1/sync', { mutations }).expect(201);
    expect(body.results).toEqual(mutations.map(({ clientMutationId, entityType, payload }) => ({
      clientMutationId, entityType, id: payload.id, deleted: true,
    })));
  });

  it('says why an entry cannot be saved, and lets a device insist on its own version', async () => {
    const { tracker } = await couple();
    const send = (entityType: 'PERIOD' | 'DAILY_LOG', payload: object, operation = 'UPSERT') =>
      as(tracker).post('/api/v1/sync', {
        cursor: '0',
        mutations: [{ clientMutationId: randomUUID(), entityType, operation, payload }],
      });
    const period = { id: randomUUID(), startDate: '2026-04-01', endDate: '2026-04-05' };
    await send('PERIOD', period).expect(201);
    await send('PERIOD', { ...period, endDate: '2026-04-06', version: 1 }).expect(201);

    const overtaken = await send('PERIOD', { ...period, endDate: '2026-04-04', version: 1 }).expect(409);
    expect(overtaken.body).toEqual({
      statusCode: 409,
      error: 'Conflict',
      reason: 'CHANGED',
      message: 'Period entry was changed on another device',
      currentVersion: 2,
    });
    const { currentVersion } = overtaken.body as { currentVersion: number };
    const insisted = await send('PERIOD', { ...period, endDate: '2026-04-04', version: currentVersion }).expect(201);
    expect(insisted.body.results[0].entity).toMatchObject({ endDate: '2026-04-04', version: 3 });

    const other = { id: randomUUID(), startDate: '2026-04-01', endDate: '2026-04-02' };
    expect((await send('PERIOD', other).expect(409)).body.reason).toBe('SAME_DATE');
    expect((await send('PERIOD', { ...other, startDate: '2026-04-02' }).expect(409)).body.reason).toBe('OVERLAP');
    expect((await send('PERIOD', { ...other, startDate: '9999-12-30', endDate: null }).expect(400)).body.reason)
      .toBe('FUTURE_DATE');
    await send('PERIOD', { id: period.id, version: 3 }, 'DELETE').expect(201);
    expect((await send('PERIOD', { ...period, version: 3 }).expect(404)).body)
      .toMatchObject({ statusCode: 404, reason: 'DELETED' });

    const log = { id: randomUUID(), localDate: '2026-04-01', painLevel: 3 };
    await send('DAILY_LOG', log).expect(201);
    expect((await send('DAILY_LOG', { ...log, id: randomUUID() }).expect(409)).body.reason).toBe('SAME_DATE');
    expect((await send('DAILY_LOG', { ...log, painLevel: 5, version: 7 }).expect(409)).body)
      .toMatchObject({ reason: 'CHANGED', currentVersion: 1 });
    expect((await send('DAILY_LOG', { id: log.id, version: 7 }, 'DELETE').expect(409)).body)
      .toMatchObject({ reason: 'CHANGED', currentVersion: 1 });
    await send('DAILY_LOG', { id: log.id, version: 1 }, 'DELETE').expect(201);
    expect((await send('DAILY_LOG', { ...log, version: 1 }).expect(409)).body.reason).toBe('DELETED');
  });

  it('does not tell the partner that something was recorded', async () => {
    const { tracker, partner } = await couple();
    const before = await as(partner).get('/api/v1/sync?cursor=0').expect(200);
    await as(tracker).post('/api/v1/daily-logs', {
      id: randomUUID(), localDate: new Date().toISOString().slice(0, 10), painLevel: 5,
    }).expect(201);
    const after = await as(partner).get('/api/v1/sync?cursor=0').expect(200);
    expect(after.body).toEqual(before.body);
  });

  it('empties a deleted daily log at once and lets the day be logged again', async () => {
    const { tracker } = await couple();
    const localDate = new Date().toISOString().slice(0, 10);
    const log = { localDate, painLevel: 7, mood: 'low', customSymptoms: ['CRAMPS'], note: PRIVATE_NOTE };
    const first = { id: randomUUID(), ...log };
    await as(tracker).post('/api/v1/daily-logs', first).expect(201);
    await as(tracker).post('/api/v1/daily-logs', { ...first, id: randomUUID() }).expect(409);
    await as(tracker).delete(`/api/v1/daily-logs/${first.id}?version=1`).expect(204);

    expect(await prisma.dailyLog.findUniqueOrThrow({ where: { id: first.id } })).toMatchObject({
      painLevel: null, mood: null, customSymptoms: [], encryptedNote: null, version: 2,
      deletedAt: expect.any(Date) as unknown,
    });
    await as(tracker).post('/api/v1/daily-logs', first).expect(409);
    await as(tracker).post('/api/v1/daily-logs', { ...first, id: randomUUID() }).expect(201);
  });

  it('removes expired records and keeps everything that is still needed', async () => {
    const { tracker, partner } = await couple();
    const now = new Date();
    const past = (days: number) => new Date(now.getTime() - days * DAY_MS);
    const userId = tracker.user.id;
    const householdId = tracker.user.householdId;
    const receipt = (key: string, path: string, responseStatus: number, expiresAt: Date) => ({
      userId, householdId, key, path, method: 'POST', requestHash: '0'.repeat(64),
      responseStatus, responseBody: {}, expiresAt,
    });
    await prisma.idempotencyKey.createMany({
      data: [
        receipt('receipt-expired', '/api/v1/sync', 200, past(1)),
        receipt('receipt-current', '/api/v1/sync', 200, past(-1)),
        receipt('receipt-pending', '/api/v1/sync', 102, past(1)),
        receipt('replay-expired', '/api/v1/auth/refresh', 201, past(31)),
        receipt('replay-recent', '/api/v1/auth/refresh', 201, past(1)),
        {
          ...receipt('receipt-of-old-server', '/api/v1/sync', 200, past(-1)),
          responseBody: {
            clientMutationId: 'receipt-of-old-server',
            entityType: 'DAILY_LOG',
            entity: { id: householdId, note: PRIVATE_NOTE },
          },
        },
      ],
    });
    const guess = (createdAt: Date) => prisma.auditEvent.create({
      data: { type: AuditEventType.LOGIN_FAILED, metadata: {}, createdAt },
    });
    const [oldGuess, recentGuess] = [await guess(past(91)), await guess(past(89))];
    const session = (deviceName: string, authMethod: SessionAuthMethod, expiresAt: Date, revokedAt: Date | null) => ({
      userId, deviceName, authMethod, expiresAt, revokedAt,
      tokenFamilyId: randomUUID(), refreshTokenHash: randomUUID().replaceAll('-', '').repeat(2),
    });
    const { PASSWORD, OIDC } = SessionAuthMethod;
    await prisma.deviceSession.createMany({
      data: [
        session('password-expired', PASSWORD, past(1), null),
        session('rotated-long-ago', PASSWORD, past(1), past(31)),
        session('rotated-recently', PASSWORD, past(-29), past(1)),
        session('oidc-inactive', OIDC, past(90), null),
        session('oidc-revoked', OIDC, past(90), past(31)),
      ],
    });
    const period = (days: number, deletedAt: Date | null) => ({
      userId, startDate: new Date(past(days).toISOString().slice(0, 10)), deletedAt,
    });
    await prisma.periodEvent.createMany({
      data: [period(200, past(31)), period(170, past(1)), period(140, null)],
    });
    await prisma.dailyLog.createMany({
      data: [
        { userId, localDate: past(200), deletedAt: past(31) },
        { userId, localDate: past(140), deletedAt: null },
      ],
    });
    const question = (prompt: string, expiresAt: Date) => ({
      householdId, senderUserId: partner.user.id, recipientUserId: userId, prompt, expiresAt,
    });
    await prisma.checkIn.createMany({
      data: [
        question('v2p.expired', past(1)),
        question('v2p.open', past(-1)),
        question(PRIVATE_NOTE, past(-1)),
      ],
    });

    await app.get(RetentionService).purge(now);

    const keys = await prisma.idempotencyKey.findMany({ where: { userId } });
    expect(keys.map(({ key }) => key).sort()).toEqual([
      'receipt-current', 'receipt-of-old-server', 'receipt-pending', 'replay-recent',
    ]);
    expect(keys.find(({ key }) => key === 'receipt-of-old-server')?.responseBody).toEqual({
      clientMutationId: 'receipt-of-old-server', entityType: 'DAILY_LOG', id: householdId, deleted: false,
    });
    const sessions = await prisma.deviceSession.findMany({ where: { userId } });
    expect(sessions.map(({ deviceName }) => deviceName).sort()).toEqual([
      'Synthetic lifecycle device', 'oidc-inactive', 'rotated-recently',
    ]);
    expect(await prisma.periodEvent.count({ where: { userId } })).toBe(2);
    expect(await prisma.dailyLog.count({ where: { userId } })).toBe(1);
    expect(await prisma.checkIn.findMany({ where: { householdId } })).toEqual([
      expect.objectContaining({ prompt: 'v2p.open' }),
    ]);
    const guesses = await prisma.auditEvent.findMany({ where: { id: { in: [oldGuess.id, recentGuess.id] } } });
    expect(guesses.map(({ id }) => id)).toEqual([recentGuess.id]);
    await prisma.auditEvent.delete({ where: { id: recentGuess.id } });
    // The remaining session still belongs to a signed-in device.
    await as(tracker).get('/api/v1/me').expect(200);
  });

  it('carries a question to the tracker and the answer back to the partner', async () => {
    const { tracker, partner } = await couple();
    await as(tracker).post('/api/v1/check-ins').expect(403);
    const asked = await as(partner).post('/api/v1/check-ins').expect(201);
    expect(asked.body).toMatchObject({ direction: 'SENT', status: 'PENDING', response: null });
    await as(partner).post('/api/v1/check-ins').expect(409);

    const inbox = await as(tracker).get('/api/v1/check-ins').expect(200);
    expect(inbox.body).toEqual([expect.objectContaining({
      id: asked.body.id,
      direction: 'RECEIVED',
      prompt: 'Wie kann ich dich gerade unterstützen?',
    })]);

    const answer = 'Kannst du einkaufen?';
    await as(partner).post(`/api/v1/check-ins/${asked.body.id}/respond`, { response: answer }).expect(403);
    await as(tracker).post(`/api/v1/check-ins/${asked.body.id}/respond`, { response: '   ' }).expect(400);
    for (let attempt = 0; attempt < 2; attempt++) {
      await as(tracker).post(`/api/v1/check-ins/${asked.body.id}/respond`, { response: answer }).expect(201);
    }
    await as(tracker).post(`/api/v1/check-ins/${asked.body.id}/respond`, { response: 'Etwas anderes' }).expect(404);
    const outbox = await as(partner).get('/api/v1/check-ins').expect(200);
    expect(outbox.body).toEqual([expect.objectContaining({ status: 'ANSWERED', response: answer })]);

    const stored = await prisma.checkIn.findUniqueOrThrow({ where: { id: asked.body.id } });
    expect(`${stored.prompt} ${stored.response}`).not.toMatch(/unterst|einkaufen/u);
  });

  it('keeps a dismissal between the tracker and the server', async () => {
    const { tracker, partner } = await couple();
    const stranger = await couple();
    const asked = await as(partner).post('/api/v1/check-ins', { prompt: 'Tee?' }).expect(201);
    await as(stranger.tracker).post(`/api/v1/check-ins/${asked.body.id}/dismiss`).expect(204);
    await as(stranger.tracker).post(`/api/v1/check-ins/${asked.body.id}/respond`, { response: 'Nein' }).expect(404);
    expect((await as(tracker).get('/api/v1/check-ins')).body).toHaveLength(1);

    await as(tracker).post(`/api/v1/check-ins/${asked.body.id}/dismiss`).expect(204);
    expect((await as(tracker).get('/api/v1/check-ins')).body).toEqual([]);
    expect((await as(partner).get('/api/v1/check-ins')).body).toEqual([
      expect.objectContaining({ prompt: 'Tee?', status: 'PENDING', response: null }),
    ]);
    await as(partner).post('/api/v1/check-ins').expect(409);
  });

  it('lets check-ins rest while sharing is paused', async () => {
    const { tracker, partner } = await couple();
    const asked = await as(partner).post('/api/v1/check-ins', { prompt: 'Tee?' }).expect(201);
    const pause = (sharingPaused: boolean) => as(tracker).patch('/api/v1/sharing', { sharingPaused }).expect(200);
    const respond = () => as(tracker).post(`/api/v1/check-ins/${asked.body.id}/respond`, { response: 'Ja' });

    await pause(true);
    for (const person of [tracker, partner]) {
      expect((await as(person).get('/api/v1/check-ins').expect(200)).body).toEqual([]);
    }
    await respond().expect(409);
    await as(partner).post('/api/v1/check-ins').expect(409);
    const { body } = await as(partner).get('/api/v1/partner/dashboard').expect(200);
    expect(body).toMatchObject({ sharingPaused: true, checkInsEnabled: false });

    await pause(false);
    await respond().expect(201);
    expect((await as(partner).get('/api/v1/check-ins')).body).toEqual([
      expect.objectContaining({ status: 'ANSWERED', response: 'Ja' }),
    ]);
  });

  it('forgets the security log of a person together with the account', async () => {
    const { tracker, partner } = await couple();
    const { householdId } = tracker.user;
    await prisma.auditEvent.createMany({
      data: [tracker, partner].map(({ user }) => ({
        householdId, actorUserId: user.id, type: AuditEventType.LOGIN_SUCCEEDED, metadata: {},
      })),
    });
    await prisma.user.delete({ where: { id: partner.user.id } });
    const left = await prisma.auditEvent.findMany({ where: { householdId } });
    expect(left.map(({ actorUserId }) => actorUserId)).toEqual([tracker.user.id]);
  });

  it('tells the partner that there is no forecast, but not why', async () => {
    const { tracker, partner } = await couple();
    for (const profile of [
      { specialMode: SpecialMode.PREGNANCY },
      { specialMode: SpecialMode.NONE, predictionPaused: true },
      { specialMode: SpecialMode.NONE, predictionPaused: false },
    ]) {
      await as(tracker).patch('/api/v1/cycle/profile', profile).expect(200);
      const dashboard = await as(partner).get('/api/v1/partner/dashboard').expect(200);
      expect(dashboard.body.prediction).toEqual({
        available: false, confidence: 'UNAVAILABLE', reason: 'UNAVAILABLE',
      });
    }
    await as(tracker).patch('/api/v1/sharing', { checkInsEnabled: false }).expect(200);
    const dashboard = await as(partner).get('/api/v1/partner/dashboard').expect(200);
    expect(dashboard.body.checkInsEnabled).toBe(false);
    await as(partner).post('/api/v1/check-ins').expect(409);
  });
});

import { SessionAuthMethod } from '@prisma/client';
import { RetentionService } from './retention.service.js';

const now = new Date('2026-12-22T12:00:00.000Z');
const thirtyDaysAgo = new Date('2026-11-22T12:00:00.000Z');

describe('RetentionService', () => {
  it('deletes every record type at the end of its documented period', async () => {
    const { prisma, service } = setup();

    await expect(service.purge(now)).resolves.toEqual({
      syncReceipts: 1,
      sessions: 2,
      refreshReplays: 1,
      checkIns: 3,
      deletedPeriods: 4,
      deletedDailyLogs: 5,
      anonymousLogEntries: 6,
      cleanedReceipts: 7,
    });

    expect(prisma.idempotencyKey.deleteMany).toHaveBeenNthCalledWith(1, {
      where: {
        path: '/api/v1/sync',
        responseStatus: { not: 102 },
        expiresAt: { lte: now },
      },
    });
    expect(prisma.idempotencyKey.deleteMany).toHaveBeenNthCalledWith(2, {
      where: { path: '/api/v1/auth/refresh', expiresAt: { lte: thirtyDaysAgo } },
    });
    expect(prisma.checkIn.deleteMany).toHaveBeenCalledWith({
      where: {
        OR: [{ expiresAt: { lte: now } }, { NOT: { prompt: { startsWith: 'v2p.' } } }],
      },
    });
    expect(prisma.auditEvent.deleteMany).toHaveBeenCalledWith({
      where: {
        householdId: null,
        actorUserId: null,
        createdAt: { lte: new Date('2026-09-23T12:00:00.000Z') },
      },
    });
    for (const table of [prisma.periodEvent, prisma.dailyLog]) {
      expect(table.deleteMany).toHaveBeenCalledWith({
        where: { deletedAt: { lte: thirtyDaysAgo } },
      });
    }
  });

  it('keeps an inactive OIDC session until it has been revoked', async () => {
    const { prisma, service } = setup();

    await service.purge(now);

    expect(prisma.deviceSession.deleteMany).toHaveBeenCalledWith({
      where: {
        expiresAt: { lte: now },
        OR: [
          { revokedAt: { lte: thirtyDaysAgo } },
          { revokedAt: null, authMethod: SessionAuthMethod.PASSWORD },
        ],
      },
    });
  });

  it('keeps sessions as long as the configured refresh lifetime', async () => {
    const { prisma, service } = setup(60);

    await service.purge(now);

    const [query] = prisma.deviceSession.deleteMany.mock.calls[0] as [
      { where: { OR: Array<{ revokedAt: { lte: Date } | null }> } },
    ];
    expect(query.where.OR[0]).toEqual({
      revokedAt: { lte: new Date('2026-10-23T12:00:00.000Z') },
    });
  });

  it('runs after start, repeats every six hours and stops with the application', async () => {
    jest.useFakeTimers();
    try {
      const { prisma, service } = setup();
      service.onApplicationBootstrap();
      await jest.advanceTimersByTimeAsync(0);
      expect(prisma.checkIn.deleteMany).toHaveBeenCalledTimes(1);
      await jest.advanceTimersByTimeAsync(6 * 60 * 60_000);
      expect(prisma.checkIn.deleteMany).toHaveBeenCalledTimes(2);
      service.onModuleDestroy();
      await jest.advanceTimersByTimeAsync(24 * 60 * 60_000);
      expect(prisma.checkIn.deleteMany).toHaveBeenCalledTimes(2);
    } finally {
      jest.useRealTimers();
    }
  });

  it('survives a database error without repeating its text in the log', async () => {
    const { prisma, service } = setup();
    const warn = jest.fn();
    Object.assign(service, { logger: { log: jest.fn(), warn } });
    prisma.checkIn.deleteMany.mockRejectedValue(new Error('row "private words"'));
    service.onApplicationBootstrap();
    await new Promise(setImmediate);
    service.onModuleDestroy();
    expect(warn).toHaveBeenCalledWith('Retention run failed: Error');
  });
});

function setup(refreshTokenTtlDays = 30) {
  const removes = (count: number) => ({
    deleteMany: jest.fn().mockResolvedValue({ count }),
  });
  const prisma = {
    idempotencyKey: removes(1),
    deviceSession: removes(2),
    checkIn: removes(3),
    periodEvent: removes(4),
    dailyLog: removes(5),
    auditEvent: removes(6),
    $executeRaw: jest.fn().mockResolvedValue(7),
  };
  const config = { get: jest.fn().mockReturnValue(refreshTokenTtlDays) };
  const service = new RetentionService(prisma as never, config as never);
  Object.assign(service, { logger: { log: jest.fn(), warn: jest.fn() } });
  return { prisma, service };
}

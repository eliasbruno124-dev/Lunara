import {
  Injectable,
  Logger,
  OnApplicationBootstrap,
  OnModuleDestroy,
} from '@nestjs/common';
import { ConfigService } from '@nestjs/config';
import { SessionAuthMethod } from '@prisma/client';
import { REFRESH_REPLAY_PATH } from '../auth/auth.service.js';
import { PURPOSE_BOUND_PREFIX } from '../common/security/encryption.service.js';
import { PrismaService } from '../prisma/prisma.service.js';
import { SYNC_RECEIPT_PATH } from '../sync/sync-receipt.js';

const DAY_MS = 86_400_000;
const RUN_INTERVAL_MS = 6 * 60 * 60_000;

/** A deleted entry can still be matched by a late sync retry for this long. */
export const DELETED_ENTRY_RETENTION_DAYS = 30;

/** Long enough to notice that somebody keeps guessing passwords. */
export const ANONYMOUS_LOG_RETENTION_DAYS = 90;

export type RetentionReport = Record<
  | 'syncReceipts'
  | 'sessions'
  | 'refreshReplays'
  | 'checkIns'
  | 'deletedPeriods'
  | 'deletedDailyLogs'
  | 'anonymousLogEntries'
  | 'cleanedReceipts',
  number
>;

/**
 * Deletes records whose purpose has ended. PRIVACY.md documents these periods
 * for operators and users; change both together.
 */
@Injectable()
export class RetentionService implements OnApplicationBootstrap, OnModuleDestroy {
  private readonly logger = new Logger(RetentionService.name);
  private timer: NodeJS.Timeout | null = null;

  constructor(
    private readonly prisma: PrismaService,
    private readonly config: ConfigService,
  ) {}

  onApplicationBootstrap(): void {
    void this.run();
    this.timer = setInterval(() => void this.run(), RUN_INTERVAL_MS);
    this.timer.unref();
  }

  onModuleDestroy(): void {
    if (this.timer) clearInterval(this.timer);
    this.timer = null;
  }

  async purge(now = new Date()): Promise<RetentionReport> {
    const refreshTtlDays = this.config.get<number>('lunara.refreshTokenTtlDays', 30);
    const sessionCutoff = new Date(now.getTime() - refreshTtlDays * DAY_MS);
    const deletedEntryCutoff = new Date(
      now.getTime() - DELETED_ENTRY_RETENTION_DAYS * DAY_MS,
    );
    const anonymousLogCutoff = new Date(
      now.getTime() - ANONYMOUS_LOG_RETENTION_DAYS * DAY_MS,
    );

    // A pending receipt (102) is still needed to recover a mutation that an
    // old server version committed without acknowledging it.
    const syncReceipts = await this.prisma.idempotencyKey.deleteMany({
      where: {
        path: SYNC_RECEIPT_PATH,
        responseStatus: { not: 102 },
        expiresAt: { lte: now },
      },
    });
    // OIDC sessions survive inactivity, so an expired one stays as long as it
    // has not been revoked.
    const sessions = await this.prisma.deviceSession.deleteMany({
      where: {
        expiresAt: { lte: now },
        OR: [
          { revokedAt: { lte: sessionCutoff } },
          { revokedAt: null, authMethod: SessionAuthMethod.PASSWORD },
        ],
      },
    });
    // A replay has to outlive the session it was issued for. Without it, a late
    // retry of the replaced token would look like a stolen one.
    const refreshReplays = await this.prisma.idempotencyKey.deleteMany({
      where: { path: REFRESH_REPLAY_PATH, expiresAt: { lte: sessionCutoff } },
    });
    const checkIns = await this.prisma.checkIn.deleteMany({
      where: {
        OR: [
          { expiresAt: { lte: now } },
          // Written by a server before 1.7.0, see removeEntriesFromReceipts.
          { NOT: { prompt: { startsWith: PURPOSE_BOUND_PREFIX } } },
        ],
      },
    });
    const deletedPeriods = await this.prisma.periodEvent.deleteMany({
      where: { deletedAt: { lte: deletedEntryCutoff } },
    });
    const deletedDailyLogs = await this.prisma.dailyLog.deleteMany({
      where: { deletedAt: { lte: deletedEntryCutoff } },
    });
    // Failed sign-ins and deleted accounts. Everything else in the security log
    // names an account and goes with it.
    const anonymousLogEntries = await this.prisma.auditEvent.deleteMany({
      where: { householdId: null, actorUserId: null, createdAt: { lte: anonymousLogCutoff } },
    });

    return {
      syncReceipts: syncReceipts.count,
      sessions: sessions.count,
      refreshReplays: refreshReplays.count,
      checkIns: checkIns.count,
      deletedPeriods: deletedPeriods.count,
      deletedDailyLogs: deletedDailyLogs.count,
      anonymousLogEntries: anonymousLogEntries.count,
      cleanedReceipts: await this.removeEntriesFromReceipts(),
    };
  }

  /**
   * Servers before 1.7.0 copied whole entries, notes included, into the sync
   * receipts. The migration has removed them, but such a server can write new
   * ones after it: it may still run while the update is being installed, and it
   * comes back if somebody undoes the update for a while.
   */
  private removeEntriesFromReceipts(): Promise<number> {
    return this.prisma.$executeRaw`
      UPDATE "IdempotencyKey"
      SET "responseBody" = jsonb_build_object(
        'clientMutationId', "responseBody" -> 'clientMutationId',
        'entityType', "responseBody" -> 'entityType',
        'id', "responseBody" -> 'entity' -> 'id',
        'deleted', false
      )
      WHERE "path" = ${SYNC_RECEIPT_PATH}
        AND "responseBody" -> 'entity' IS NOT NULL`;
  }

  private async run(): Promise<void> {
    try {
      const report = await this.purge();
      if (Object.values(report).some((count) => count > 0)) {
        this.logger.log(`Removed expired records: ${JSON.stringify(report)}`);
      }
    } catch (error) {
      // The next run retries. Database errors can quote row contents, so only
      // the error class is logged.
      this.logger.warn(
        `Retention run failed: ${error instanceof Error ? error.name : 'unknown error'}`,
      );
    }
  }
}

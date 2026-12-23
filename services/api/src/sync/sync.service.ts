import {
  BadRequestException,
  ConflictException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';
import { Prisma, UserRole } from '@prisma/client';
import { createHash } from 'node:crypto';
import { plainToInstance } from 'class-transformer';
import { validate } from 'class-validator';
import { lockUserPeriods } from '../common/database/database-coordination.js';
import { EncryptionService } from '../common/security/encryption.service.js';
import { AuthenticatedUser } from '../common/types/authenticated-user.js';
import { DailyLogsService } from '../daily-logs/daily-logs.service.js';
import { CreateDailyLogDto, UpdateDailyLogDto } from '../daily-logs/daily-logs.dto.js';
import { PartnerService } from '../partner/partner.service.js';
import { CreatePeriodDto, UpdatePeriodDto } from '../periods/periods.dto.js';
import { PeriodsService } from '../periods/periods.service.js';
import { PredictionService } from '../prediction/prediction.service.js';
import { PrismaService } from '../prisma/prisma.service.js';
import {
  SyncEntityTypeDto,
  SyncMutationDto,
  SyncMutationOperationDto,
  SyncRequestDto,
} from './sync.dto.js';
import {
  AppliedMutation,
  parseReceipt,
  receiptFor,
  SYNC_RECEIPT_PATH,
  SyncResult,
} from './sync-receipt.js';

const REQUEST_PURPOSE = 'sync-request';

@Injectable()
export class SyncService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly periods: PeriodsService,
    private readonly logs: DailyLogsService,
    private readonly partner: PartnerService,
    private readonly predictions: PredictionService,
    private readonly encryption: EncryptionService,
  ) {}

  /** @param overtaken entries whose changes the device may have skipped, see `push` */
  async pull(user: AuthenticatedUser, cursorValue = '0', overtaken: string[] = []) {
    const requested = this.parseCursor(cursorValue);
    if (user.role === UserRole.PARTNER) {
      return {
        // The current one would tell when something was recorded, even if none
        // of it is shared.
        cursor: requested.toString(),
        hasMore: false,
        changes: [],
        partnerDashboard: await this.partner.dashboard(user),
      };
    }

    const cursor = await this.readingPosition(user, requested, overtaken);
    const changes = await this.prisma.syncChange.findMany({
      where: { ...this.changesOf(user), cursor: { gt: cursor } },
      orderBy: { cursor: 'asc' },
      take: 501,
    });
    const page = changes.slice(0, 500);
    const serialized = await Promise.all(
      page.map(async (change) => ({
        cursor: change.cursor.toString(),
        entityType: change.entityType,
        entityId: change.entityId,
        operation: change.operation,
        entityVersion: change.entityVersion,
        occurredAt: change.occurredAt,
        entity: await this.loadEntity(user.userId, change.entityType, change.entityId),
      })),
    );
    return {
      cursor: (page.at(-1)?.cursor ?? cursor).toString(),
      hasMore: changes.length > 500,
      changes: serialized,
    };
  }

  async push(user: AuthenticatedUser, request: SyncRequestDto) {
    const results: SyncResult[] = [];
    const overtaken: string[] = [];
    for (const mutation of request.mutations) {
      const result = await this.applyIdempotently(user, mutation);
      results.push(result);
      if (mutation.operation === SyncMutationOperationDto.UPSERT && !('entity' in result)) {
        overtaken.push(result.id);
      }
    }
    return {
      results,
      ...(await this.pull(user, request.cursor ?? '0', overtaken)),
    };
  }

  /**
   * Usually a device continues at its cursor. There are two exceptions.
   *
   * While its own change to an entry waits, a device skips what others did to
   * that entry, and its cursor moves on. If its change then turns out to have
   * been applied long ago and to be overtaken, it has to see the rest again.
   *
   * After an older backup has been restored, the cursor lies beyond the newest
   * change. The device would miss everything up to there, so it starts over.
   */
  private async readingPosition(
    user: AuthenticatedUser,
    requested: bigint,
    overtaken: string[],
  ): Promise<bigint> {
    if (requested === 0n) return requested;
    const known = await this.prisma.syncChange.findFirst({
      where: { ...this.changesOf(user), cursor: { gte: requested } },
      select: { cursor: true },
    });
    if (!known) return 0n;
    if (overtaken.length === 0) return requested;

    const latest = await this.prisma.syncChange.groupBy({
      by: ['entityId'],
      where: { ...this.changesOf(user), entityId: { in: overtaken } },
      _max: { cursor: true },
    });
    return latest.reduce((position, { _max: { cursor } }) => (
      cursor !== null && cursor <= position ? cursor - 1n : position
    ), requested);
  }

  private changesOf(user: AuthenticatedUser) {
    return { householdId: user.householdId, ownerUserId: user.userId };
  }

  private async applyIdempotently(
    user: AuthenticatedUser,
    mutation: SyncMutationDto,
  ): Promise<SyncResult> {
    const request = this.stableJson(mutation);
    const requestHash = this.encryption.fingerprint(request, REQUEST_PURPOSE);
    // Servers before 1.7.0 stored a hash without a key. Their receipts expire
    // 30 days after the update, then this comparison can go.
    const olderHash = createHash('sha256').update(request).digest('hex');
    return this.prisma.$transaction(async (tx) => {
      const now = new Date();
      const reserved = await tx.idempotencyKey.createMany({
        data: {
          userId: user.userId,
          householdId: user.householdId,
          key: mutation.clientMutationId,
          method: 'POST',
          path: SYNC_RECEIPT_PATH,
          requestHash,
          responseStatus: 102,
          responseBody: { pending: true },
          expiresAt: new Date(now.getTime() + 5 * 60_000),
        },
        skipDuplicates: true,
      });

      if (reserved.count === 0) {
        const stored = await tx.idempotencyKey.findUniqueOrThrow({
          where: {
            userId_key: {
              userId: user.userId,
              key: mutation.clientMutationId,
            },
          },
        });
        const matchesCurrentRequest =
          [requestHash, olderHash].includes(stored.requestHash) &&
          stored.householdId === user.householdId;
        const isExpired = stored.expiresAt <= now;

        if (!isExpired) {
          if (!matchesCurrentRequest) {
            throw new ConflictException(
              'clientMutationId was already used for another mutation',
            );
          }
          if (stored.responseStatus !== 102) {
            return this.replay(tx, user, mutation, stored.responseBody);
          }

          // Versions before 1.0.7 could commit an entity and leave a pending
          // key if prediction refresh or the following response write failed.
          // Recover only an owner-scoped exact postcondition with a matching
          // SyncChange.
          const recovered = await this.recoverCommittedMutation(
            tx,
            user,
            mutation,
          );
          if (recovered) {
            await this.completeIdempotencyKey(
              tx,
              user.userId,
              user.householdId,
              mutation.clientMutationId,
              stored.requestHash,
              recovered,
            );
            return recovered;
          }

          throw new ConflictException(
            'This mutation is already being processed; retry shortly',
          );
        }

        // Before reusing an expired matching pending key, recover a legacy
        // mutation that may already have committed. Expired completed keys and
        // expired keys for another request are deliberately reusable.
        if (matchesCurrentRequest && stored.responseStatus === 102) {
          const recovered = await this.recoverCommittedMutation(
            tx,
            user,
            mutation,
          );
          if (recovered) {
            await this.completeIdempotencyKey(
              tx,
              user.userId,
              user.householdId,
              mutation.clientMutationId,
              stored.requestHash,
              recovered,
            );
            return recovered;
          }
        }

        const reclaimed = await tx.idempotencyKey.updateMany({
          where: {
            id: stored.id,
            userId: user.userId,
            householdId: stored.householdId,
            requestHash: stored.requestHash,
            responseStatus: stored.responseStatus,
            expiresAt: { lte: now },
          },
          data: {
            householdId: user.householdId,
            method: 'POST',
            path: SYNC_RECEIPT_PATH,
            requestHash,
            responseStatus: 102,
            createdAt: now,
            expiresAt: new Date(now.getTime() + 5 * 60_000),
            responseBody: { pending: true },
          },
        });
        if (reclaimed.count !== 1) {
          throw new ConflictException(
            'This mutation is already being processed; retry shortly',
          );
        }
      }

      const response = await this.applyMutation(tx, user, mutation);
      await this.completeIdempotencyKey(
        tx,
        user.userId,
        user.householdId,
        mutation.clientMutationId,
        requestHash,
        response,
      );
      return response;
    });
  }

  /**
   * Answers a repeated mutation. The entry is included only while it is still
   * what this mutation made of it. The Android app 1.6.1 takes over nothing but
   * its version. With a later one it would take its own content for the current
   * one and overwrite what the other device has recorded.
   */
  private async replay(
    tx: Prisma.TransactionClient,
    user: AuthenticatedUser,
    mutation: SyncMutationDto,
    stored: Prisma.JsonValue,
  ): Promise<SyncResult> {
    const receipt = parseReceipt(stored);
    if (!receipt) {
      throw new ConflictException('The result of this mutation is no longer readable');
    }
    const { clientMutationId, entityType, id } = receipt;
    const entity = receipt.deleted ? null : await this.currentEntry(tx, user, entityType, id);
    if (!entity) return { clientMutationId, entityType, id, deleted: true };
    const { payload } = mutation;
    const produced = 'version' in payload ? this.requiredNumber(payload, 'version') + 1 : 1;
    return entity.version === produced
      ? { clientMutationId, entityType, entity }
      : { clientMutationId, entityType, id };
  }

  private async currentEntry(
    tx: Prisma.TransactionClient,
    user: AuthenticatedUser,
    entityType: SyncEntityTypeDto,
    id: string,
  ) {
    const where = { id, userId: user.userId, deletedAt: null };
    if (entityType === SyncEntityTypeDto.PERIOD) {
      const period = await tx.periodEvent.findFirst({ where });
      return period && this.periods.serialize(period);
    }
    const log = await tx.dailyLog.findFirst({ where });
    return log && this.logs.serialize(log);
  }

  private async applyMutation(
    tx: Prisma.TransactionClient,
    user: AuthenticatedUser,
    mutation: SyncMutationDto,
  ): Promise<AppliedMutation> {
    const { clientMutationId, entityType, operation, payload } = mutation;
    const id = this.requiredUuid(payload, 'id');
    const isPeriod = entityType === SyncEntityTypeDto.PERIOD;
    if (operation === SyncMutationOperationDto.DELETE) {
      const version = this.requiredNumber(payload, 'version');
      try {
        await (isPeriod ? this.periods : this.logs).remove(user, id, version, tx);
      } catch (error) {
        // The clean-up may have removed the last trace of an entry before a
        // device that was offline for weeks deletes it as well.
        if (!(error instanceof NotFoundException)) throw error;
      }
      return { clientMutationId, entityType, id, deleted: true };
    }
    const entity = isPeriod
      ? await this.savePeriod(tx, user, id, payload)
      : await this.saveDailyLog(tx, user, id, payload);
    return { clientMutationId, entityType, entity };
  }

  private async savePeriod(
    tx: Prisma.TransactionClient,
    user: AuthenticatedUser,
    id: string,
    payload: Record<string, unknown>,
  ) {
    if (!('version' in payload)) {
      return this.periods.create(user, await this.validatedPayload(CreatePeriodDto, payload), tx);
    }
    const changes = Object.fromEntries(
      Object.entries(payload).filter(([key]) => key !== 'id'),
    );
    return this.periods.update(user, id, await this.validatedPayload(UpdatePeriodDto, changes), tx);
  }

  private async saveDailyLog(
    tx: Prisma.TransactionClient,
    user: AuthenticatedUser,
    id: string,
    payload: Record<string, unknown>,
  ) {
    return 'version' in payload
      ? this.logs.update(user, id, await this.validatedPayload(UpdateDailyLogDto, payload), tx)
      : this.logs.create(user, await this.validatedPayload(CreateDailyLogDto, payload), tx);
  }

  private async recoverCommittedMutation(
    tx: Prisma.TransactionClient,
    user: AuthenticatedUser,
    mutation: SyncMutationDto,
  ): Promise<AppliedMutation | null> {
    const payload = mutation.payload;
    const id = this.requiredUuid(payload, 'id');
    if (mutation.entityType === SyncEntityTypeDto.PERIOD) {
      await lockUserPeriods(tx, user.userId);
      const period = await tx.periodEvent.findFirst({
        where: { id, userId: user.userId },
      });
      if (!period) return null;

      if (mutation.operation === SyncMutationOperationDto.DELETE) {
        const baseVersion = this.requiredNumber(payload, 'version');
        if (
          period.deletedAt === null ||
          period.version !== baseVersion + 1 ||
          !(await this.hasMatchingSyncChange(
            tx,
            user,
            'PeriodEvent',
            id,
            'DELETE',
            period.version,
          ))
        ) {
          return null;
        }
        await this.predictions.recalculateAndCache(user.userId, tx);
        return {
          clientMutationId: mutation.clientMutationId,
          entityType: mutation.entityType,
          id,
          deleted: true,
        };
      }

      if ('version' in payload) {
        const updatePayload = Object.fromEntries(
          Object.entries(payload).filter(([key]) => key !== 'id'),
        );
        const dto = await this.validatedPayload(UpdatePeriodDto, updatePayload);
        const matchesDesiredState =
          period.deletedAt === null &&
          period.version === dto.version + 1 &&
          (dto.startDate === undefined ||
            this.localDate(period.startDate) === dto.startDate) &&
          (dto.endDate === undefined ||
            (period.endDate ? this.localDate(period.endDate) : null) ===
              dto.endDate);
        if (
          !matchesDesiredState ||
          !(await this.hasMatchingSyncChange(
            tx,
            user,
            'PeriodEvent',
            id,
            'UPSERT',
            period.version,
          ))
        ) {
          return null;
        }
        await this.predictions.recalculateAndCache(user.userId, tx);
        return {
          clientMutationId: mutation.clientMutationId,
          entityType: mutation.entityType,
          entity: this.periods.serialize(period),
        };
      }

      const dto = await this.validatedPayload(CreatePeriodDto, payload);
      if (
        period.deletedAt !== null ||
        period.version !== 1 ||
        !this.periods.matchesCreateRequest(period, user.userId, dto) ||
        !(await this.hasMatchingSyncChange(
          tx,
          user,
          'PeriodEvent',
          id,
          'UPSERT',
          period.version,
        ))
      ) {
        return null;
      }
      await this.predictions.recalculateAndCache(user.userId, tx);
      return {
        clientMutationId: mutation.clientMutationId,
        entityType: mutation.entityType,
        entity: this.periods.serialize(period),
      };
    }

    if (mutation.entityType === SyncEntityTypeDto.DAILY_LOG) {
      const log = await tx.dailyLog.findFirst({
        where: { id, userId: user.userId },
      });
      if (!log) return null;

      if (mutation.operation === SyncMutationOperationDto.DELETE) {
        const baseVersion = this.requiredNumber(payload, 'version');
        if (
          log.deletedAt === null ||
          log.version !== baseVersion + 1 ||
          !(await this.hasMatchingSyncChange(
            tx,
            user,
            'DailyLog',
            id,
            'DELETE',
            log.version,
          ))
        ) {
          return null;
        }
        return {
          clientMutationId: mutation.clientMutationId,
          entityType: mutation.entityType,
          id,
          deleted: true,
        };
      }

      if ('version' in payload) {
        const dto = await this.validatedPayload(UpdateDailyLogDto, payload);
        if (
          log.deletedAt !== null ||
          log.version !== dto.version + 1 ||
          !this.logs.matchesUpdateRequest(log, dto) ||
          !(await this.hasMatchingSyncChange(
            tx,
            user,
            'DailyLog',
            id,
            'UPSERT',
            log.version,
          ))
        ) {
          return null;
        }
        return {
          clientMutationId: mutation.clientMutationId,
          entityType: mutation.entityType,
          entity: this.logs.serialize(log),
        };
      }

      const dto = await this.validatedPayload(CreateDailyLogDto, payload);
      if (
        log.deletedAt !== null ||
        log.version !== 1 ||
        !this.logs.matchesCreateRequest(log, dto) ||
        !(await this.hasMatchingSyncChange(
          tx,
          user,
          'DailyLog',
          id,
          'UPSERT',
          log.version,
        ))
      ) {
        return null;
      }
      return {
        clientMutationId: mutation.clientMutationId,
        entityType: mutation.entityType,
        entity: this.logs.serialize(log),
      };
    }
    return null;
  }

  private async hasMatchingSyncChange(
    tx: Prisma.TransactionClient,
    user: AuthenticatedUser,
    entityType: 'PeriodEvent' | 'DailyLog',
    entityId: string,
    operation: 'UPSERT' | 'DELETE',
    entityVersion: number,
  ): Promise<boolean> {
    const change = await tx.syncChange.findFirst({
      where: {
        householdId: user.householdId,
        ownerUserId: user.userId,
        entityType,
        entityId,
        operation,
        entityVersion,
      },
      select: { cursor: true },
    });
    return change !== null;
  }

  private async completeIdempotencyKey(
    tx: Prisma.TransactionClient,
    userId: string,
    householdId: string,
    key: string,
    requestHash: string,
    response: AppliedMutation,
  ): Promise<void> {
    const completed = await tx.idempotencyKey.updateMany({
      where: {
        userId,
        householdId,
        key,
        requestHash,
        responseStatus: 102,
      },
      data: {
        responseStatus: 200,
        responseBody: { ...receiptFor(response) },
        expiresAt: new Date(Date.now() + 30 * 86_400_000),
      },
    });
    if (completed.count !== 1) {
      throw new ConflictException(
        'This mutation could not be finalized; retry shortly',
      );
    }
  }

  private async loadEntity(userId: string, type: string, id: string) {
    if (type === 'PeriodEvent') {
      const period = await this.prisma.periodEvent.findFirst({ where: { id, userId } });
      return period
        ? {
            ...period,
            startDate: period.startDate.toISOString().slice(0, 10),
            endDate: period.endDate?.toISOString().slice(0, 10) ?? null,
          }
        : null;
    }
    if (type === 'DailyLog') {
      const log = await this.prisma.dailyLog.findFirst({ where: { id, userId } });
      return log ? this.logs.serialize(log) : null;
    }
    return null;
  }

  private parseCursor(value: string): bigint {
    if (!/^\d+$/.test(value)) throw new BadRequestException('cursor must be a non-negative integer');
    return BigInt(value);
  }

  private requiredString(object: Record<string, unknown>, key: string): string {
    const value = object[key];
    if (typeof value !== 'string') throw new BadRequestException(`${key} must be a string`);
    return value;
  }

  private requiredUuid(object: Record<string, unknown>, key: string): string {
    const value = this.requiredString(object, key);
    if (
      !/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(
        value,
      )
    ) {
      throw new BadRequestException(`${key} must be a UUID`);
    }
    return value;
  }

  private requiredNumber(object: Record<string, unknown>, key: string): number {
    const value = object[key];
    if (!Number.isInteger(value) || (value as number) < 1) {
      throw new BadRequestException(`${key} must be a positive integer`);
    }
    return value as number;
  }

  private async validatedPayload<T extends object>(
    type: new () => T,
    payload: Record<string, unknown>,
  ): Promise<T> {
    const dto = plainToInstance(type, payload);
    const errors = await validate(dto, {
      whitelist: true,
      forbidNonWhitelisted: true,
      forbidUnknownValues: true,
    });
    if (errors.length > 0) {
      throw new BadRequestException('Sync mutation payload is invalid');
    }
    return dto;
  }

  private stableJson(value: unknown): string {
    if (Array.isArray(value)) return `[${value.map((item) => this.stableJson(item)).join(',')}]`;
    if (value && typeof value === 'object') {
      return `{${Object.entries(value as Record<string, unknown>)
        .sort(([a], [b]) => a.localeCompare(b))
        .map(([key, item]) => `${JSON.stringify(key)}:${this.stableJson(item)}`)
        .join(',')}}`;
    }
    return JSON.stringify(value);
  }

  private localDate(value: Date): string {
    return value.toISOString().slice(0, 10);
  }
}

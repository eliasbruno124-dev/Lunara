import {
  ConflictException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';
import { DailyLog, Prisma, SyncOperation } from '@prisma/client';
import { assertCurrentTrackerMembership } from '../common/database/database-coordination.js';
import { refused } from '../common/refusals.js';
import { AuthenticatedUser } from '../common/types/authenticated-user.js';
import { EncryptionService } from '../common/security/encryption.service.js';
import { PrismaService } from '../prisma/prisma.service.js';
import { CreateDailyLogDto, UpdateDailyLogDto } from './daily-logs.dto.js';

@Injectable()
export class DailyLogsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly encryption: EncryptionService,
  ) {}

  async list(userId: string, from?: string, to?: string) {
    const logs = await this.prisma.dailyLog.findMany({
      where: {
        userId,
        deletedAt: null,
        ...(from || to
          ? {
              localDate: {
                ...(from ? { gte: this.parseDate(from) } : {}),
                ...(to ? { lte: this.parseDate(to) } : {}),
              },
            }
          : {}),
      },
      orderBy: { localDate: 'desc' },
      take: 366,
    });
    return logs.map((log) => this.serialize(log));
  }

  async create(
    user: AuthenticatedUser,
    dto: CreateDailyLogDto,
    transaction?: Prisma.TransactionClient,
  ) {
    const operation = async (tx: Prisma.TransactionClient): Promise<DailyLog> => {
      await assertCurrentTrackerMembership(tx, user);
      const existing = await tx.dailyLog.findUnique({ where: { id: dto.id } });
      if (existing) {
        if (
          existing.userId === user.userId &&
          existing.deletedAt === null &&
          this.matchesCreateRequest(existing, dto)
        ) {
          return existing;
        }
        const message = 'Client identifier is in use for another daily log payload';
        if (existing.userId !== user.userId) throw new ConflictException(message);
        throw this.overtaken(existing, message);
      }
      const sameDate = await tx.dailyLog.findFirst({
        where: {
          userId: user.userId,
          localDate: this.parseDate(dto.localDate),
          deletedAt: null,
        },
        select: { id: true },
      });
      if (sameDate) {
        throw refused.conflict({
          reason: 'SAME_DATE',
          message: 'A daily log already exists for this date',
        });
      }
      const created = await tx.dailyLog.create({ data: this.createData(user.userId, dto) });
      await this.recordChange(tx, user, created, SyncOperation.UPSERT);
      return created;
    };
    const log = transaction
      ? await operation(transaction)
      : await this.prisma.$transaction(operation);
    return this.serialize(log);
  }

  async update(
    user: AuthenticatedUser,
    id: string,
    dto: UpdateDailyLogDto,
    transaction?: Prisma.TransactionClient,
  ) {
    if (dto.id !== id) throw new ConflictException('Body id must match path id');
    const operation = async (tx: Prisma.TransactionClient): Promise<DailyLog> => {
      await assertCurrentTrackerMembership(tx, user);
      const result = await tx.dailyLog.updateMany({
        where: { id, userId: user.userId, version: dto.version, deletedAt: null },
        data: {
          localDate: this.parseDate(dto.localDate),
          flowLevel: dto.flowLevel,
          painLevel: dto.painLevel,
          mood:
            dto.mood === undefined ? undefined : dto.mood?.trim() || null,
          energy: dto.energy,
          sleepQuality: dto.sleepQuality,
          bodyTemperature: dto.bodyTemperature,
          ovulationTestResult: dto.ovulationTestResult,
          customSymptoms: dto.customSymptoms,
          encryptedNote: dto.note === undefined ? undefined : dto.note ? this.encryption.encrypt(dto.note) : null,
          version: { increment: 1 },
        },
      });
      if (result.count !== 1) {
        throw this.overtaken(await this.currentState(tx, user, id));
      }
      const log = await tx.dailyLog.findUniqueOrThrow({ where: { id } });
      await this.recordChange(tx, user, log, SyncOperation.UPSERT);
      return log;
    };
    const updated = transaction
      ? await operation(transaction)
      : await this.prisma.$transaction(operation);
    return this.serialize(updated);
  }

  async remove(
    user: AuthenticatedUser,
    id: string,
    version: number,
    transaction?: Prisma.TransactionClient,
  ): Promise<void> {
    const operation = async (tx: Prisma.TransactionClient): Promise<void> => {
      await assertCurrentTrackerMembership(tx, user);
      // Other devices only need to learn that the entry is gone, so its content
      // is removed right away. The empty row follows after the retention period.
      const result = await tx.dailyLog.updateMany({
        where: { id, userId: user.userId, version, deletedAt: null },
        data: {
          flowLevel: null,
          painLevel: null,
          mood: null,
          energy: null,
          sleepQuality: null,
          bodyTemperature: null,
          ovulationTestResult: null,
          customSymptoms: [],
          encryptedNote: null,
          deletedAt: new Date(),
          version: { increment: 1 },
        },
      });
      if (result.count !== 1) {
        const existing = await this.currentState(tx, user, id);
        if (!existing) {
          throw refused.notFound({ reason: 'DELETED', message: 'Daily log not found' });
        }
        // Two devices deleted the same entry. Both have what they wanted.
        if (existing.deletedAt) return;
        throw this.overtaken(existing);
      }
      const log = await tx.dailyLog.findUniqueOrThrow({ where: { id } });
      await this.recordChange(tx, user, log, SyncOperation.DELETE);
    };
    if (transaction) {
      await operation(transaction);
    } else {
      await this.prisma.$transaction(operation);
    }
  }

  private currentState(tx: Prisma.TransactionClient, user: AuthenticatedUser, id: string) {
    return tx.dailyLog.findFirst({
      where: { id, userId: user.userId },
      select: { deletedAt: true, version: true },
    });
  }

  /** Another device was faster. */
  private overtaken(
    current: Pick<DailyLog, 'deletedAt' | 'version'> | null,
    message = 'Daily log changed on another device',
  ) {
    return refused.conflict(
      current && !current.deletedAt
        ? { reason: 'CHANGED', message, currentVersion: current.version }
        : { reason: 'DELETED', message },
    );
  }

  async findOwned(userId: string, id: string): Promise<DailyLog> {
    const log = await this.prisma.dailyLog.findFirst({ where: { id, userId, deletedAt: null } });
    if (!log) throw new NotFoundException('Daily log not found');
    return log;
  }

  serialize(log: DailyLog) {
    return {
      id: log.id,
      localDate: log.localDate.toISOString().slice(0, 10),
      flowLevel: log.flowLevel,
      painLevel: log.painLevel,
      mood: log.mood,
      energy: log.energy,
      sleepQuality: log.sleepQuality,
      bodyTemperature: log.bodyTemperature ? Number(log.bodyTemperature) : null,
      ovulationTestResult: log.ovulationTestResult,
      customSymptoms: log.customSymptoms,
      note: log.encryptedNote ? this.encryption.decrypt(log.encryptedNote) : null,
      createdAt: log.createdAt,
      updatedAt: log.updatedAt,
      deletedAt: log.deletedAt,
      version: log.version,
    };
  }

  private createData(userId: string, dto: CreateDailyLogDto): Prisma.DailyLogUncheckedCreateInput {
    return {
      id: dto.id,
      userId,
      localDate: this.parseDate(dto.localDate),
      flowLevel: dto.flowLevel,
      painLevel: dto.painLevel,
      mood: dto.mood?.trim() || null,
      energy: dto.energy,
      sleepQuality: dto.sleepQuality,
      bodyTemperature: dto.bodyTemperature,
      ovulationTestResult: dto.ovulationTestResult,
      customSymptoms: dto.customSymptoms ?? [],
      encryptedNote: dto.note ? this.encryption.encrypt(dto.note) : null,
    };
  }

  matchesCreateRequest(log: DailyLog, dto: CreateDailyLogDto): boolean {
    const symptoms = Array.isArray(log.customSymptoms) ? log.customSymptoms : [];
    const requestedSymptoms = dto.customSymptoms ?? [];
    const sameSymptoms =
      symptoms.length === requestedSymptoms.length &&
      symptoms.every((value, index) => value === requestedSymptoms[index]);
    return (
      log.localDate.toISOString().slice(0, 10) === dto.localDate &&
      log.flowLevel === (dto.flowLevel ?? null) &&
      log.painLevel === (dto.painLevel ?? null) &&
      log.mood === (dto.mood?.trim() || null) &&
      log.energy === (dto.energy ?? null) &&
      log.sleepQuality === (dto.sleepQuality ?? null) &&
      (log.bodyTemperature === null ? null : Number(log.bodyTemperature)) ===
        (dto.bodyTemperature ?? null) &&
      log.ovulationTestResult === (dto.ovulationTestResult ?? null) &&
      sameSymptoms &&
      (log.encryptedNote ? this.encryption.decrypt(log.encryptedNote) : null) === (dto.note || null)
    );
  }

  matchesUpdateRequest(log: DailyLog, dto: UpdateDailyLogDto): boolean {
    const symptoms = Array.isArray(log.customSymptoms) ? log.customSymptoms : [];
    const requestedSymptoms = dto.customSymptoms ?? symptoms;
    const sameSymptoms =
      symptoms.length === requestedSymptoms.length &&
      symptoms.every((value, index) => value === requestedSymptoms[index]);
    const note = log.encryptedNote ? this.encryption.decrypt(log.encryptedNote) : null;
    return (
      log.localDate.toISOString().slice(0, 10) === dto.localDate &&
      (dto.flowLevel === undefined || log.flowLevel === dto.flowLevel) &&
      (dto.painLevel === undefined || log.painLevel === dto.painLevel) &&
      (dto.mood === undefined || log.mood === (dto.mood?.trim() || null)) &&
      (dto.energy === undefined || log.energy === dto.energy) &&
      (dto.sleepQuality === undefined || log.sleepQuality === dto.sleepQuality) &&
      (dto.bodyTemperature === undefined ||
        (log.bodyTemperature === null ? null : Number(log.bodyTemperature)) ===
          dto.bodyTemperature) &&
      (dto.ovulationTestResult === undefined ||
        log.ovulationTestResult === dto.ovulationTestResult) &&
      sameSymptoms &&
      (dto.note === undefined || note === (dto.note || null))
    );
  }

  private async recordChange(
    tx: Prisma.TransactionClient,
    user: AuthenticatedUser,
    log: DailyLog,
    operation: SyncOperation,
  ): Promise<void> {
    await tx.syncChange.create({
      data: {
        householdId: user.householdId,
        ownerUserId: user.userId,
        entityType: 'DailyLog',
        entityId: log.id,
        operation,
        entityVersion: log.version,
      },
    });
  }

  private parseDate(value: string): Date {
    const date = new Date(`${value}T00:00:00.000Z`);
    if (Number.isNaN(date.valueOf()) || date.toISOString().slice(0, 10) !== value) {
      throw new ConflictException(`Invalid local date: ${value}`);
    }
    return date;
  }

}

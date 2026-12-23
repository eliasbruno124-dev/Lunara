import {
  BadRequestException,
  ConflictException,
  Injectable,
  NotFoundException,
} from '@nestjs/common';
import { CheckIn, CheckInStatus, PreferredLanguage, Prisma, UserRole } from '@prisma/client';
import { lockRelationship } from '../common/database/database-coordination.js';
import { EncryptionService } from '../common/security/encryption.service.js';
import { AuthenticatedUser } from '../common/types/authenticated-user.js';
import { PrismaService } from '../prisma/prisma.service.js';
import { CheckInDirection, CheckInDto } from './check-ins.dto.js';

const HOUR_MS = 60 * 60_000;
const OPEN_HOURS = 12;
const ANSWER_VISIBLE_HOURS = 24;
const ASK_AGAIN_AFTER_HOURS = 6;
const ENCRYPTION_PURPOSE = 'check-in';

/** What the partner sees as an open question. A dismissal is not told. */
const OPEN_FOR_PARTNER = [CheckInStatus.PENDING, CheckInStatus.DISMISSED];

const DEFAULT_PROMPT: Record<PreferredLanguage, string> = {
  DE: 'Wie kann ich dich gerade unterstützen?',
  EN: 'How can I support you right now?',
};

/**
 * One question from the partner, one answer from the tracker, both short-lived.
 * While check-ins are off or sharing is paused, nothing passes in either
 * direction, and neither side sees what is still open.
 */
@Injectable()
export class CheckInsService {
  constructor(
    private readonly prisma: PrismaService,
    private readonly encryption: EncryptionService,
  ) {}

  async list(user: AuthenticatedUser): Promise<CheckInDto[]> {
    if (!(await this.openTracker(this.prisma, user.householdId))) return [];
    const mine =
      user.role === UserRole.TRACKER
        ? {
            recipientUserId: user.userId,
            status: { in: [CheckInStatus.PENDING, CheckInStatus.ANSWERED] },
          }
        : { senderUserId: user.userId, status: { not: CheckInStatus.EXPIRED } };
    const checkIns = await this.prisma.checkIn.findMany({
      where: {
        householdId: user.householdId,
        expiresAt: { gt: new Date() },
        ...mine,
      },
      orderBy: { createdAt: 'desc' },
      take: 20,
    });
    return checkIns.map((checkIn) => this.serialize(checkIn, user));
  }

  async create(user: AuthenticatedUser, prompt?: string): Promise<CheckInDto> {
    const created = await this.prisma.$transaction(async (tx) => {
      await lockRelationship(tx, user.householdId);
      const tracker = await this.openTracker(tx, user.householdId);
      if (!tracker) throw new ConflictException('Check-ins are disabled');

      const now = new Date();
      const sent = { householdId: user.householdId, senderUserId: user.userId };
      const unanswered = await tx.checkIn.count({
        where: {
          ...sent,
          createdAt: { gt: new Date(now.getTime() - ASK_AGAIN_AFTER_HOURS * HOUR_MS) },
          // A dismissed question counts as well. Otherwise the partner would
          // learn about the dismissal by being allowed to ask again.
          status: { in: OPEN_FOR_PARTNER },
        },
      });
      if (unanswered > 0) throw new ConflictException('A check-in is already pending');
      // With both kinds, for the same reason: a dismissed question that stayed
      // visible next to the new one would give itself away.
      await tx.checkIn.updateMany({
        where: { ...sent, status: { in: OPEN_FOR_PARTNER } },
        data: { status: CheckInStatus.EXPIRED, expiresAt: now },
      });
      return tx.checkIn.create({
        data: {
          ...sent,
          recipientUserId: tracker.userId,
          prompt: this.seal(prompt?.trim() || DEFAULT_PROMPT[tracker.user.preferredLanguage]),
          expiresAt: new Date(now.getTime() + OPEN_HOURS * HOUR_MS),
        },
      });
    });
    return this.serialize(created, user);
  }

  async respond(user: AuthenticatedUser, id: string, response: string): Promise<CheckInDto> {
    const answer = response.trim();
    if (!answer) throw new BadRequestException('response must not be blank');
    if (!(await this.openTracker(this.prisma, user.householdId))) {
      throw new ConflictException('Check-ins are disabled');
    }
    const now = new Date();
    const received = {
      id,
      householdId: user.householdId,
      recipientUserId: user.userId,
      expiresAt: { gt: now },
    };
    const result = await this.prisma.checkIn.updateMany({
      where: { ...received, status: CheckInStatus.PENDING },
      data: {
        response: this.seal(answer),
        status: CheckInStatus.ANSWERED,
        answeredAt: now,
        expiresAt: new Date(now.getTime() + ANSWER_VISIBLE_HOURS * HOUR_MS),
      },
    });
    const checkIn = await this.prisma.checkIn.findFirst({
      where: { ...received, status: CheckInStatus.ANSWERED },
    });
    // A phone that lost the first response sends the same answer again.
    if (!checkIn || (result.count === 0 && this.open(checkIn.response) !== answer)) {
      throw new NotFoundException('Active check-in not found');
    }
    return this.serialize(checkIn, user);
  }

  async dismiss(user: AuthenticatedUser, id: string): Promise<void> {
    await this.prisma.checkIn.updateMany({
      where: {
        id,
        householdId: user.householdId,
        recipientUserId: user.userId,
        status: CheckInStatus.PENDING,
      },
      data: { status: CheckInStatus.DISMISSED },
    });
  }

  /** The person who answers, as long as check-ins are on and sharing is not paused. */
  private openTracker(database: Prisma.TransactionClient, householdId: string) {
    return database.membership.findFirst({
      where: {
        householdId,
        role: UserRole.TRACKER,
        user: {
          sharingSettings: {
            some: { householdId, checkInsEnabled: true, sharingPaused: false },
          },
        },
      },
      select: { userId: true, user: { select: { preferredLanguage: true } } },
    });
  }

  private serialize(checkIn: CheckIn, user: AuthenticatedUser): CheckInDto {
    return {
      id: checkIn.id,
      direction:
        checkIn.senderUserId === user.userId
          ? CheckInDirection.SENT
          : CheckInDirection.RECEIVED,
      prompt: this.open(checkIn.prompt) ?? '',
      response: this.open(checkIn.response),
      // The partner is not told that a question was dismissed.
      status:
        checkIn.status === CheckInStatus.DISMISSED
          ? CheckInStatus.PENDING
          : checkIn.status,
      createdAt: checkIn.createdAt,
      expiresAt: checkIn.expiresAt,
      answeredAt: checkIn.answeredAt,
    };
  }

  private seal(text: string): string {
    return this.encryption.encryptForPurpose(text, ENCRYPTION_PURPOSE);
  }

  private open(stored: string | null): string | null {
    return stored === null
      ? null
      : this.encryption.decryptForPurpose(stored, ENCRYPTION_PURPOSE);
  }
}

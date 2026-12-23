import { ConflictException, NotFoundException } from '@nestjs/common';
import { CheckInStatus, PreferredLanguage, UserRole } from '@prisma/client';
import { EncryptionService } from '../common/security/encryption.service.js';
import { AuthenticatedUser } from '../common/types/authenticated-user.js';
import { CheckInDirection } from './check-ins.dto.js';
import { CheckInsService } from './check-ins.service.js';

const now = new Date('2026-12-22T12:00:00.000Z');
const id = '4ddc0c67-eb3c-4496-8710-df0270e11443';
const partner = account('partner-id', UserRole.PARTNER);
const tracker = account('tracker-id', UserRole.TRACKER);
const encryption = new EncryptionService({
  getOrThrow: () => Buffer.alloc(32, 7).toString('base64'),
} as never);

describe('CheckInsService', () => {
  beforeEach(() => jest.useFakeTimers().setSystemTime(now));
  afterEach(() => jest.useRealTimers());

  it.each([
    [PreferredLanguage.DE, 'Wie kann ich dich gerade unterstützen?'],
    [PreferredLanguage.EN, 'How can I support you right now?'],
  ])('asks in the language of the person who reads it (%s)', async (preferredLanguage, prompt) => {
    const { service } = setup({ preferredLanguage });
    await expect(service.create(partner)).resolves.toMatchObject({
      direction: CheckInDirection.SENT,
      prompt,
      status: CheckInStatus.PENDING,
      response: null,
    });
  });

  it('stores question and answer encrypted', async () => {
    const { service, tx, prisma } = setup();
    await service.create(partner, '  Soll ich einkaufen?  ');
    const [created] = tx.checkIn.create.mock.calls[0] as [{ data: { prompt: string } }];
    expect(created.data.prompt).toMatch(/^v2p\./u);
    expect(created.data.prompt).not.toContain('einkaufen');

    prisma.checkIn.findFirst.mockResolvedValue(
      stored({ status: CheckInStatus.ANSWERED, response: seal('Ja, bitte Brot.') }),
    );
    await expect(service.respond(tracker, id, ' Ja, bitte Brot. ')).resolves.toMatchObject({
      direction: CheckInDirection.RECEIVED,
      response: 'Ja, bitte Brot.',
    });
    const [answered] = prisma.checkIn.updateMany.mock.calls[0] as [
      { where: object; data: { response: string; expiresAt: Date } },
    ];
    expect(answered.where).toEqual({
      id,
      householdId: 'household-id',
      recipientUserId: 'tracker-id',
      expiresAt: { gt: now },
      status: CheckInStatus.PENDING,
    });
    expect(answered.data.response).not.toContain('Brot');
    // The partner can read the answer for a day.
    expect(answered.data.expiresAt).toEqual(new Date('2026-12-23T12:00:00.000Z'));
  });

  it('rests in both directions while check-ins are off or sharing is paused', async () => {
    const { service, tx, prisma, membership } = setup({ resting: true });
    await expect(service.create(partner)).rejects.toBeInstanceOf(ConflictException);
    await expect(service.respond(tracker, id, 'Gern.')).rejects.toBeInstanceOf(ConflictException);
    await expect(service.list(partner)).resolves.toEqual([]);
    await expect(service.list(tracker)).resolves.toEqual([]);
    expect(membership.findFirst).toHaveBeenCalledWith({
      where: {
        householdId: 'household-id',
        role: UserRole.TRACKER,
        user: {
          sharingSettings: {
            some: { householdId: 'household-id', checkInsEnabled: true, sharingPaused: false },
          },
        },
      },
      select: { userId: true, user: { select: { preferredLanguage: true } } },
    });
    expect(tx.checkIn.create).not.toHaveBeenCalled();
    expect(prisma.checkIn.updateMany).not.toHaveBeenCalled();
    expect(prisma.checkIn.findMany).not.toHaveBeenCalled();
  });

  it('allows one open question and hides whether it was dismissed', async () => {
    const { service, tx, prisma } = setup();
    tx.checkIn.count.mockResolvedValue(1);
    await expect(service.create(partner)).rejects.toThrow('already pending');
    expect(tx.checkIn.count).toHaveBeenCalledWith({
      where: {
        householdId: 'household-id',
        senderUserId: 'partner-id',
        createdAt: { gt: new Date('2026-12-22T06:00:00.000Z') },
        status: { in: [CheckInStatus.PENDING, CheckInStatus.DISMISSED] },
      },
    });

    prisma.checkIn.findMany.mockResolvedValue([stored({ status: CheckInStatus.DISMISSED })]);
    await expect(service.list(partner)).resolves.toMatchObject([
      { status: CheckInStatus.PENDING },
    ]);
  });

  it('replaces an older unanswered question, dismissed or not', async () => {
    const { service, tx } = setup();
    await service.create(partner);
    expect(tx.checkIn.updateMany).toHaveBeenCalledWith({
      where: {
        householdId: 'household-id',
        senderUserId: 'partner-id',
        status: { in: [CheckInStatus.PENDING, CheckInStatus.DISMISSED] },
      },
      data: { status: CheckInStatus.EXPIRED, expiresAt: now },
    });
  });

  it('shows each person only their own side', async () => {
    const { service, prisma } = setup();
    prisma.checkIn.findMany.mockResolvedValue([]);
    await service.list(tracker);
    await service.list(partner);
    expect(prisma.checkIn.findMany).toHaveBeenNthCalledWith(
      1,
      expect.objectContaining({
        where: {
          householdId: 'household-id',
          expiresAt: { gt: now },
          recipientUserId: 'tracker-id',
          status: { in: [CheckInStatus.PENDING, CheckInStatus.ANSWERED] },
        },
      }),
    );
    expect(prisma.checkIn.findMany).toHaveBeenNthCalledWith(
      2,
      expect.objectContaining({
        where: {
          householdId: 'household-id',
          expiresAt: { gt: now },
          senderUserId: 'partner-id',
          status: { not: CheckInStatus.EXPIRED },
        },
      }),
    );
  });

  it('accepts the same answer again and refuses a different one', async () => {
    const { service, prisma } = setup();
    prisma.checkIn.updateMany.mockResolvedValue({ count: 0 });
    prisma.checkIn.findFirst.mockResolvedValue(
      stored({ status: CheckInStatus.ANSWERED, response: seal('Ruhe, bitte.') }),
    );
    await expect(service.respond(tracker, id, 'Ruhe, bitte.')).resolves.toMatchObject({
      response: 'Ruhe, bitte.',
    });
    await expect(service.respond(tracker, id, 'Doch lieber Besuch.')).rejects.toBeInstanceOf(
      NotFoundException,
    );
  });

  it('dismisses only an open question addressed to this tracker', async () => {
    const { service, prisma } = setup();
    await service.dismiss(tracker, id);
    expect(prisma.checkIn.updateMany).toHaveBeenCalledWith({
      where: {
        id,
        householdId: 'household-id',
        recipientUserId: 'tracker-id',
        status: CheckInStatus.PENDING,
      },
      data: { status: CheckInStatus.DISMISSED },
    });
  });
});

function setup({
  preferredLanguage = PreferredLanguage.DE as PreferredLanguage,
  resting = false,
} = {}) {
  const membership = {
    findFirst: jest.fn().mockResolvedValue(
      resting ? null : { userId: 'tracker-id', user: { preferredLanguage } },
    ),
  };
  const tx = {
    $queryRaw: jest.fn().mockResolvedValue([]),
    membership,
    checkIn: {
      count: jest.fn().mockResolvedValue(0),
      updateMany: jest.fn().mockResolvedValue({ count: 0 }),
      create: jest.fn(({ data }: { data: object }) => Promise.resolve(stored(data))),
    },
  };
  const prisma = {
    $transaction: jest.fn(
      (operation: (client: typeof tx) => Promise<unknown>) => operation(tx),
    ),
    membership,
    checkIn: {
      findMany: jest.fn(),
      findFirst: jest.fn(),
      updateMany: jest.fn().mockResolvedValue({ count: 1 }),
    },
  };
  return { tx, prisma, membership, service: new CheckInsService(prisma as never, encryption) };
}

function stored(values: object) {
  return {
    id,
    householdId: 'household-id',
    senderUserId: 'partner-id',
    recipientUserId: 'tracker-id',
    prompt: seal('Wie kann ich dich gerade unterstützen?'),
    response: null,
    status: CheckInStatus.PENDING,
    createdAt: now,
    expiresAt: new Date('2026-12-23T00:00:00.000Z'),
    answeredAt: null,
    ...values,
  };
}

function seal(text: string): string {
  return encryption.encryptForPurpose(text, 'check-in');
}

function account(userId: string, role: UserRole): AuthenticatedUser {
  return {
    userId,
    sessionId: 'session-id',
    householdId: 'household-id',
    membershipId: 'membership-id',
    role,
    username: userId,
    displayName: userId,
    preferredLanguage: PreferredLanguage.DE,
  };
}

import { PreferredLanguage, UserRole } from '@prisma/client';
import type { AuthenticatedUser } from '../common/types/authenticated-user.js';
import { HouseholdService } from '../household/household.service.js';
import { AccountLifecycleService } from './account-lifecycle.controller.js';
import { DataManagementService } from './data-management.service.js';

const tracker: AuthenticatedUser = {
  userId: 'tracker-id', membershipId: 'membership-id', householdId: 'household-id',
  sessionId: 'session-id', role: UserRole.TRACKER, username: 'tracker', displayName: 'Tracker',
  preferredLanguage: PreferredLanguage.DE,
};

const stopBeforeWrite = new Error('test stops after acquiring the locks');

function fixture(stopAfter: number) {
  const locks: string[] = [];
  const membership = { id: tracker.membershipId, userId: tracker.userId, householdId: tracker.householdId, role: UserRole.TRACKER };
  const tx = {
    $queryRaw: jest.fn((query: TemplateStringsArray, ...args: unknown[]) => {
      const sql = query.join('?');
      const key = String(args[0]);
      const name = sql.includes('FOR UPDATE') ? 'membership' : key.startsWith('lunara:oidc:') ? 'oidc'
        : key.startsWith('lunara:relationship:') ? 'relationship' : key === tracker.userId ? 'authentication' : 'unknown';
      locks.push(name);
      if (locks.length === stopAfter) return Promise.reject(stopBeforeWrite);
      return Promise.resolve([]);
    }),
    membership: { findUnique: jest.fn().mockResolvedValue(membership) },
    externalIdentity: { findUnique: jest.fn().mockResolvedValue({ userId: tracker.userId }) },
    user: { findUnique: jest.fn().mockResolvedValue({ id: tracker.userId }) },
  };
  const prisma = {
    $transaction: (operation: (client: typeof tx) => Promise<unknown>) => operation(tx),
    invitation: { findUnique: jest.fn().mockResolvedValue({ id: 'invite-id', householdId: 'other-household-id' }) },
  };
  return { locks, prisma };
}

// A transaction holding the membership row while waiting for the user advisory lock
// deadlocks with an invitation acceptance that holds the advisory lock and waits for
// the same membership. Check all three real entry points against one lock order.
describe('account relationship lock ordering', () => {
  it('accepts an invitation with authentication before the membership and relationship locks', async () => {
    const { locks, prisma } = fixture(4);
    const auth = { hashToken: jest.fn().mockReturnValue('invitation-hash') };
    const service = new HouseholdService(prisma as never, auth as never, {} as never);
    await expect(service.acceptInvitation(tracker, { invitationCode: 'AAAAAAAAAA', confirm: true })).rejects.toBe(stopBeforeWrite);
    expect(locks).toEqual(['authentication', 'membership', 'relationship', 'relationship']);
  });

  it('deletes an account using the same lock order', async () => {
    const { locks, prisma } = fixture(3);
    const service = new DataManagementService(prisma as never, {} as never, {} as never, {} as never);
    await expect(service.deleteAccount(tracker, { password: 'synthetic-only', deleteHousehold: true })).rejects.toBe(stopBeforeWrite);
    expect(locks).toEqual(['authentication', 'membership', 'relationship']);
  });

  it('uses the same order after the external identity lock for lifecycle deletion', async () => {
    const { locks, prisma } = fixture(4);
    const service = new AccountLifecycleService(prisma as never, {} as never);
    await expect(service.delete({ issuer: 'https://identity.invalid', subject: 'synthetic', targetUserId: tracker.userId,
      confirm: `DELETE:${tracker.userId}` })).rejects.toBe(stopBeforeWrite);
    expect(locks).toEqual(['oidc', 'authentication', 'membership', 'relationship']);
  });
});

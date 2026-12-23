import { Prisma } from '@prisma/client';
import { SyncEntityTypeDto } from './sync.dto.js';

export const SYNC_RECEIPT_PATH = '/api/v1/sync';

/** What applying a mutation led to. */
export type AppliedMutation =
  | { clientMutationId: string; entityType: SyncEntityTypeDto; entity: { id: string } }
  | { clientMutationId: string; entityType: SyncEntityTypeDto; id: string; deleted: true };

/**
 * The answer to a mutation. One with neither an entity nor `deleted` had been
 * applied before, and another device has changed the entry since.
 */
export type SyncResult =
  | AppliedMutation
  | { clientMutationId: string; entityType: SyncEntityTypeDto; id: string };

/**
 * What the server remembers about an applied mutation. It names the entry but
 * never repeats its content, so no health data ends up in the receipt table.
 */
export interface SyncReceipt {
  clientMutationId: string;
  entityType: SyncEntityTypeDto;
  id: string;
  deleted: boolean;
}

export function receiptFor(result: AppliedMutation): SyncReceipt {
  const deleted = 'deleted' in result;
  return {
    clientMutationId: result.clientMutationId,
    entityType: result.entityType,
    id: deleted ? result.id : result.entity.id,
    deleted,
  };
}

/** Also understands receipts of servers before 1.7.0, which stored the whole entry. */
export function parseReceipt(value: Prisma.JsonValue): SyncReceipt | null {
  if (!isObject(value)) return null;
  const { clientMutationId, entityType } = value;
  const id = value.id ?? (isObject(value.entity) ? value.entity.id : undefined);
  if (
    typeof clientMutationId !== 'string' ||
    typeof id !== 'string' ||
    (entityType !== SyncEntityTypeDto.PERIOD &&
      entityType !== SyncEntityTypeDto.DAILY_LOG)
  ) {
    return null;
  }
  return { clientMutationId, entityType, id, deleted: value.deleted === true };
}

function isObject(value: Prisma.JsonValue | undefined): value is Prisma.JsonObject {
  return typeof value === 'object' && value !== null && !Array.isArray(value);
}

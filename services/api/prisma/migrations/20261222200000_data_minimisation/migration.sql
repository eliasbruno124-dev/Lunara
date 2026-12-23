-- 1. Sync receipts repeated the complete entry, for daily logs including the
--    decrypted note. Keep only the reference a retry needs, and drop receipts
--    that have expired. Pending receipts (102) hold no entry.
DELETE FROM "IdempotencyKey"
WHERE "path" = '/api/v1/sync'
  AND "responseStatus" <> 102
  AND "expiresAt" <= CURRENT_TIMESTAMP;

UPDATE "IdempotencyKey"
SET "responseBody" = jsonb_build_object(
  'clientMutationId', "responseBody" -> 'clientMutationId',
  'entityType', "responseBody" -> 'entityType',
  'id', COALESCE("responseBody" -> 'id', "responseBody" -> 'entity' -> 'id'),
  'deleted', COALESCE("responseBody" -> 'deleted', 'false'::jsonb)
)
WHERE "path" = '/api/v1/sync'
  AND "responseStatus" <> 102;

-- 2. A deleted daily log kept its content and blocked its date for good. Clear
--    the content and let the date be used again, as for periods.
UPDATE "DailyLog"
SET "flowLevel" = NULL,
    "painLevel" = NULL,
    "mood" = NULL,
    "energy" = NULL,
    "sleepQuality" = NULL,
    "bodyTemperature" = NULL,
    "ovulationTestResult" = NULL,
    "customSymptoms" = '[]'::jsonb,
    "encryptedNote" = NULL
WHERE "deletedAt" IS NOT NULL;

DROP INDEX "DailyLog_userId_localDate_key";

CREATE UNIQUE INDEX "DailyLog_userId_localDate_active_key"
ON "DailyLog"("userId", "localDate")
WHERE "deletedAt" IS NULL;

CREATE INDEX "DailyLog_userId_localDate_idx" ON "DailyLog"("userId", "localDate");

-- 3. Check-in texts are encrypted from now on. Rows written before were never
--    shown by any client and expired after twelve hours.
DELETE FROM "CheckIn";

ALTER TABLE "CheckIn"
  ALTER COLUMN "prompt" TYPE TEXT,
  ALTER COLUMN "response" TYPE TEXT;

-- 4. The security log of a deleted account stayed behind without a name. From
--    now on it goes with the account.
ALTER TABLE "AuditEvent" DROP CONSTRAINT "AuditEvent_actorUserId_fkey";

ALTER TABLE "AuditEvent"
  ADD CONSTRAINT "AuditEvent_actorUserId_fkey"
  FOREIGN KEY ("actorUserId") REFERENCES "User"("id") ON DELETE CASCADE ON UPDATE CASCADE;

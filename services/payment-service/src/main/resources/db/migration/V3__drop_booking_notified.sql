-- The HTTP callback and its retry flag are gone. Kafka delivery is the outbox's job.
DROP INDEX IF EXISTS idx_payments_unnotified;
ALTER TABLE payments DROP COLUMN IF EXISTS booking_notified;

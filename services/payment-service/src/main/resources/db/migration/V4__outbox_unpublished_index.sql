-- The relay reads unpublished rows oldest-first. This index already exists on
-- databases created by V2. IF NOT EXISTS keeps that migration safe to re-apply.
CREATE INDEX IF NOT EXISTS idx_outbox_unpublished
    ON outbox_events (created_at)
    WHERE published_at IS NULL;

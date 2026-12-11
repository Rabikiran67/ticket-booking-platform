-- Step 6: a booking waits for payment. CONFIRMED is no longer written at insert time.
ALTER TABLE bookings DROP CONSTRAINT IF EXISTS bookings_status_check;

ALTER TABLE bookings
    ADD CONSTRAINT bookings_status_check
    CHECK (status IN ('PENDING_PAYMENT', 'CONFIRMED', 'CANCELLED', 'EXPIRED'));

ALTER TABLE bookings
    ADD COLUMN expires_at TIMESTAMPTZ,
    ADD COLUMN payment_id UUID;

CREATE INDEX idx_bookings_pending_expiry
    ON bookings (expires_at)
    WHERE status = 'PENDING_PAYMENT';

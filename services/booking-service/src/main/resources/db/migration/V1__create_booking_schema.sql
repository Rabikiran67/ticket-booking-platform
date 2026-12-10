-- user_id and show_id are identifiers from other services. There is no foreign key
-- across databases. The seat itself is protected here.

CREATE TABLE bookings (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL,
    show_id UUID NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('CONFIRMED', 'CANCELLED')),
    total_amount NUMERIC(10, 2) NOT NULL CHECK (total_amount >= 0),
    idempotency_key UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0,
    UNIQUE (user_id, idempotency_key)
);

CREATE INDEX idx_bookings_user_created ON bookings (user_id, created_at DESC);

CREATE TABLE booking_seats (
    booking_id UUID NOT NULL REFERENCES bookings (id),
    show_id UUID NOT NULL,
    seat_id UUID NOT NULL,
    seat_label VARCHAR(16) NOT NULL,
    seat_type VARCHAR(20) NOT NULL,
    price NUMERIC(10, 2) NOT NULL CHECK (price >= 0),
    released_at TIMESTAMPTZ,
    PRIMARY KEY (booking_id, seat_id)
);

-- One active booking per seat per show. A cancelled row sets released_at and drops out,
-- so the seat can be booked again. Redis can be wrong; this index still refuses the second sale.
CREATE UNIQUE INDEX uq_booking_seat_active
    ON booking_seats (show_id, seat_id)
    WHERE released_at IS NULL;

-- booking_id and user_id belong to other services. There is no foreign key across databases.

CREATE TABLE payments (
    id UUID PRIMARY KEY,
    booking_id UUID NOT NULL UNIQUE,
    user_id UUID NOT NULL,
    amount_minor BIGINT NOT NULL CHECK (amount_minor >= 0),
    currency CHAR(3) NOT NULL,
    status VARCHAR(20) NOT NULL CHECK (status IN ('CREATED', 'SUCCEEDED', 'FAILED', 'REFUND_PENDING', 'REFUNDED')),
    gateway_order_id VARCHAR(64) NOT NULL UNIQUE,
    gateway_payment_id VARCHAR(64),
    failure_reason VARCHAR(255),
    booking_notified BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    version BIGINT NOT NULL DEFAULT 0
);

-- One row per gateway event. A second delivery of the same event_id inserts nothing.
CREATE TABLE processed_webhook_events (
    event_id VARCHAR(64) PRIMARY KEY,
    received_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE refunds (
    id UUID PRIMARY KEY,
    payment_id UUID NOT NULL REFERENCES payments (id),
    amount_minor BIGINT NOT NULL CHECK (amount_minor >= 0),
    status VARCHAR(20) NOT NULL CHECK (status IN ('PENDING', 'SUCCEEDED')),
    gateway_refund_id VARCHAR(64),
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_payments_unnotified ON payments (status) WHERE booking_notified = FALSE;

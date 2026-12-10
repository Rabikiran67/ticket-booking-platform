# ADR 0012: Kafka with a transactional outbox

## Status

Accepted

## Date

2026-12-10

## Context

Payment-service used to tell booking-service that a payment succeeded by calling `POST /internal/bookings/{id}/payment-result` after the webhook transaction committed. That is two writes: one to `payment_db`, then one HTTP call. They cannot share a transaction.

The failure in the middle is the dual-write problem:

1. The webhook transaction commits. The payment is `SUCCEEDED`.
2. The process crashes before the HTTP call, or booking-service is down past the retries.
3. Booking never hears about the money. The seat stays `PENDING_PAYMENT` until expiry, then a later success has to be refunded. Or the customer paid and got no ticket.

A boolean `booking_notified` plus a retry job shrinks the window. It does not close it, and it only carries this one callback. The next fact (a confirmed ticket, a cancellation) would need another HTTP client.

## Decision

Apache Kafka is the log between services. One broker runs in KRaft mode (no ZooKeeper). The apps create four topics, each with 3 partitions and replication factor 1: `payment.events`, `booking.events`, and the dead-letter topics `payment.events.DLT` and `booking.events.DLT`. The message key is the booking id, so one booking's events stay in one partition and keep their order.

A service does not call `KafkaTemplate` inside the business transaction. It inserts a row in `outbox_events` in the same database transaction as the status change. `OutboxRelay` runs every 500 ms, locks up to 100 unpublished rows with `FOR UPDATE SKIP LOCKED`, sends each one, waits for the broker acknowledgement (`acks=all`, idempotent producer), then sets `published_at`. A send that fails increments `attempts` and the next round tries again.

Delivery is at-least-once. A crash after the broker stored the record and before `published_at` is set sends the record again. Every consumer is idempotent. Booking stores `processed_events.event_id` as a primary key in the same transaction as the booking change. Notification stores `notifications.event_id` as unique and does not send a second email.

A listener that throws is retried with exponential backoff, three tries in total, then the record is published to the matching `.DLT` topic. Invalid JSON and an unknown event version are poison: they will never succeed, so they are not retried and go straight to the dead-letter topic.

The HTTP payment callback, its `@Retryable`, and the `booking_notified` column are removed. Booking still calls payment over HTTP to create a payment and to request a refund, because those calls need an answer before the request can finish. See [ADR 0009](0009-sync-http-from-booking-to-catalog.md) for the same reason booking still calls catalog over HTTP.

## Consequences

- A committed payment cannot lose its event. The outbox row is in the same commit. The relay can be down for a long time. The row waits.
- Consumers must tolerate duplicates. A handler that is not idempotent will confirm a booking twice or send two emails.
- Ordering is per partition, not across the topic. A different booking id can be on another partition and can be handled first.
- The relay is code we run. It polls. It is not as close to the database log as a change-data-capture tool.
- One broker is enough for this laptop. Replication factor 1 means a broker disk failure loses the log. That is acceptable locally and not acceptable in production.

## Alternatives considered

- Keep the HTTP callback and the retry job. Simple, and already written. It couples payment-service to booking's URL, and the gap between commit and notify remains. Rejected.
- Debezium (change data capture). A connector tails the Postgres write-ahead log and publishes the outbox rows. The application never talks to Kafka. The relay code goes away, and the capture is closer to the commit. It adds another process, a connector config, and an operator. We want the pattern in the application first, where the tests can see it. Rejected for this step.
- A distributed transaction (two-phase commit) across the database and Kafka. It holds locks across the network. We already rejected it for the payment saga in [ADR 0010](0010-payment-saga-with-mock-gateway.md). Rejected.
- Kafka transactions that write the database and the topic together (exactly-once). Spring's Kafka transaction manager can do this for a consumer that also produces. It does not put a Postgres commit and a Kafka send in one atomic outcome without the outbox or a connector. The outbox plus an idempotent consumer is the version we can explain and test. Rejected as the primary design.

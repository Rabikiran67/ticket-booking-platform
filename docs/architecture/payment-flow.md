# Payment flow

A booking waits for money. The hold becomes a `PENDING_PAYMENT` row, the mock gateway sends a signed webhook, and booking either confirms the seats or gives them back. The decision is [ADR 0010](../adr/0010-payment-saga-with-mock-gateway.md). The internal key is [ADR 0011](../adr/0011-internal-service-authentication.md). The webhook no longer calls booking over HTTP. It writes an outbox row, and Kafka carries the result. That decision is [ADR 0012](../adr/0012-kafka-with-transactional-outbox.md). The topic list is [events](events.md).

The browser is never the proof of payment. `POST /mock-gateway/orders/{id}/pay` only asks the mock gateway to send a webhook. The webhook is what changes `payments.status`.

## Happy path, failure, and a late success

```mermaid
sequenceDiagram
  actor Customer
  participant Book as booking-service
  participant Pay as payment-service
  participant Mock as MockPaymentGateway
  participant BookDB as booking_db
  participant PayDB as payment_db

  Customer->>Book: POST /api/v1/bookings (holdId, Idempotency-Key)
  Book->>BookDB: Insert PENDING_PAYMENT and seats
  Book->>Book: Release the Redis hold
  Book->>Pay: POST /internal/payments
  Pay->>Mock: createOrder
  Pay->>PayDB: Insert payment CREATED
  Pay-->>Book: paymentId, checkoutUrl
  Book-->>Customer: 201 PENDING_PAYMENT

  Customer->>Mock: POST /mock-gateway/orders/{id}/pay
  Note over Mock: Wait 1 to 2 seconds. Do not write our database.
  Mock->>Pay: POST /webhooks/mock with X-Signature

  alt Signature valid and payment succeeded, booking still pending
    Pay->>PayDB: SUCCEEDED, event_id, and a PaymentSucceeded outbox row
    Pay->>Book: Kafka payment.events
    Book->>BookDB: CONFIRMED, ticket token, BookingConfirmed outbox row
  else Signature valid and payment failed
    Pay->>PayDB: FAILED and a PaymentFailed outbox row
    Pay->>Book: Kafka payment.events
    Book->>BookDB: CANCELLED, release seats, BookingCancelled outbox row
  else Succeeded after the booking expired or was cancelled
    Pay->>PayDB: SUCCEEDED and a PaymentSucceeded outbox row
    Pay->>Book: Kafka payment.events
    Book->>Pay: POST /internal/payments/{id}/refund
    Note over Book: Booking stays EXPIRED or CANCELLED
    Mock->>Pay: refund.succeeded webhook
    Pay->>PayDB: REFUNDED and a RefundSucceeded outbox row
  else Bad signature
    Pay-->>Mock: 401, no row changes
  end
```

Availability while this runs: seats on a `PENDING_PAYMENT` booking are `HELD`. Seats on a `CONFIRMED` booking are `BOOKED`. Released seats are `AVAILABLE`.

## Booking states

```mermaid
stateDiagram-v2
  [*] --> PENDING_PAYMENT: POST /bookings inserts the row
  PENDING_PAYMENT --> CONFIRMED: PaymentSucceeded while still pending
  PENDING_PAYMENT --> CANCELLED: PaymentFailed, or payment-service was down at create
  PENDING_PAYMENT --> EXPIRED: expires_at passed, expiry job
  CONFIRMED --> CANCELLED: owner cancels, and a refund is requested
  EXPIRED --> EXPIRED: a late PaymentSucceeded does not confirm, it refunds
  CANCELLED --> CANCELLED: a late PaymentSucceeded refunds, it does not confirm
```

`EXPIRED` and `CANCELLED` are terminal for the seat. The same `eventId` is stored in `processed_events` and skipped the second time. A new event with the same outcome does not move the booking again. `@Version` on the booking row rejects two writers who read the same version.

## Why the outbox replaced the HTTP callback

The webhook transaction inserts the payment status and the `outbox_events` row together. The relay publishes after commit. Booking can be down. The event stays unpublished, then stays on the Kafka log, until booking handles it. A duplicate delivery is ignored because `processed_events.event_id` is inserted in the same transaction as the booking change.

The old `booking_notified` column, the `@Retryable` HTTP client, and `POST /internal/bookings/{id}/payment-result` are gone. Booking still calls `POST /internal/payments` and the refund route over HTTP. Those calls need an answer before the booking request or the compensation can finish.

## Expiry on more than one instance

`BookingExpiryScheduler` calls `BookingExpiryJob` every 30 seconds. The job is a separate bean so `@Transactional` actually runs (a class calling its own method skips the Spring proxy).

The query is `SELECT ... FROM bookings WHERE status = 'PENDING_PAYMENT' AND expires_at <= now() FOR UPDATE SKIP LOCKED`, limited to 20 rows. `FOR UPDATE` locks the rows until the transaction ends. `SKIP LOCKED` tells the second instance to skip rows another transaction already locked, instead of waiting. Two processes therefore do not expire the same booking. Each locked row is set to `EXPIRED` and its seats are released. A booking is expired once.

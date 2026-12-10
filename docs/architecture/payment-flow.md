# Payment flow

A booking waits for money. The hold becomes a `PENDING_PAYMENT` row, the mock gateway sends a signed webhook, and booking either confirms the seats or gives them back. The decision is [ADR 0010](../adr/0010-payment-saga-with-mock-gateway.md). The internal key is [ADR 0011](../adr/0011-internal-service-authentication.md).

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
    Pay->>PayDB: SUCCEEDED, record event_id
    Pay->>Book: POST /internal/bookings/{id}/payment-result SUCCEEDED
    Book->>BookDB: CONFIRMED
  else Signature valid and payment failed
    Pay->>PayDB: FAILED, record event_id
    Pay->>Book: payment-result FAILED
    Book->>BookDB: CANCELLED, release seats
  else Succeeded after the booking expired or was cancelled
    Pay->>PayDB: SUCCEEDED
    Pay->>Book: payment-result SUCCEEDED
    Book->>Pay: POST /internal/payments/{id}/refund
    Note over Book: Booking stays EXPIRED or CANCELLED
    Mock->>Pay: refund.succeeded webhook
    Pay->>PayDB: REFUNDED
  else Bad signature
    Pay-->>Mock: 401, no row changes
  end
```

Availability while this runs: seats on a `PENDING_PAYMENT` booking are `HELD`. Seats on a `CONFIRMED` booking are `BOOKED`. Released seats are `AVAILABLE`.

## Booking states

```mermaid
stateDiagram-v2
  [*] --> PENDING_PAYMENT: POST /bookings inserts the row
  PENDING_PAYMENT --> CONFIRMED: payment-result SUCCEEDED
  PENDING_PAYMENT --> CANCELLED: payment-result FAILED, or payment-service was down at create
  PENDING_PAYMENT --> EXPIRED: expires_at passed, expiry job
  CONFIRMED --> CANCELLED: owner cancels, and a refund is requested
  EXPIRED --> EXPIRED: a late SUCCEEDED does not confirm, it refunds
  CANCELLED --> CANCELLED: a late SUCCEEDED refunds, it does not confirm
```

`EXPIRED` and `CANCELLED` are terminal for the seat. A second payment-result with the same outcome does not change them again. `@Version` on the booking row rejects two writers who read the same version.

## Why the notify call is retried

After the webhook transaction commits, payment-service calls booking-service. Spring Framework 7 `@Retryable` retries that call with exponential backoff when the HTTP client throws. If booking-service is still down, `booking_notified` stays false. A scheduled job loads those rows and tries again.

`booking_notified` starts false in the same transaction as the status change, so a crash after commit still leaves a row the job can see. A crash after booking accepted the call, but before we set the flag, sends the call again. The payment-result handler is idempotent, so the second call is safe.

The HTTP call is still a poor long-term bus. Payment-service has to know booking's URL, the call sits inside the webhook request, and a long outage is a homemade queue of one boolean. Step 7 writes an outbox row in the same transaction as the payment update and a relay publishes it to Kafka. Booking can be down for a long time. The event stays in the log until booking handles it. One table can carry every later event, not only this one callback.

## Expiry on more than one instance

`BookingExpiryScheduler` calls `BookingExpiryJob` every 30 seconds. The job is a separate bean so `@Transactional` actually runs (a class calling its own method skips the Spring proxy).

The query is `SELECT ... FROM bookings WHERE status = 'PENDING_PAYMENT' AND expires_at <= now() FOR UPDATE SKIP LOCKED`, limited to 20 rows. `FOR UPDATE` locks the rows until the transaction ends. `SKIP LOCKED` tells the second instance to skip rows another transaction already locked, instead of waiting. Two processes therefore do not expire the same booking. Each locked row is set to `EXPIRED` and its seats are released. A booking is expired once.
